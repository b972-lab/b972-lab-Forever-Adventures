package dev.foreveradventures;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class AdventurePlay {
    static final int INTERVAL = 10;
    private static final String OWNED = "fa_scene";
    private static final String PREFIX = "fa_slot:";
    private static final String ACTOR = "fa_actor:";
    private static final String ENEMY = "fa_enemy:";
    private final AdventureSessions service;
    private final Map<Integer, Runtime> runtime = new HashMap<>();

    AdventurePlay(AdventureSessions service) { this.service = service; }

    private record UseInput(BlockPos position, int tick) {}

    static final class Runtime {
        final Map<String, Entity> entities = new HashMap<>();
        int stage = -1;
        int heldTicks;
        int activeTicks;
        int relayDeadline;
        final Map<UUID, UseInput> interactions = new HashMap<>();
        int finale = 360;
        boolean foreignEditLogged;
        final AdventureBoss.Fight boss = new AdventureBoss.Fight();
    }

    void tick(int now) {
        if (now % INTERVAL != 0) return;
        Map<Integer, List<ServerPlayer>> groups = new HashMap<>();
        for (ServerPlayer player : List.copyOf(service.level().players())) {
            var session = service.current(player);
            var chapter = session == null ? null : service.compatible(session);
            if (chapter == null || session.stage != AdventureJournal.Stage.READY) {
                service.login(player);
                continue;
            }
            if (!inside(player, session, chapter)) {
                checkpoint(player, session, chapter);
                continue;
            }
            groups.computeIfAbsent(session.slot, ignored -> new ArrayList<>()).add(player);
        }
        for (var session : List.copyOf(service.state().sessions.values())) {
            if (service.failure() != null) return;
            var chapter = service.compatible(session);
            if (chapter == null || session.stage != AdventureJournal.Stage.READY) continue;
            var party = groups.getOrDefault(session.slot, List.of());
            Runtime cache = runtime.computeIfAbsent(session.slot, ignored -> new Runtime());
            if (session.objective >= chapter.scenario().goals().size()) {
                cache.finale -= INTERVAL;
                if (party.isEmpty() || cache.finale <= -600
                    || cache.finale <= 0 && party.stream().noneMatch(player -> service.audio.hasDialogue(player, now))) service.reset(session);
                continue;
            }
            if (party.isEmpty()) {
                cache.boss.close();
                continue;
            }
            Scene scene = new Scene(session, chapter, party, cache, now);
            if (cache.stage != session.objective) {
                cache.stage = session.objective;
                cache.heldTicks = 0;
                cache.activeTicks = 0;
                cache.relayDeadline = 0;
                cache.boss.close();
                scene.reapplyChanges();
                scene.paintControls(scene.goal(), false);
                scene.removeObsoleteEnemies();
                scene.broadcast(scene.goal().cue());
            }
            cache.activeTicks += INTERVAL;
            if (now % 40 == 0) {
                scene.showObjective();
                scene.markers();
            }
            scene.actors();
            for (ServerPlayer player : party) service.audio.score(player, chapter);
            AdventureMechanics.get(scene.goal().kind()).tick(scene);
        }
        runtime.entrySet().removeIf(entry -> {
            if (service.state().sessions.containsKey(entry.getKey())) return false;
            entry.getValue().boss.close();
            return true;
        });
    }

    private static boolean inside(ServerPlayer player, AdventureJournal.Session session, AdventureCatalog.Chapter chapter) {
        BlockPos origin = AdventureSessions.origin(session.slot);
        var size = chapter.manifest().size();
        return player.getX() >= origin.getX() && player.getX() < origin.getX() + size.x()
            && player.getZ() >= origin.getZ() && player.getZ() < origin.getZ() + size.z()
            && player.getY() >= origin.getY() - 3 && player.getY() < origin.getY() + size.y() + 4;
    }

    static Vec3 entry(AdventureJournal.Session session, AdventureCatalog.Chapter chapter) {
        var goals = chapter.scenario().goals();
        var checkpoint = session.objective <= 0 ? chapter.manifest().start()
            : goals.get(Math.min(session.objective, goals.size() - 1)).checkpoint();
        return Vec3.atBottomCenterOf(checkpoint.offset(AdventureSessions.origin(session.slot)));
    }

    static void checkpoint(ServerPlayer player, AdventureJournal.Session session, AdventureCatalog.Chapter chapter) {
        Vec3 position = entry(session, chapter);
        player.teleportTo(player.serverLevel(), position.x, position.y, position.z, player.getYRot(), 0);
        player.resetFallDistance();
    }

    void block(ServerPlayer player, BlockPos pos) {
        var scene = scene(player);
        if (scene == null || !scene.useAllowed(player, pos)) return;
        for (var secret : scene.chapter.scenario().secrets()) {
            if (!secret.at().offset(scene.origin()).equals(pos)) continue;
            var profile = service.state().profiles.computeIfAbsent(player.getUUID(), ignored -> new AdventureJournal.Profile());
            if (profile.secrets.add(scene.session.chapter + ":" + secret.id()) && service.commit()) {
                AdventureSessions.say(player, "Discovery recorded · " + secret.name());
                scene.line(player, secret.clue());
            }
            return;
        }
        if (scene.level().getBlockState(pos).getBlock() instanceof AdventureControl && scene.switchAt(pos) < 0) {
            AdventureSessions.say(player, "This control is for another objective. Use /fa journal to see your next step.");
            return;
        }
        AdventureMechanics.get(scene.goal().kind()).block(scene, player, pos);
    }

    void actor(ServerPlayer player, Entity actor) {
        var scene = scene(player);
        if (scene == null || slot(actor) != scene.session.slot) return;
        String id = suffix(actor, ACTOR);
        if (id == null) return;
        if (actor instanceof AdventureNpc npc) npc.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        boolean objectiveActor = id.equals(scene.goal().actor());
        if (objectiveActor) AdventureMechanics.get(scene.goal().kind()).actor(scene, player, id);
        for (var definition : scene.chapter.scenario().actors()) {
            if (!definition.id().equals(id)) continue;
            if (player.isShiftKeyDown() && definition.lore() != null && !objectiveActor) {
                scene.line(player, definition.lore());
            } else if (definition.shop() != null && scene.session.objective < scene.chapter.scenario().goals().size()) {
                service.shop.open(player, scene.session, definition, actor);
                if (!objectiveActor) scene.line(player, definition.greeting());
            } else if (!objectiveActor) {
                scene.line(player, definition.greeting());
            }
            break;
        }
    }

    boolean defeated(Entity enemy) {
        int slot = slot(enemy);
        if (slot <= 0 || service.failure() != null) return false;
        var session = service.state().sessions.get(slot);
        var key = suffix(enemy, ENEMY);
        if (session == null || session.stage != AdventureJournal.Stage.READY || key == null
            || !key.startsWith(session.objective + ":")) return false;
        return !session.flags.add("kill:" + key) || service.commit();
    }

    void dirty(int slot) {
        Runtime cache = runtime.get(slot);
        if (cache != null) cache.stage = -1;
    }

    void clean(AdventureJournal.Session session) {
        Runtime cached = runtime.get(session.slot);
        if (cached != null) cached.boss.close();
        for (Entity entity : List.copyOf(ownedEntities(session.slot))) entity.discard();
    }

    boolean validOwned(Entity entity) {
        int slot = slot(entity);
        var session = service.state().sessions.get(slot);
        return session != null && session.stage == AdventureJournal.Stage.READY;
    }

    private List<Entity> ownedEntities(int slot) {
        List<Entity> result = new ArrayList<>();
        for (Entity entity : service.level().getAllEntities()) {
            if (owned(entity) && slot(entity) == slot) result.add(entity);
        }
        return result;
    }

    static boolean owned(Entity entity) { return entity.getTags().contains(OWNED); }

    static int slot(Entity entity) {
        String suffix = suffix(entity, PREFIX);
        if (suffix == null) return -1;
        try { return Integer.parseInt(suffix); }
        catch (NumberFormatException exception) { return -1; }
    }

    private static String suffix(Entity entity, String prefix) {
        for (var tag : entity.getTags()) {
            if (tag.startsWith(prefix)) return tag.substring(prefix.length());
        }
        return null;
    }

    private Scene scene(ServerPlayer player) {
        var session = service.current(player);
        if (session == null || service.failure() != null || session.stage != AdventureJournal.Stage.READY) return null;
        var chapter = service.compatible(session);
        if (chapter == null || session.objective >= chapter.scenario().goals().size()) return null;
        return new Scene(session, chapter,
            service.level().getPlayers(candidate -> service.current(candidate) == session),
            runtime.computeIfAbsent(session.slot, ignored -> new Runtime()), player.getServer().getTickCount());
    }

    String journal(ServerPlayer player) {
        var scene = scene(player);
        if (scene == null) return "You are outside an active chapter.";
        return scene.goal().title() + scene.counter() + " · " + scene.goal().hint();
    }

    final class Scene {
        private final AdventureJournal.Session session;
        private final AdventureCatalog.Chapter chapter;
        private final List<ServerPlayer> party;
        private final Runtime cache;
        private final int now;

        Scene(AdventureJournal.Session session, AdventureCatalog.Chapter chapter, List<ServerPlayer> party, Runtime cache, int now) {
            this.session = session;
            this.chapter = chapter;
            this.party = party;
            this.cache = cache;
            this.now = now;
        }

        AdventureJournal.Session session() { return session; }
        Runtime runtime() { return cache; }
        Scenario.Goal goal() { return chapter.scenario().goals().get(session.objective); }
        BlockPos origin() { return AdventureSessions.origin(session.slot); }
        ServerLevel level() { return service.level(); }
        boolean commit() { return service.commit(); }

        boolean useAllowed(ServerPlayer player, BlockPos pos) {
            var input = new UseInput(pos.immutable(), now);
            var last = cache.interactions.put(player.getUUID(), input);
            if (last == null) return true;
            // Holding Use repeats packets. A held switch should supply one deliberate input.
            int elapsed = now - last.tick();
            return elapsed >= (last.position().equals(pos) ? 10 : 4);
        }

        boolean near(AdventureCatalog.Point local, double radius) {
            Vec3 center = Vec3.atBottomCenterOf(local.offset(origin()));
            return party.stream().anyMatch(player -> player.distanceToSqr(center) <= radius * radius);
        }

        void announce(String message) {
            party.forEach(player -> AdventureSessions.say(player, message));
        }

        void line(ServerPlayer player, Scenario.Line line) {
            service.audio.line(player, session.chapter, line);
        }

        void broadcast(Scenario.Line line) {
            party.forEach(player -> service.audio.story(player, session.chapter, line, null));
        }

        void showObjective() {
            Component current = Component.literal(goal().title() + counter() + "  (" + (session.objective + 1) + "/"
                + chapter.scenario().goals().size() + ")");
            party.forEach(player -> player.displayClientMessage(current, true));
        }

        String counter() {
            if (goal().labels() != null) return " · " + session.progress + "/" + goal().labels().size() + " activated";
            if (goal().enemies() != null && !goal().enemies().isEmpty() && !"boss".equals(goal().kind())) {
                long dead = session.flags.stream().filter(flag -> flag.startsWith("kill:")).count();
                return " · " + dead + "/" + goal().enemies().size() + " defeated";
            }
            return "";
        }

        void markers() {
            if (now % 80 != 0) return;
            var points = goal().labels() == null ? List.of(goal().target()) : goal().switches();
            for (ServerPlayer player : party) {
                if (!service.markers(player.getUUID())) continue;
                for (int i = 0; i < points.size(); i++) {
                    if (goal().labels() != null && session.flags.contains("switch:" + i)) continue;
                    var marker = points.get(i).offset(origin());
                    if (player.distanceToSqr(Vec3.atCenterOf(marker)) > 32 * 32) continue;
                    level().sendParticles(player, ParticleTypes.END_ROD, false, marker.getX() + .5, marker.getY() + 1.35,
                        marker.getZ() + .5, 8, .18, .19, .18, .015);
                }
            }
        }

        int switchAt(BlockPos pos) {
            var switches = goal().switches();
            if (switches == null) return -1;
            for (int i = 0; i < switches.size(); i++) {
                if (switches.get(i).offset(origin()).equals(pos)) return i;
            }
            return -1;
        }

        void beginRelay() {
            int seconds = goal().seconds();
            if (party.size() > 1) {
                seconds = goal().cooperativeSeconds() == null ? Math.max(12, seconds * 2 / 3) : goal().cooperativeSeconds();
            }
            cache.relayDeadline = now + seconds * 20;
            announce("Signal charged for " + seconds + " seconds.");
        }

        int relayTimeRemaining() {
            if (session.progress == 0) return 0;
            int remaining = cache.relayDeadline - now;
            if (cache.relayDeadline != 0 && remaining > 0) {
                if (remaining % 100 == 0) announce("Signal expires in " + remaining / 20 + " seconds.");
                return (remaining + 19) / 20;
            }
            cache.relayDeadline = 0;
            session.progress = 0;
            session.flags.removeIf(flag -> flag.startsWith("switch:"));
            if (service.commit()) announce("The signal faded. Charge the relays again.");
            return 0;
        }

        void recordSwitch(ServerPlayer player, int count, int pressed) {
            session.progress = count;
            if (goal().labels() != null) {
                var objective = goal();
                boolean completed = count >= objective.labels().size();
                if (completed) advance();
                else if (service.commit()) paintControls(objective, false);
                if (service.failure() != null) return;
                var pos = objective.switches().get(pressed).offset(origin());
                var center = Vec3.atCenterOf(pos);
                level().sendParticles(ParticleTypes.WAX_ON,center.x,center.y + .32,center.z,25,.28,.43,.28,.08);
                level().playSound(null,pos,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,1.1f,1.05f);
                announce(objective.labels().get(pressed) + " activated · " + count + "/" + objective.labels().size());
                if (!completed) showObjective();
                return;
            }
            if (count >= goal().switches().size()) advance();
            else if (service.commit()) {
                AdventureSessions.say(player, "Switches activated " + count + "/" + goal().switches().size());
                player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, .7f, 1.2f);
            }
        }

        void advance() {
            var previous = goal();
            session.objective++;
            session.progress = 0;
            session.flags.clear();
            boolean done = session.objective >= chapter.scenario().goals().size();
            if (done) {
                for (ServerPlayer player : party) {
                    var profile = service.state().profiles.computeIfAbsent(player.getUUID(), ignored -> new AdventureJournal.Profile());
                    profile.completed.add(session.chapter);
                    profile.trophies.add(session.chapter);
                }
            }
            if (!service.commit()) return;
            apply(previous);
            for (ServerPlayer player : party) {
                service.audio.story(player, session.chapter, previous.outcome(), previous.cutscene() == null ? null : viewer -> {
                    if (service.current(viewer) == session) {
                        service.cinematics.play(viewer, previous.cutscene(), origin(), previous.target());
                    }
                });
            }
            if (done) {
                announce("Chapter complete · Trophy recorded: " + chapter.scenario().trophy());
                announce("The gate returns the party shortly. Use /fa trophies to see your collection.");
            } else {
                announce("Objective complete · " + previous.title());
                announce("Next · " + goal().title());
                announce(goal().hint());
                showObjective();
            }
        }

        void reapplyChanges() {
            for (int i = 0; i < session.objective; i++) apply(chapter.scenario().goals().get(i));
        }

        void editBlock(BlockPos pos, net.minecraft.world.level.block.state.BlockState desired) {
            var existing = level().getBlockState(pos);
            if (existing == desired) return;
            if (existing.hasBlockEntity() || !chapter.allowsScriptEdit(pos.subtract(origin()), existing)) {
                if (!cache.foreignEditLogged) {
                    ForeverAdventures.LOG.warn("Skipping an environmental edit over a foreign block in session {} at {}",
                        session.slot, pos.toShortString());
                    cache.foreignEditLogged = true;
                }
                return;
            }
            level().setBlock(pos, desired, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        void paintControls(Scenario.Goal objective, boolean completed) {
            if (objective.labels() == null) return;
            for (int i = 0; i < objective.switches().size(); i++) {
                var pos = objective.switches().get(i).offset(origin());
                var current = level().getBlockState(pos);
                if (current.getBlock() instanceof AdventureControl) {
                    editBlock(pos, AdventureControl.activate(current, completed || session.flags.contains("switch:" + i)));
                }
            }
        }

        private void apply(Scenario.Goal completed) {
            paintControls(completed, true);
            if (completed.circuit() != null) AdventureCircuit.paint(this, completed.circuit(), completed.circuit().desired());
            if (completed.decorate() != null) for (var edit : completed.decorate()) {
                var material = BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(edit.block())).defaultBlockState();
                editBlock(edit.at().offset(origin()), material);
            }
            if (completed.open() == null) return;
            for (var box : completed.open()) {
                for (BlockPos p : BlockPos.betweenClosed(box.from().offset(origin()), box.to().offset(origin()))) {
                    editBlock(p, Blocks.AIR.defaultBlockState());
                }
            }
        }

        void actors() {
            for (var actor : chapter.scenario().actors()) {
                if (actor.firstObjective() != null && session.objective + 1 < actor.firstObjective() || !near(actor.at(), 32)) continue;
                var key = ACTOR + actor.id();
                Entity existing = find(key);
                if (existing instanceof Mob npc && actor.companion()) {
                    ServerPlayer closest = party.stream().min(java.util.Comparator.comparingDouble(npc::distanceToSqr)).orElse(null);
                    if (closest != null && npc.distanceToSqr(closest) > 9 && npc.distanceToSqr(closest) < 100) {
                        npc.getNavigation().moveTo(closest, .78);
                    }
                }
                if (existing != null) continue;
                var npc = AdventureNpc.TYPE.get().create(level());
                if (npc == null) continue;
                npc.setInvulnerable(true);
                npc.look(actor.look());
                npc.setSilent(true);
                place(npc, actor.at(), actor.name(), key);
            }
        }

        private Entity find(String key) {
            Entity remembered = cache.entities.get(key);
            if (remembered != null && !remembered.isRemoved() && remembered.isAlive()) return remembered;
            cache.entities.remove(key);
            for (Entity entity : ownedEntities(session.slot)) {
                if (entity.getTags().contains(key) && entity.isAlive()) {
                    cache.entities.put(key, entity);
                    return entity;
                }
            }
            return null;
        }

        private void place(Mob mob, AdventureCatalog.Point at, String name, String key) {
            mob.moveTo(Vec3.atBottomCenterOf(at.offset(origin())));
            mob.setCustomName(Component.literal(name));
            mob.setCustomNameVisible(true);
            mob.setPersistenceRequired();
            mob.addTag(OWNED);
            mob.addTag(PREFIX + session.slot);
            mob.addTag(key);
            if (level().addFreshEntity(mob)) cache.entities.put(key, mob);
        }

        void removeObsoleteEnemies() {
            for (Entity entity : ownedEntities(session.slot)) {
                var key = suffix(entity, ENEMY);
                if (key != null && (!key.startsWith(session.objective + ":") || session.flags.contains("kill:" + key))) entity.discard();
            }
        }

        void encounter(boolean boss) {
            var objective = goal();
            if (!near(objective.target(), 40)) {
                if (boss) cache.boss.close();
                return;
            }
            var scaling = chapter.manifest().encounterScaling();
            double scale = scaling.forDifficulty(session.difficulty);
            int dead = 0;
            for (int i = 0; i < objective.enemies().size(); i++) {
                String id = session.objective + ":" + i;
                if (session.flags.contains("kill:" + id)) {
                    dead++;
                    continue;
                }
                var enemy = objective.enemies().get(i);
                String key = ENEMY + id;
                Entity existing = find(key);
                if (existing == null) {
                    Entity entity;
                    if ("duelist".equals(enemy.type())) {
                        var duelist = AdventureNpc.TYPE.get().create(level());
                        if (duelist != null) {
                            duelist.look(enemy.look());
                            duelist.armAsBoss();
                        }
                        entity = duelist;
                    } else {
                        entity = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.withDefaultNamespace(enemy.type())).create(level());
                    }
                    if (entity instanceof Mob mob) {
                        var health = mob.getAttribute(Attributes.MAX_HEALTH);
                        if (health != null) {
                            double value = Math.min(1024, enemy.health() * scale * (1 + scaling.perExtraPlayer() * (Math.max(1, party.size()) - 1)));
                            health.setBaseValue(value);
                            mob.setHealth((float) value);
                        }
                        var damage = mob.getAttribute(Attributes.ATTACK_DAMAGE);
                        if (damage != null) damage.setBaseValue(Math.min(7, Math.max(2, damage.getBaseValue() * scale)));
                        if (mob instanceof net.minecraft.world.entity.monster.Zombie zombie) {
                            zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
                                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_HELMET));
                        }
                        place(mob, enemy.at(), enemy.name(), key);
                    }
                } else if (boss && existing instanceof Mob mob) {
                    cache.boss.tick(mob, party, objective.boss(), scale, now);
                }
            }
            if (dead == objective.enemies().size()) {
                if (boss) cache.boss.close();
                advance();
            }
        }
    }
}
