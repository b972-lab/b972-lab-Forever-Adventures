package dev.foreveradventures;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static dev.foreveradventures.AdventureCatalog.inside;
import static dev.foreveradventures.AdventureCatalog.require;

final class AdventureCombat extends Goal {
    static final int IDLE = 0, AIM = 1, GUARD = 2, WINDUP = 3, CAST = 4, SIGNAL = 5, FLANK = 6;
    private static final int SHOT_LIMIT = 8;
    private static final boolean TRACE = Boolean.getBoolean("forever_adventures.traceCombat");

    enum Role {
        GUARD("guard", .29, 4, 16, "iron_sword", "shield", "chainmail_helmet", "chainmail_chestplate", null, null,
            new Strike("slash", 28, 8, 2.7, 1)),
        ARCHER("archer", .27, 4, 24, "bow", null, "leather_helmet", null, null, null,
            new Strike("arrow", 38, 18, 19, 1)),
        HEAVY("heavy", .215, 6, 15, "iron_axe", null, "iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots",
            new Strike("cleave", 50, 19, 3.6, 1)),
        ASSASSIN("assassin", .36, 4, 18, "stone_sword", null, null, "leather_chestplate", null, "leather_boots",
            new Strike("lunge", 36, 10, 4.1, 1), new Strike("slash", 22, 6, 2.6, .8)),
        MAGE("mage", .25, 4, 23, "stick", null, null, null, null, null,
            new Strike("bolt", 44, 18, 17, 1)),
        COMMANDER("commander", .28, 5, 21, "iron_sword", "shield", "golden_helmet", "chainmail_chestplate", null, null,
            new Strike("rally", 46, 13, 15, 1), new Strike("cleave", 36, 13, 3.5, 1));

        final String id;
        final double speed;
        final double damage;
        final int detection;
        final Gear gear;
        final List<Strike> strikes;

        Role(String id, double speed, double damage, int detection, String weapon, String offhand,
             String head, String chest, String legs, String feet, Strike... strikes) {
            this.id = id;
            this.speed = speed;
            this.damage = damage;
            this.detection = detection;
            this.gear = new Gear(weapon, offhand, head, chest, legs, feet);
            this.strikes = List.of(strikes);
        }

        static Role find(String id) {
            for (Role role : values()) if (role.id.equals(id)) return role;
            return null;
        }
    }

    record Gear(String weapon, String offhand, String head, String chest, String legs, String feet) {}
    record Bounds(AdventureCatalog.Point from, AdventureCatalog.Point to) {
        AABB box(BlockPos origin) {
            return AABB.encapsulatingFullBlocks(from.offset(origin), to.offset(origin));
        }
    }
    record Strike(String kind, int cooldown, int windup, double range, double multiplier) {}
    record Sounds(String engage, String windup, String impact) {}
    record Squad(String id, int range, double haste) {}
    record Scaling(Double health, Double damage, Double perExtraPlayer) {}
    record Definition(Bounds area, Gear gear, Double speed, Double damage, Integer detection, Integer pursuit,
                      List<AdventureCatalog.Point> patrol, List<AdventureCatalog.Point> posts, List<Strike> attacks,
                      Sounds sounds, Scenario.Line dialogue, Squad squad, Scaling scaling, String animation) {}

    private final AdventureNpc mob;
    private final AdventureSessions service;
    private final Scenario.Enemy enemy;
    private final Role role;
    private final Definition config;
    private final BlockPos origin;
    private final Vec3 home;
    private final AABB area;
    private final int slot;
    private final String chapter;
    private final int pursuit;
    private final int detection;
    private final List<Strike> attacks;
    private final List<Projectile> shots = new ArrayList<>();
    private BlockPos safe;
    private ServerPlayer target;
    private Strike pending;
    private int strikeAt;
    private int nextStrike;
    private int nextPath;
    private int nextScan;
    private int strikeIndex;
    private int patrolIndex;
    private int rallyUntil;
    private int lostSight;
    private int returningSince = -1;
    private boolean returning;
    private boolean announced;

    AdventureCombat(AdventureNpc mob, AdventureSessions service, Scenario.Enemy enemy, int slot, String chapter) {
        this.mob = mob;
        this.service = service;
        this.enemy = enemy;
        role = Role.find(enemy.type());
        config = enemy.combat();
        this.slot = slot;
        this.chapter = chapter;
        origin = AdventureSessions.origin(slot);
        safe = enemy.at().offset(origin);
        home = Vec3.atBottomCenterOf(safe);
        area = config.area.box(origin);
        pursuit = config.pursuit == null ? 22 : config.pursuit;
        detection = config.detection == null ? role.detection : config.detection;
        attacks = config.attacks == null ? role.strikes : config.attacks;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    boolean matches(Scenario.Enemy candidate) { return enemy.equals(candidate); }

    static double scaledHealth(Scenario.Enemy enemy, double difficulty, double chapterExtra, int participants) {
        Scaling scaling = enemy.combat() == null ? null : enemy.combat().scaling();
        double bonus = scaling == null || scaling.perExtraPlayer == null ? chapterExtra : scaling.perExtraPlayer;
        double factor = scaling == null || scaling.health == null ? 1 : scaling.health;
        return Math.clamp(enemy.health() * difficulty * factor * (1 + bonus * (Math.max(1, participants) - 1)), 1, 1024);
    }

    void outfit(double difficulty, double chapterExtra, int participants, boolean fresh) {
        var scaling = config.scaling;
        var multiplier = scaling == null || scaling.damage == null ? 1 : scaling.damage;
        var partyBonus = scaling == null || scaling.perExtraPlayer == null ? 0 : scaling.perExtraPlayer;
        double base = config.damage != null ? config.damage : role.damage;
        mob.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(Math.clamp(
            base * difficulty * multiplier * (1 + partyBonus * (Math.max(1, participants) - 1)), .5, 24));
        mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(config.speed != null ? config.speed : role.speed);
        mob.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(detection);
        mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(role == Role.HEAVY ? .45 : 0);
        mob.restrictTo(BlockPos.containing(home), pursuit);
        if (!fresh) return;
        equip(EquipmentSlot.MAINHAND, gear(config.gear, role.gear, EquipmentSlot.MAINHAND));
        equip(EquipmentSlot.OFFHAND, gear(config.gear, role.gear, EquipmentSlot.OFFHAND));
        equip(EquipmentSlot.HEAD, gear(config.gear, role.gear, EquipmentSlot.HEAD));
        equip(EquipmentSlot.CHEST, gear(config.gear, role.gear, EquipmentSlot.CHEST));
        equip(EquipmentSlot.LEGS, gear(config.gear, role.gear, EquipmentSlot.LEGS));
        equip(EquipmentSlot.FEET, gear(config.gear, role.gear, EquipmentSlot.FEET));
        mob.look(enemy.look() == null ? "combat_" + role.id : enemy.look());
        mob.combatStyle(switch (config.animation == null ? "role" : config.animation) {
            case "subtle" -> 1;
            case "bold" -> 2;
            default -> role == Role.HEAVY || role == Role.MAGE || role == Role.COMMANDER ? 2 : 0;
        });
        double health = scaledHealth(enemy, difficulty, chapterExtra, participants);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        mob.setHealth((float) health);
        mob.setCanPickUpLoot(false);
    }

    private void equip(EquipmentSlot slot, String name) {
        Item item = item(name);
        mob.setItemSlot(slot, item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item));
        mob.setDropChance(slot, 0);
    }

    private static String gear(Gear overrides, Gear defaults, EquipmentSlot slot) {
        String custom = gear(overrides, slot);
        return custom == null ? gear(defaults, slot) : custom;
    }

    private static String gear(Gear gear, EquipmentSlot slot) {
        if (gear == null) return null;
        return switch (slot) {
            case MAINHAND -> gear.weapon;
            case OFFHAND -> gear.offhand;
            case HEAD -> gear.head;
            case CHEST -> gear.chest;
            case LEGS -> gear.legs;
            case FEET -> gear.feet;
            default -> null;
        };
    }

    private static Item item(String name) {
        if (name == null || name.equals("none")) return Items.AIR;
        var id = ResourceLocation.tryParse(name);
        return id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
    }

    private static boolean number(Double value, double min, double max) {
        return value == null || Double.isFinite(value) && value >= min && value <= max;
    }

    static void validate(Scenario.Enemy enemy, AdventureCatalog.Point size) throws IOException {
        var def = enemy.combat();
        require(def != null && def.area != null && inside(def.area.from, size) && inside(def.area.to, size),
            "Combat actor requires a bounded encounter area");
        var from = def.area.from;
        var to = def.area.to;
        require(from.x() <= to.x() && from.y() <= to.y() && from.z() <= to.z()
            && to.x() - from.x() <= 48 && to.y() - from.y() <= 20 && to.z() - from.z() <= 48
            && def.area.box(BlockPos.ZERO).contains(Vec3.atBottomCenterOf(enemy.at().offset(BlockPos.ZERO))), "Invalid enemy area");
        require(number(def.speed, .12, .45) && number(def.damage, .5, 18)
            && (def.detection == null || def.detection >= 4 && def.detection <= 36)
            && (def.pursuit == null || def.pursuit >= 5 && def.pursuit <= 36), "Invalid enemy attributes");
        validatePoints(def, enemy.at(), def.patrol);
        validatePoints(def, enemy.at(), def.posts);
        var role = Role.find(enemy.type());
        var strikes = def.attacks == null ? role.strikes : def.attacks;
        require(!strikes.isEmpty() && strikes.size() <= 6, "Invalid enemy attack list");
        for (Strike strike : strikes) {
            require(strike != null && strike.kind != null && switch (strike.kind) {
                case "slash", "cleave", "lunge" -> strike.range >= 1.7 && strike.range <= 5;
                case "arrow", "bolt", "rally" -> strike.range >= 4 && strike.range <= 28;
                default -> false;
            }, "Invalid enemy attack pattern");
            require(strike.windup >= 4 && strike.windup <= 60 && strike.cooldown >= 10 && strike.cooldown <= 200
                && number(strike.multiplier, .4, 2.5), "Invalid enemy attack timing or damage");
        }
        require(role != Role.ARCHER || strikes.stream().anyMatch(strike -> "arrow".equals(strike.kind)), "Archers require an arrow attack");
        require(role != Role.MAGE || strikes.stream().anyMatch(strike -> "bolt".equals(strike.kind)), "Mages require a magic bolt attack");
        require(role != Role.COMMANDER || strikes.stream().anyMatch(strike -> "rally".equals(strike.kind)), "Commanders require a rally");
        String weapon = gear(def.gear, role.gear, EquipmentSlot.MAINHAND);
        require(strikes.stream().noneMatch(strike -> strike.kind.equals("arrow")) || item(weapon) instanceof BowItem,
            "An arrow attack requires a bow in the main hand");
        for (EquipmentSlot slot : List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
                 EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
            String id = gear(def.gear, slot);
            if (id == null || id.equals("none")) continue;
            var equipment = item(id);
            require(equipment != Items.AIR && (slot.getType() == EquipmentSlot.Type.HAND
                || equipment instanceof ArmorItem armor && armor.getEquipmentSlot() == slot), "Invalid enemy equipment for " + slot);
        }
        if (def.sounds != null) {
            validateSound(def.sounds.engage);
            validateSound(def.sounds.windup);
            validateSound(def.sounds.impact);
        }
        if (def.squad != null) require(Scenario.key(def.squad.id) && def.squad.range >= 4 && def.squad.range <= 26
            && number(def.squad.haste, 0, .45), "Invalid enemy squad");
        if (def.scaling != null) require(number(def.scaling.health, .5, 2) && number(def.scaling.damage, .5, 2)
            && number(def.scaling.perExtraPlayer, 0, .45), "Invalid enemy difficulty scaling");
        require(def.animation == null || List.of("role", "subtle", "bold").contains(def.animation), "Invalid enemy animation style");
        Scenario.validate(def.dialogue);
    }

    private static void validateSound(String value) throws IOException {
        if (value == null) return;
        var id = ResourceLocation.tryParse(value);
        require(id != null && BuiltInRegistries.SOUND_EVENT.containsKey(id), "Unknown enemy sound " + value);
    }

    private static void validatePoints(Definition def, AdventureCatalog.Point home, List<AdventureCatalog.Point> route) throws IOException {
        if (route == null) return;
        require(route.size() <= 10, "Too many combat waypoints");
        AABB box = def.area.box(BlockPos.ZERO);
        Vec3 anchor = Vec3.atBottomCenterOf(home.offset(BlockPos.ZERO));
        int leash = def.pursuit == null ? 22 : def.pursuit;
        for (var point : route) {
            require(point != null, "Missing enemy waypoint");
            Vec3 pos = Vec3.atBottomCenterOf(point.offset(BlockPos.ZERO));
            require(box.contains(pos) && horizontalDistance(anchor, pos) < leash * leash, "Enemy waypoint outside its pursuit area");
        }
    }

    private static double horizontalDistance(Vec3 first, Vec3 second) {
        double x = first.x - second.x, z = first.z - second.z;
        return x*x + z*z;
    }

    private boolean contains(Vec3 point) {
        return area.contains(point) && horizontalDistance(home, point) <= pursuit * pursuit;
    }

    boolean allows(Entity victim) {
        if (!(victim instanceof ServerPlayer player) || !player.isAlive() || player.isCreative() || player.isSpectator()
            || player.level() != mob.level() || !contains(player.position())) return false;
        var session = service.current(player);
        return session != null && session.slot == slot;
    }

    @Override
    public boolean canUse() { return service.play.activeEnemy(mob); }

    @Override
    public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void stop() {
        target = null;
        mob.setTarget(null);
        cancelAction();
        mob.getNavigation().stop();
        shots.forEach(Entity::discard);
        shots.clear();
    }

    @Override
    public void tick() {
        int now = mob.tickCount;
        shots.removeIf(shot -> {
            if (shot.isRemoved()) return true;
            if (shot.tickCount <= 110 && contains(shot.position())) return false;
            shot.discard();
            return true;
        });
        if (!contains(mob.position())) {
            recover(safe);
            returning = true;
            forget();
        } else if (mob.onGround() && contains(Vec3.atBottomCenterOf(mob.blockPosition()))) {
            safe = mob.blockPosition();
        }
        if (target != null && (!allows(target) || target.distanceToSqr(mob) > (detection + 5.) * (detection + 5.))) {
            returning = true;
            forget();
        }
        if (returning) {
            returnToPost(now);
            return;
        }
        if (target == null && now >= nextScan) {
            nextScan = now + 6;
            lookForOpponent();
        }
        if (target == null) {
            patrol(now);
            return;
        }

        mob.getLookControl().setLookAt(target, 32, 30);
        boolean visible = mob.getSensing().hasLineOfSight(target);
        if (visible) lostSight = 0;
        else if (++lostSight > 100) {
            returning = true;
            forget();
            return;
        }
        if (pending != null) {
            if (now >= strikeAt) finishStrike(now, visible);
            return;
        }
        var strike = attacks.get(strikeIndex % attacks.size());
        double distance = mob.distanceToSqr(target);
        if (now >= nextStrike && visible && distance <= strike.range * strike.range) {
            beginStrike(strike, now);
            return;
        }
        if (mob.getOffhandItem().is(Items.SHIELD) && visible && distance < 16
            && nextStrike - now >= 6 && nextStrike - now <= 16) {
            if (!mob.isUsingItem()) mob.startUsingItem(InteractionHand.OFF_HAND);
            mob.combatPose(GUARD);
        } else if (mob.combatPose() == GUARD) {
            cancelAction();
        }
        if (now >= nextPath) moveForAttack(strike, now, distance, visible);
    }

    private void lookForOpponent() {
        var level = (ServerLevel) mob.level();
        double nearest = detection * detection;
        ServerPlayer found = null;
        for (var candidate : level.players()) {
            double distance = candidate.distanceToSqr(mob);
            if (distance < nearest && allows(candidate) && mob.getSensing().hasLineOfSight(candidate)) {
                nearest = distance;
                found = candidate;
            }
        }
        if (found == null) return;
        setOpponent(found);
    }

    private void setOpponent(ServerPlayer opponent) {
        target = opponent;
        mob.setTarget(opponent);
        lostSight = 0;
        if (!announced) {
            announced = true;
            sound(config.sounds == null ? null : config.sounds.engage, SoundEvents.ARMOR_EQUIP_IRON.value(), .65f);
            service.audio.line(opponent, chapter, config.dialogue);
        }
    }

    private void forget() {
        target = null;
        mob.setTarget(null);
        cancelAction();
        mob.getNavigation().stop();
        nextPath = 0;
    }

    private void returnToPost(int now) {
        if (home.distanceToSqr(mob.position()) < 1.6) {
            returning = false;
            returningSince = -1;
            if (TRACE) ForeverAdventures.LOG.info("Combat slot {} {} returned to its post", slot, role.id);
            return;
        }
        if (returningSince < 0) returningSince = now;
        if (now - returningSince > 100) {
            recover(BlockPos.containing(home));
            returning = false;
            returningSince = -1;
        } else if (now >= nextPath) {
            nextPath = now + 15;
            navigate(BlockPos.containing(home), 1.05, 1);
        }
    }

    private void recover(BlockPos anchor) {
        mob.getNavigation().stop();
        if (!safe(anchor)) anchor = BlockPos.containing(home);
        if (!safe(anchor)) return;
        mob.teleportTo(anchor.getX() + .5, anchor.getY(), anchor.getZ() + .5);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.resetFallDistance();
    }

    private boolean safe(BlockPos pos) {
        var point = Vec3.atBottomCenterOf(pos);
        return contains(point) && mob.level().hasChunkAt(pos)
            && mob.level().getBlockState(pos.below()).isFaceSturdy(mob.level(), pos.below(), Direction.UP)
            && mob.level().noCollision(mob, mob.getBoundingBox().move(point.subtract(mob.position())));
    }

    private void patrol(int now) {
        if (now < nextPath || !mob.getNavigation().isDone()) return;
        nextPath = now + 22;
        var route = config.patrol == null || config.patrol.isEmpty() ? config.posts : config.patrol;
        if (route == null || route.isEmpty()) {
            if (home.distanceToSqr(mob.position()) > 2) navigate(BlockPos.containing(home), .9, 1);
        } else {
            var point = route.get(patrolIndex++ % route.size()).offset(origin);
            navigate(point, .82, 0);
        }
    }

    private void moveForAttack(Strike strike, int now, double distance, boolean visible) {
        nextPath = now + 9;
        Vec3 toward = target.position().subtract(mob.position()).multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-toward.z, 0, toward.x).scale(mob.getId() % 2 == 0 ? 1 : -1);
        boolean ranged = "arrow".equals(strike.kind) || "bolt".equals(strike.kind);
        if (ranged && distance < 35) {
            if (offsetPath(toward.scale(-5).add(side.scale(2)), 1.12) || offsetPath(side.scale(-4), 1.12)) return;
        }
        if (ranged && !visible && config.posts != null) {
            for (var post : config.posts) {
                BlockPos point = post.offset(origin);
                if (point.distSqr(mob.blockPosition()) >= 4 && navigate(point, 1, 0)) return;
            }
        }
        if (role == Role.ASSASSIN && distance > 8 && distance < 85) {
            Vec3 advance = target.position().subtract(mob.position());
            if (offsetPath(advance.add(side.scale(3.5)), 1.18) || offsetPath(advance.subtract(side.scale(3.5)), 1.18)) {
                if (TRACE && mob.combatPose() != FLANK) ForeverAdventures.LOG.info("Combat slot {} {} began a flank", slot, role.id);
                mob.combatPose(FLANK);
                return;
            }
        }
        if (visible && distance < strike.range * strike.range) {
            mob.getNavigation().stop();
            return;
        }
        navigate(target.blockPosition(), role == Role.ASSASSIN ? 1.18 : 1.04, 1);
    }

    private boolean offsetPath(Vec3 offset, double speed) {
        Vec3 destination = mob.position().add(offset);
        BlockPos pos = BlockPos.containing(destination);
        for (int dy : new int[] {0, 1, -1, 2, -2}) {
            if (safe(pos.above(dy)) && navigate(pos.above(dy), speed, 0)) return true;
        }
        return false;
    }

    private boolean navigate(BlockPos location, double speed, int accuracy) {
        if (!contains(Vec3.atBottomCenterOf(location))) return false;
        var path = mob.getNavigation().createPath(location, accuracy);
        if (path == null || path.getNodeCount() < 2 || accuracy == 0 && !path.canReach()) return false;
        for (int index = 0; index < path.getNodeCount(); index++) {
            if (!contains(Vec3.atBottomCenterOf(path.getNodePos(index)))) return false;
        }
        return mob.getNavigation().moveTo(path, speed);
    }

    private void beginStrike(Strike strike, int now) {
        cancelAction();
        mob.getNavigation().stop();
        pending = strike;
        strikeAt = now + strike.windup;
        switch (strike.kind) {
            case "arrow" -> {
                mob.combatPose(AIM);
                mob.startUsingItem(InteractionHand.MAIN_HAND);
            }
            case "bolt" -> {
                mob.combatPose(CAST);
                particles(ParticleTypes.ENCHANT, 20);
            }
            case "rally" -> {
                mob.combatPose(SIGNAL);
                particles(ParticleTypes.ANGRY_VILLAGER, 5);
            }
            default -> {
                mob.combatPose(WINDUP);
                if (strike.kind.equals("cleave")) particles(ParticleTypes.CRIT, 8);
            }
        }
        SoundEvent warning = switch (strike.kind) {
            case "bolt" -> SoundEvents.EVOKER_PREPARE_ATTACK;
            case "rally" -> SoundEvents.PILLAGER_AMBIENT;
            default -> SoundEvents.ARMOR_EQUIP_CHAIN.value();
        };
        sound(config.sounds == null ? null : config.sounds.windup, warning, .65f);
    }

    private void finishStrike(int now, boolean visible) {
        Strike strike = pending;
        cancelAction();
        strikeIndex++;
        nextStrike = now + (int) Math.ceil(strike.cooldown * (now < rallyUntil && config.squad != null ? 1 - config.squad.haste : 1));
        if (!allows(target) || !visible || mob.distanceToSqr(target) > Math.pow(strike.range + .25, 2)) return;
        if (TRACE) ForeverAdventures.LOG.info("Combat slot {} {} executed {}", slot, role.id, strike.kind);
        double damage = mob.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) * strike.multiplier;
        mob.swing(InteractionHand.MAIN_HAND, true);
        SoundEvent impact = switch (strike.kind) {
            case "arrow" -> shootArrow(damage);
            case "bolt" -> castBolt(damage);
            case "rally" -> rally(now);
            case "cleave" -> cleave(strike.range, damage);
            case "lunge" -> {
                Vec3 delta = target.position().subtract(mob.position()).multiply(1, 0, 1);
                Vec3 approach = delta.normalize().scale(Math.min(1.4, Math.max(0, delta.length() - 1.3)));
                if (contains(mob.position().add(approach))) mob.setDeltaMovement(mob.getDeltaMovement().add(approach.scale(.6)));
                hit(target, damage, .30);
                yield SoundEvents.PLAYER_ATTACK_KNOCKBACK;
            }
            default -> {
                hit(target, damage, .15);
                yield SoundEvents.PLAYER_ATTACK_STRONG;
            }
        };
        sound(config.sounds == null ? null : config.sounds.impact, impact, .85f);
    }

    private void cancelAction() {
        pending = null;
        if (mob.isUsingItem()) mob.stopUsingItem();
        mob.combatPose(IDLE);
    }

    private void hit(ServerPlayer player, double damage, double knockback) {
        if (player.hurt(mob.damageSources().mobAttack(mob), (float) damage)) {
            player.knockback(knockback, mob.getX() - player.getX(), mob.getZ() - player.getZ());
            if (TRACE) ForeverAdventures.LOG.info("Combat slot {} {} landed a melee hit for {} base damage", slot, role.id, damage);
        }
    }

    private SoundEvent cleave(double reach, double damage) {
        particles(ParticleTypes.SWEEP_ATTACK, 3);
        Vec3 eye = target.position().subtract(mob.position()).multiply(1, 0, 1).normalize();
        for (var player : ((ServerLevel) mob.level()).players()) {
            Vec3 delta = player.position().subtract(mob.position());
            if (allows(player) && delta.lengthSqr() <= reach * reach && mob.getSensing().hasLineOfSight(player)
                && (player == target || eye.dot(delta.multiply(1, 0, 1).normalize()) >= .45)) hit(player, damage, .55);
        }
        return SoundEvents.PLAYER_ATTACK_SWEEP;
    }

    private SoundEvent shootArrow(double damage) {
        var arrow = new Arrow(mob.level(), mob, new ItemStack(Items.ARROW), mob.getMainHandItem());
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        arrow.setBaseDamage(damage / 1.7);
        double x = target.getX() - arrow.getX(), z = target.getZ() - arrow.getZ();
        arrow.shoot(x, target.getY(.48) - arrow.getY() + Math.sqrt(x*x + z*z) * .112, z, 1.65f, 2f);
        launch(arrow);
        return SoundEvents.SKELETON_SHOOT;
    }

    private SoundEvent castBolt(double damage) {
        var bolt = AdventureNpc.BOLT.get().create(mob.level());
        if (bolt != null) {
            bolt.setPos(mob.getX(), mob.getEyeY() - .18, mob.getZ());
            bolt.setOwner(mob);
            bolt.damage((float) damage);
            bolt.shoot(target.getX() - bolt.getX(), target.getY(.57) - bolt.getY(), target.getZ() - bolt.getZ(), .78f, 0);
            launch(bolt);
        }
        return SoundEvents.EVOKER_CAST_SPELL;
    }

    private void launch(Projectile projectile) {
        AdventurePlay.markProjectile(projectile, slot);
        if (shots.size() >= SHOT_LIMIT) shots.removeFirst().discard();
        if (mob.level().addFreshEntity(projectile)) {
            shots.add(projectile);
            if (TRACE) ForeverAdventures.LOG.info("Combat slot {} {} launched {}", slot, role.id, projectile.getType());
        }
    }

    private SoundEvent rally(int now) {
        particles(ParticleTypes.HAPPY_VILLAGER, 22);
        var squad = config.squad;
        if (squad == null) return SoundEvents.RAID_HORN.value();
        int coordinated = 0;
        for (var ally : mob.level().getEntitiesOfClass(AdventureNpc.class, mob.getBoundingBox().inflate(squad.range))) {
            var combat = ally.combat();
            if (ally == mob || combat == null || combat.slot != slot || combat.config.squad == null
                || !combat.config.squad.id.equals(squad.id) || !combat.canUse()) continue;
            combat.rallyUntil = ally.tickCount + 100;
            combat.nextStrike = Math.min(combat.nextStrike, ally.tickCount + 7);
            if (combat.target == null && combat.allows(target)) {
                combat.returning = false;
                combat.returningSince = -1;
                combat.setOpponent(target);
            }
            combat.particles(ParticleTypes.HAPPY_VILLAGER, 8);
            coordinated++;
        }
        if (TRACE) ForeverAdventures.LOG.info("Combat slot {} {} rallied {} matching allies", slot, role.id, coordinated);
        return SoundEvents.RAID_HORN.value();
    }

    private void particles(net.minecraft.core.particles.SimpleParticleType type, int count) {
        ((ServerLevel) mob.level()).sendParticles(type, mob.getX(), mob.getY(.84), mob.getZ(), count, .38, .25, .38, .08);
    }

    private void sound(String key, SoundEvent fallback, float volume) {
        var event = key == null ? fallback : BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.parse(key));
        mob.level().playSound(null, mob, event, SoundSource.HOSTILE, volume, 1);
    }
}
