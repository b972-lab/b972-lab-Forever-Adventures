package dev.foreveradventures;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

final class AdventureBoss {
    record Pattern(String kind, int cooldown, int windup, double range, double width, float damage, String warning, String animation) {
        Pattern(String kind, int cooldown, int windup, double range, double width, float damage, String warning) {
            this(kind, cooldown, windup, range, width, damage, warning, null);
        }
        String clip(String stage) { return (animation == null ? kind : animation) + "_" + stage; }
    }
    record Moment(int ticks, Scenario.Line dialogue, AdventureCinematics.Cut camera, String look, String pose,
                  Double scale, Double lift, String animation, List<Scenario.Decoration> transform, Integer spread) {
        Moment(int ticks, Scenario.Line dialogue, AdventureCinematics.Cut camera, String look, String pose, Double scale) {
            this(ticks, dialogue, camera, look, pose, scale, null, null, null, null);
        }
    }
    record Phase(double healthAtMost, List<Pattern> attacks, Moment entrance) {
        Phase(double healthAtMost, List<Pattern> attacks) { this(healthAtMost, attacks, null); }
    }
    record Moves(List<Phase> phases, Boolean managed, Moment intro, Integer recovery, Integer leash, Boolean precision) {
        Moves(List<Phase> phases) { this(phases, null, null, null, null, null); }
        Moves(List<Phase> phases, Boolean managed, Moment intro, Integer recovery, Integer leash) {
            this(phases, managed, intro, recovery, leash, null);
        }
        boolean choreographed() { return Boolean.TRUE.equals(managed); }
        boolean precise() { return Boolean.TRUE.equals(precision); }
    }

    private static final Moves CLASSIC = new Moves(List.of(
        new Phase(1, List.of(new Pattern("burst", 150, 20, 4, 0, 5, "The floor trembles. Back away from the king!"))),
        new Phase(.5, List.of(new Pattern("burst", 100, 20, 6, 0, 5, "The floor trembles. Back away from the king!")))
    ));
    private static final Set<String> KINDS = Set.of("burst", "mark", "fan", "lane", "sweep", "combo", "slam", "shockwave", "charge", "leap", "volley", "beam", "blast");
    private static final boolean TRACE = Boolean.getBoolean("forever_adventures.traceBoss");
    private static final double HEIGHT_BAND = 3.2;
    private static final double TARGET_RANGE = 18;

    static void validate(Moves moves) throws IOException { validate(moves, null); }

    static void validate(Moves moves, AdventureCatalog.Point size) throws IOException {
        if (moves == null) return;
        AdventureCatalog.require(moves.phases != null && !moves.phases.isEmpty() && moves.phases.size() <= 5,
            "Boss requires one to five phases");
        AdventureCatalog.require(moves.recovery == null || moves.recovery >= 10 && moves.recovery <= 100,
            "Boss recovery must be ten to one hundred ticks");
        AdventureCatalog.require(!moves.precise() || moves.choreographed(), "Precise timing requires a managed boss");
        AdventureCatalog.require(moves.leash == null || moves.leash >= 6 && moves.leash <= 24, "Invalid boss arena radius");
        validateMoment(moves.intro, moves.choreographed(), size);
        double upper = 2;
        for (Phase phase : moves.phases) {
            AdventureCatalog.require(phase != null && Double.isFinite(phase.healthAtMost) && phase.healthAtMost > 0
                && phase.healthAtMost <= 1 && phase.healthAtMost < upper && (upper != 2 || phase.healthAtMost == 1)
                && phase.attacks != null && !phase.attacks.isEmpty() && phase.attacks.size() <= 8, "Invalid boss phase");
            upper = phase.healthAtMost;
            validateMoment(phase.entrance, moves.choreographed(), size);
            for (Pattern pattern : phase.attacks) {
                AdventureCatalog.require(pattern != null && pattern.kind != null && KINDS.contains(pattern.kind)
                    && (moves.choreographed() || Set.of("burst", "mark", "fan", "lane").contains(pattern.kind))
                    && (!pattern.kind.equals("combo") || moves.precise())
                    && pattern.cooldown >= 40 && pattern.cooldown <= 600 && pattern.cooldown % 10 == 0
                    && pattern.windup >= 20 && pattern.windup < pattern.cooldown && pattern.windup % 10 == 0
                    && pattern.range >= 2 && pattern.range <= 16 && pattern.damage > 0 && pattern.damage <= 20
                    && AdventureCatalog.text(pattern.warning, 130) && (pattern.animation == null
                        || moves.precise() && Scenario.key(pattern.animation) && pattern.animation.length() <= 48), "Invalid boss attack");
                AdventureCatalog.require(switch (pattern.kind) {
                    case "fan", "sweep", "combo" -> pattern.width >= 15 && pattern.width <= 67;
                    case "lane", "charge", "beam", "leap" -> pattern.width >= 1 && pattern.width <= 5;
                    default -> pattern.width == 0;
                }, "Invalid boss attack width");
            }
        }
    }

    private static void validateMoment(Moment moment, boolean managed, AdventureCatalog.Point size) throws IOException {
        if (moment == null) return;
        AdventureCatalog.require(managed && moment.ticks >= 20 && moment.ticks <= AdventureCinematics.MAX_TICKS
            && (moment.look == null || AdventureNpc.validLook(moment.look))
            && (moment.scale == null || moment.scale >= .8 && moment.scale <= 1.7)
            && (moment.lift == null || moment.lift >= .5 && moment.lift <= 5)
            && (moment.animation == null || Scenario.key(moment.animation))
            && (moment.pose == null || Set.of("idle", "signal", "cast", "guard", "seated").contains(moment.pose)), "Invalid boss entrance");
        Scenario.validate(moment.dialogue);
        if (size != null) AdventureCinematics.validate(moment.camera, size);
        if (moment.transform != null) {
            AdventureCatalog.require(moment.transform.size() <= 128 && (moment.spread == null || moment.spread >= 10 && moment.spread <= moment.ticks / 2), "Too many boss transformation cells");
            if (size != null) for (var edit : moment.transform) {
                AdventureCatalog.require(Scenario.allowedDecoration(edit, size), "Invalid boss transformation");
            }
        }
        AdventureCatalog.require(moment.camera == null || moment.ticks >= moment.camera.frames().getLast().tick(),
            "Boss can resume before entrance camera finishes");
    }

    record Strike(Pattern pattern, Vec3 origin, Vec3 forward, int end) {
        private static final Vec3 FORWARD = new Vec3(0, 0, 1);

        static Strike aim(Pattern pattern, Vec3 source, Vec3 target, int now) {
            Vec3 direction = new Vec3(target.x - source.x, 0, target.z - source.z);
            direction = direction.lengthSqr() < 1e-6 ? FORWARD : direction.normalize();
            return new Strike(pattern, Set.of("mark", "blast").contains(pattern.kind) ? target : source, direction, now + pattern.windup);
        }

        boolean contains(Vec3 position) {
            Vec3 relative = position.subtract(origin);
            if (Math.abs(relative.y) > HEIGHT_BAND) return false;
            double length = Math.hypot(relative.x, relative.z);
            double along = relative.x * forward.x + relative.z * forward.z;
            double cross = relative.x * forward.z - relative.z * forward.x;
            return switch (pattern.kind) {
                case "fan", "sweep", "combo" -> length <= pattern.range && along >= length * Math.cos(Math.toRadians(pattern.width));
                case "lane", "charge", "beam", "leap" -> along >= 0 && along <= pattern.range && Math.abs(cross) <= pattern.width;
                default -> length <= pattern.range;
            };
        }

        List<Vec3> outline() {
            List<Vec3> points = new ArrayList<>();
            switch (pattern.kind) {
                case "fan", "sweep", "combo" -> {
                    double heading = Math.atan2(forward.z, forward.x);
                    double half = Math.toRadians(pattern.width);
                    for (int index = 0; index <= 16; index++) {
                        double angle = heading - half + 2 * half * index / 16;
                        points.add(origin.add(pattern.range * Math.cos(angle), .25, pattern.range * Math.sin(angle)));
                    }
                    edges(points, heading - half, heading + half);
                }
                case "lane", "charge", "beam", "leap" -> {
                    double x = -forward.z * pattern.width;
                    double z = forward.x * pattern.width;
                    for (int index = 0; index <= 12; index++) {
                        Vec3 along = origin.add(forward.scale(pattern.range * index / 12));
                        points.add(along.add(x, .25, z));
                        points.add(along.add(-x, .25, -z));
                    }
                }
                default -> {
                    for (int index = 0; index < 26; index++) {
                        double angle = index * Math.PI / 13;
                        points.add(origin.add(pattern.range * Math.cos(angle), .25, pattern.range * Math.sin(angle)));
                    }
                }
            }
            return points;
        }

        private void edges(List<Vec3> points, double left, double right) {
            for (int i = 1; i < 7; i++) {
                double r = pattern.range * i / 7;
                points.add(origin.add(r * Math.cos(left), .25, r * Math.sin(left)));
                points.add(origin.add(r * Math.cos(right), .25, r * Math.sin(right)));
            }
        }
    }

    static final class Fight {
        private ServerBossEvent bar;
        private int phase = -1;
        private int sequence;
        private int ready;
        private Strike strike;
        private final StagedFight staged = new StagedFight();

        void tick(Mob boss, List<ServerPlayer> party, Moves configured, double scale, int now, int slot,
                  Vec3 anchor, Consumer<Moment> cue) {
            if (configured != null && configured.choreographed() && boss instanceof AdventureNpc actor) {
                staged.tick(actor, party, configured, scale, now, slot, anchor, cue);
            } else {
                tickClassic(boss, party, configured, scale, now);
            }
        }

        private void tickClassic(Mob boss, List<ServerPlayer> party, Moves configured, double scale, int now) {
            List<ServerPlayer> spectators = party.stream().filter(player -> player.distanceToSqr(boss) < 45 * 45).toList();
            if (spectators.isEmpty()) {
                close();
                return;
            }
            if (bar == null) {
                bar = new ServerBossEvent(boss.getName(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
            }
            for (var player : List.copyOf(bar.getPlayers())) if (!spectators.contains(player)) bar.removePlayer(player);
            spectators.forEach(bar::addPlayer);
            float remaining = Math.clamp(boss.getHealth() / boss.getMaxHealth(), 0, 1);
            bar.setProgress(remaining);

            if (strike != null) {
                if (now - strike.end < 0) {
                    if (now % 20 == 0) particles(boss, strike, false);
                    return;
                }
                resolve(boss, spectators, strike, scale);
                ready = now + strike.pattern.cooldown - strike.pattern.windup;
                strike = null;
                return;
            }

            Moves moves = configured == null ? CLASSIC : configured;
            int newPhase = 0;
            for (int i = 1; i < moves.phases.size(); i++) if (remaining <= moves.phases.get(i).healthAtMost) newPhase = i;
            if (phase != newPhase) {
                phase = newPhase;
                sequence = 0;
                ready = now + moves.phases.get(phase).attacks.getFirst().cooldown
                    - moves.phases.get(phase).attacks.getFirst().windup;
            }
            if (now - ready < 0) return;
            var target = spectators.stream().filter(player -> !player.isCreative() && !player.isSpectator()
                    && player.distanceToSqr(boss) <= TARGET_RANGE * TARGET_RANGE)
                .min(Comparator.comparingDouble(boss::distanceToSqr)).orElse(null);
            if (target == null) return;
            var attacks = moves.phases.get(phase).attacks;
            var pattern = attacks.get(sequence);
            sequence = (sequence + 1) % attacks.size();
            strike = Strike.aim(pattern, boss.position(), target.position(), now);
            for (ServerPlayer player : spectators) {
                player.displayClientMessage(Component.literal(pattern.warning), true);
                player.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.HOSTILE, .8f, .65f);
            }
            particles(boss, strike, false);
        }

        private static void resolve(Mob boss, List<ServerPlayer> party, Strike strike, double scale) {
            particles(boss, strike, true);
            boss.level().playSound(null, boss.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, .5f, .82f);
            float damage = (float) (strike.pattern.damage * scale);
            for (ServerPlayer player : party) {
                if (strike.contains(player.position()) && !player.isCreative() && !player.isSpectator()) {
                    player.hurt(boss.damageSources().mobAttack(boss), damage);
                }
            }
        }

        private static void particles(Mob boss, Strike strike, boolean release) {
            if (boss.level() instanceof net.minecraft.server.level.ServerLevel level) {
                var type = release ? ParticleTypes.CLOUD : ParticleTypes.FLAME;
                for (Vec3 point : strike.outline()) level.sendParticles(type, point.x, point.y, point.z, 1, 0, .03, 0, 0);
            }
        }

        void close() {
            staged.close();
            if (bar != null) bar.removeAllPlayers();
            bar = null;
            strike = null;
            phase = -1;
        }
    }

    private enum State { WAIT, INTRO, SEEK, WINDUP, SWEEP, WAVE, LUNGE, RECOVER }

    private static final class StagedFight {
        private AdventureNpc actor;
        private ServerBossEvent bar;
        private State state = State.WAIT;
        private int deadline;
        private int phase = -1;
        private int attack;
        private int nextPath;
        private int waveStep;
        private int nextImpact;
        private int attackStarted;
        private int slot;
        private Strike aimed;
        private final Set<UUID> hit = new HashSet<>();
        private final List<Arrow> arrows = new ArrayList<>();
        private Vec3 last;
        private Vec3 liftBase;
        private Moment entrance;
        private int entered;

        void tick(AdventureNpc boss, List<ServerPlayer> party, Moves moves, double scale, int now, int session,
                  Vec3 anchor, Consumer<Moment> cue) {
            if (actor != boss) {
                close();
                actor = boss;
                slot = session;
            }
            int leash = moves.leash == null ? 16 : moves.leash;
            var audience = party.stream().filter(player -> player.distanceToSqr(anchor) <= 38 * 38).toList();
            if (audience.isEmpty()) {
                close();
                return;
            }
            if (boss.distanceToSqr(anchor) > leash * leash || boss.getY() < anchor.y - 4) {
                if (boss.level().noCollision(boss, boss.getBoundingBox().move(anchor.subtract(boss.position())))) {
                    boss.teleportTo(anchor.x, anchor.y, anchor.z);
                    boss.setDeltaMovement(Vec3.ZERO);
                }
                stopAttack(now, moves);
            }
            if (bar == null) bar = new ServerBossEvent(boss.getName(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
            for (var player : List.copyOf(bar.getPlayers())) if (!audience.contains(player)) bar.removePlayer(player);
            audience.forEach(bar::addPlayer);
            float fraction = Math.clamp(boss.getHealth() / boss.getMaxHealth(), 0, 1);
            bar.setProgress(fraction);
            arrows.removeIf(arrow -> {
                if (arrow.isRemoved()) return true;
                if (arrow.tickCount <= 80 && arrow.distanceToSqr(anchor) <= leash * leash) return false;
                arrow.discard();
                return true;
            });
            var target = audience.stream().filter(p -> !p.isCreative() && !p.isSpectator()
                    && p.distanceToSqr(anchor) <= leash * leash)
                .min(Comparator.comparingDouble(boss::distanceToSqr)).orElse(null);
            if (state == State.WAIT) {
                if (target == null) return;
                intro(moves.intro, now, cue);
                return;
            }
            if (state == State.INTRO) {
                if (now < deadline) {
                    lift(now);
                    return;
                }
                lower();
                boss.setInvulnerable(false);
                boss.combatPose(AdventureCombat.IDLE);
                state = State.SEEK;
            }
            int current = 0;
            for (int i = 1; i < moves.phases.size(); i++) if (fraction <= moves.phases.get(i).healthAtMost) current = i;
            if (phase != current) {
                phase = current;
                if (TRACE) ForeverAdventures.LOG.info("Boss slot {} entered phase {}", slot, phase + 1);
                attack = 0;
                aimed = null;
                hit.clear();
                Moment transition = moves.phases.get(phase).entrance;
                if (transition != null) {
                    intro(transition, now, cue);
                    return;
                }
                stopAttack(now, moves);
            }
            if (state == State.WAVE) {
                if (!moves.precise() || now >= nextImpact) wave(audience, scale, now, moves);
                return;
            }
            if (state == State.SWEEP) {
                sweep(audience, scale, now, moves);
                return;
            }
            if (state == State.LUNGE) {
                lunge(audience, scale, now, moves);
                return;
            }
            if (state == State.WINDUP) {
                if (now >= deadline) execute(audience, scale, now, moves, anchor, leash);
                else if (now % 20 == 0) Fight.particles(boss, aimed, false);
                return;
            }
            if (state == State.RECOVER && now < deadline) return;
            state = State.SEEK;
            boss.combatPose(AdventureCombat.IDLE);
            if (target == null) return;
            face(boss, target.position().add(0, 1.3, 0));
            var patterns = moves.phases.get(phase).attacks;
            var pattern = patterns.get(attack % patterns.size());
            double distance = boss.distanceToSqr(target);
            double startRange = Math.min(18, pattern.range + ("slam".equals(pattern.kind) ? .75 : 2));
            if (distance > startRange * startRange || !boss.getSensing().hasLineOfSight(target)) {
                if (now >= nextPath) {
                    boss.getNavigation().moveTo(target, 1.02);
                    nextPath = now + 20;
                }
                return;
            }
            attack++;
            boss.getNavigation().stop();
            aimed = Strike.aim(pattern, boss.position(), target.position(), now);
            state = State.WINDUP;
            deadline = now + Math.max(20, (int) Math.ceil(pattern.windup / Math.sqrt(scale)));
            if (moves.precise()) boss.animate(pattern.clip("windup"), deadline - now);
            boss.combatPose(switch (pattern.kind) {
                case "beam", "blast", "volley" -> AdventureCombat.CAST;
                case "charge", "leap" -> AdventureCombat.GUARD;
                default -> AdventureCombat.WINDUP;
            });
            audience.forEach(p -> p.displayClientMessage(Component.literal(pattern.warning), true));
            boss.level().playSound(null, boss, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, .65f, .75f);
            Fight.particles(boss, aimed, false);
        }

        private void intro(Moment moment, int now, Consumer<Moment> cue) {
            actor.getNavigation().stop();
            state = State.INTRO;
            deadline = now + (moment == null ? 10 : moment.ticks);
            entrance = moment;
            entered = now;
            actor.setInvulnerable(true);
            if (moment == null) return;
            if (moment.lift != null) {
                liftBase = actor.position();
                actor.setNoGravity(true);
                actor.setDeltaMovement(Vec3.ZERO);
            }
            if (moment.animation != null) actor.animate(moment.animation, moment.ticks);
            if (moment.look != null) actor.look(moment.look);
            if (moment.scale != null) {
                var size = actor.getAttribute(Attributes.SCALE);
                if (size != null) size.setBaseValue(moment.scale);
            }
            actor.combatPose(switch (moment.pose == null ? "idle" : moment.pose) {
                case "signal" -> AdventureCombat.SIGNAL;
                case "cast" -> AdventureCombat.CAST;
                case "guard" -> AdventureCombat.GUARD;
                case "seated" -> AdventureNpc.BOSS_SIT;
                default -> AdventureCombat.IDLE;
            });
            cue.accept(moment);
        }

        private void lift(int now) {
            if (liftBase == null || entrance == null) return;
            double time = (now - entered) / (double) entrance.ticks;
            double height = entrance.lift * Math.sin(Math.PI * time);
            Vec3 destination = liftBase.add(0, height, 0);
            if (actor.level().noCollision(actor, actor.getBoundingBox().move(destination.subtract(actor.position())))) {
                actor.setPos(destination.x, destination.y, destination.z);
            }
            actor.setDeltaMovement(Vec3.ZERO);
            actor.resetFallDistance();
        }

        private void lower() {
            if (liftBase != null) {
                actor.setNoGravity(false);
                actor.resetFallDistance();
                liftBase = null;
            }
            entrance = null;
        }

        private void execute(List<ServerPlayer> audience, double scale, int now, Moves moves, Vec3 anchor, int leash) {
            actor.swing(InteractionHand.MAIN_HAND, true);
            hit.clear();
            attackStarted = now;
            if (moves.precise()) actor.animate(aimed.pattern.clip("impact"), switch (aimed.pattern.kind) {
                case "sweep" -> 10;
                case "combo" -> 20;
                case "leap", "charge" -> 20;
                case "slam", "shockwave" -> 16;
                default -> 12;
            });
            if (TRACE) ForeverAdventures.LOG.info("Boss slot {} executed {}", slot, aimed.pattern.kind);
            switch (aimed.pattern.kind) {
                case "sweep", "combo" -> {
                    if (!moves.precise()) {
                        impact(SoundEvents.PLAYER_ATTACK_SWEEP, ParticleTypes.SWEEP_ATTACK);
                        damage(audience, scale, player -> aimed.contains(player.position()) && actor.getSensing().hasLineOfSight(player));
                        stopAttack(now, moves);
                        return;
                    }
                    state = State.SWEEP;
                    deadline = now + (aimed.pattern.kind.equals("combo") ? 20 : 10);
                    impact(SoundEvents.PLAYER_ATTACK_SWEEP, ParticleTypes.SWEEP_ATTACK);
                    sweep(audience, scale, now, moves);
                }
                case "slam", "shockwave" -> {
                    actor.combatPose(AdventureNpc.BOSS_IMPACT);
                    state = State.WAVE;
                    waveStep = 0;
                    impact(SoundEvents.IRON_GOLEM_ATTACK, ParticleTypes.CLOUD);
                    wave(audience, scale, now, moves);
                }
                case "charge", "leap" -> {
                    actor.combatPose(AdventureNpc.BOSS_LUNGE);
                    state = State.LUNGE;
                    deadline = now + 20;
                    last = actor.position();
                    Vec3 desired = last.add(aimed.forward.scale(Math.min(aimed.pattern.range, 8)));
                    if (desired.distanceToSqr(anchor) <= leash * leash) {
                        Vec3 force = aimed.forward.scale("leap".equals(aimed.pattern.kind) ? 1.1 : 1.25);
                        actor.setDeltaMovement(force.x, "leap".equals(aimed.pattern.kind) ? .54 : .15, force.z);
                        actor.hasImpulse = true;
                    }
                    impact(SoundEvents.RAVAGER_ATTACK, ParticleTypes.POOF);
                }
                case "volley" -> {
                    volley();
                    impact(SoundEvents.SKELETON_SHOOT, ParticleTypes.CRIT);
                    stopAttack(now, moves);
                }
                case "beam" -> {
                    ServerLevel level = (ServerLevel) actor.level();
                    Vec3 start = actor.getEyePosition();
                    for (int i = 1; i <= 24; i++) {
                        Vec3 point = start.add(aimed.forward.scale(aimed.pattern.range * i / 24));
                        if (!level.getBlockState(BlockPos.containing(point)).getCollisionShape(level, BlockPos.containing(point)).isEmpty()) break;
                        level.sendParticles(ParticleTypes.END_ROD, point.x, point.y, point.z, 2, .1, .12, .1, 0);
                    }
                    impact(SoundEvents.WARDEN_SONIC_BOOM, ParticleTypes.ELECTRIC_SPARK);
                    damage(audience, scale, player -> aimed.contains(player.position()) && actor.getSensing().hasLineOfSight(player));
                    stopAttack(now, moves);
                }
                default -> {
                    impact("blast".equals(aimed.pattern.kind) ? SoundEvents.GENERIC_EXPLODE.value() : SoundEvents.PLAYER_ATTACK_SWEEP,
                        "blast".equals(aimed.pattern.kind) ? ParticleTypes.WITCH : ParticleTypes.SWEEP_ATTACK);
                    if ("blast".equals(aimed.pattern.kind)) {
                        var level = (ServerLevel) actor.level();
                        Vec3 origin = aimed.origin;
                        level.sendParticles(ParticleTypes.EXPLOSION, origin.x, origin.y + .55, origin.z, 1, 0, 0, 0, 0);
                    }
                    damage(audience, scale, player -> aimed.contains(player.position()) && actor.getSensing().hasLineOfSight(player));
                    stopAttack(now, moves);
                }
            }
        }

        private void wave(List<ServerPlayer> audience, double scale, int now, Moves moves) {
            nextImpact = now + 4;
            double outer = aimed.pattern.range * ++waveStep / 4;
            double inner = Math.max(0, outer - aimed.pattern.range / 4 - .8);
            var level = (ServerLevel) actor.level();
            for (int index = 0; index < 36; index++) {
                double angle = index * Math.TAU / 36;
                Vec3 p = aimed.origin.add(Math.cos(angle) * outer, .2, Math.sin(angle) * outer);
                level.sendParticles(ParticleTypes.CLOUD, p.x, p.y, p.z, 1, .08, .12, .08, .025);
            }
            damage(audience, scale, player -> {
                Vec3 delta = player.position().subtract(aimed.origin);
                double distance = Math.hypot(delta.x, delta.z);
                return delta.y >= -1.5 && delta.y < .9 && distance >= inner && distance <= outer
                    && actor.getSensing().hasLineOfSight(player);
            });
            if (waveStep >= 4) stopAttack(now, moves);
        }

        private void sweep(List<ServerPlayer> audience, double scale, int now, Moves moves) {
            int elapsed = now - attackStarted;
            if (elapsed == 10) {
                hit.clear();
                impact(SoundEvents.PLAYER_ATTACK_SWEEP, ParticleTypes.SWEEP_ATTACK);
            }
            double fraction = (elapsed % 10) / 9d;
            if (elapsed >= 10) fraction = 1 - fraction;
            double angle = Math.toRadians((2 * fraction - 1) * aimed.pattern.width);
            Vec3 direction = aimed.forward.yRot((float) angle);
            var level = (ServerLevel) actor.level();
            Vec3 edge = aimed.origin.add(direction.scale(aimed.pattern.range * .65)).add(0, 1, 0);
            if (now % 2 == 0) level.sendParticles(ParticleTypes.SWEEP_ATTACK, edge.x, edge.y, edge.z, 1, 0, 0, 0, 0);
            damage(audience, scale, player -> {
                Vec3 offset = player.position().subtract(aimed.origin);
                Vec3 flat = offset.multiply(1, 0, 1);
                return Math.abs(offset.y) <= 2.5 && flat.lengthSqr() <= aimed.pattern.range * aimed.pattern.range
                    && flat.normalize().dot(direction) >= .88 && actor.getSensing().hasLineOfSight(player);
            });
            if (now + 1 >= deadline) stopAttack(now, moves);
        }

        private void lunge(List<ServerPlayer> audience, double scale, int now, Moves moves) {
            Vec3 current = actor.position();
            Vec3 length = current.subtract(last);
            if (moves.precise() && aimed.pattern.kind.equals("leap")) {
                if (now - attackStarted > 3 && actor.onGround() || now >= deadline) {
                    if (actor.onGround()) {
                        impact(SoundEvents.IRON_GOLEM_ATTACK, ParticleTypes.CLOUD);
                        damage(audience, scale, player -> player.distanceToSqr(current) <= aimed.pattern.width * aimed.pattern.width);
                    }
                    stopAttack(now, moves);
                }
                return;
            }
            damage(audience, scale, player -> {
                double portion = Math.clamp(player.position().subtract(last).dot(length) / Math.max(.01, length.lengthSqr()), 0, 1);
                return player.distanceToSqr(last.add(length.scale(portion))) <= aimed.pattern.width * aimed.pattern.width;
            });
            last = current;
            if (now >= deadline) stopAttack(now, moves);
        }

        private void volley() {
            if (arrows.size() > 10) return;
            for (int ray = -2; ray <= 2; ray++) {
                Vec3 direction = aimed.forward.yRot(ray * .15f);
                Arrow arrow = new Arrow(actor.level(), actor, new ItemStack(Items.ARROW), null);
                arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
                arrow.setBaseDamage(aimed.pattern.damage / 1.8);
                arrow.shoot(direction.x, .045, direction.z, 1.8f, 0);
                AdventurePlay.markProjectile(arrow, slot);
                if (actor.level().addFreshEntity(arrow)) arrows.add(arrow);
            }
        }

        private void damage(List<ServerPlayer> audience, double scale, java.util.function.Predicate<ServerPlayer> within) {
            for (var player : audience) {
                if (!player.isCreative() && !player.isSpectator() && within.test(player) && hit.add(player.getUUID())) {
                    player.hurt(actor.damageSources().mobAttack(actor), (float) (aimed.pattern.damage * scale));
                }
            }
        }

        private void impact(net.minecraft.sounds.SoundEvent sound, SimpleParticleType particle) {
            var level = (ServerLevel) actor.level();
            level.playSound(null, actor, sound, SoundSource.HOSTILE, .8f, .9f);
            level.sendParticles(particle, actor.getX(), actor.getY() + 1, actor.getZ(), 12, .48, .42, .48, .05);
        }

        private void stopAttack(int now, Moves moves) {
            var pattern = aimed == null ? null : aimed.pattern;
            aimed = null;
            actor.getNavigation().stop();
            actor.combatPose(AdventureNpc.BOSS_RECOVERY);
            actor.setInvulnerable(false);
            state = State.RECOVER;
            int recovery = moves.recovery == null ? 18 : moves.recovery;
            deadline = now + Math.max(recovery, pattern == null ? 0 : pattern.cooldown - pattern.windup);
        }

        private static void face(Mob mob, Vec3 target) {
            mob.getLookControl().setLookAt(target.x, target.y, target.z, 60, 45);
        }

        void close() {
            if (bar != null) bar.removeAllPlayers();
            if (actor != null && actor.isAlive()) {
                lower();
                actor.setInvulnerable(false);
                actor.animate("", 1);
                actor.combatPose(AdventureCombat.IDLE);
                actor.getNavigation().stop();
            }
            arrows.forEach(Arrow::discard);
            arrows.clear();
            hit.clear();
            bar = null;
            actor = null;
            aimed = null;
            state = State.WAIT;
            phase = -1;
            nextPath = 0;
        }
    }

    private AdventureBoss() {}
}
