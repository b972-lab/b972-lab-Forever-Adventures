package dev.foreveradventures;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class AdventurePlay {
    static final int INTERVAL = 10;
    private static final String OWNED = "fa_scene";
    private static final String PREFIX = "fa_slot:";
    private static final String ACTOR = "fa_actor:";
    private static final String ENEMY = "fa_enemy:";
    private static final String SHOT = "fa_combat_shot";
    private static final String HABITAT = "fa_habitat:";
    private static final TicketType<Integer> ENCOUNTER = TicketType.create("forever_adventures_encounter", Integer::compare, 60);
    private final AdventureSessions service;
    private final Map<Integer, Runtime> runtime = new HashMap<>();

    AdventurePlay(AdventureSessions service) { this.service = service; }

    private record UseInput(BlockPos position, int tick) {}

    static final class Runtime {
        final Map<String, Entity> entities = new HashMap<>();
        final Set<ChunkPos> encounterChunks = new HashSet<>();
        final Map<String, AdventureResidents.Activity> residents = new HashMap<>();
        boolean residentDirty;
        int stage = -1;
        int heldTicks;
        int activeTicks;
        int relayDeadline;
        final Map<UUID, UseInput> interactions = new HashMap<>();
        final Map<UUID, Set<String>> greeted = new HashMap<>();
        final Map<String, Integer> speaking = new HashMap<>();
        final Map<String, AdventureGate.Opening> gates = new HashMap<>();
        int conversationUntil;
        AdventureTransformation bossTransform;
        final List<AdventureTransformation> sceneTransforms = new ArrayList<>();
        int finale = 360;
        boolean foreignEditLogged;
        final AdventureBoss.Fight boss = new AdventureBoss.Fight();
    }

    void tick(int now) {
        if (now % INTERVAL != 0) {
            for (var session : service.state().sessions.values()) {
                var cache = runtime.get(session.slot);
                if (cache == null || cache.stage != session.objective || session.stage != AdventureJournal.Stage.READY) continue;
                var chapter = service.compatible(session);
                if (chapter == null || session.objective >= chapter.scenario().goals().size()) continue;
                var goal = chapter.scenario().goals().get(session.objective);
                if (goal.boss() == null || !goal.boss().precise()) continue;
                var boss = cache.entities.get(ENEMY + session.objective + ":0");
                if (!(boss instanceof Mob mob) || !mob.isAlive()) continue;
                var party = service.level().getPlayers(player -> service.current(player) == session);
                if (!party.isEmpty()) new Scene(session, chapter, party, cache, now).tickBoss(mob, goal.enemies().getFirst());
            }
            return;
        }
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
                releaseEncounterChunks(session.slot, cache);
                if (!cache.residents.isEmpty()) new Scene(session, chapter, party, cache, now).residents();
                continue;
            }
            Scene scene = new Scene(session, chapter, party, cache, now);
            scene.gates();
            cache.sceneTransforms.removeIf(transform -> transform.update(scene, now));
            if (cache.stage != session.objective) {
                cache.stage = session.objective;
                cache.heldTicks = 0;
                cache.activeTicks = 0;
                cache.relayDeadline = 0;
                cache.conversationUntil = 0;
                cache.bossTransform = null;
                cache.boss.close();
                releaseEncounterChunks(session.slot, cache);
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
            scene.residents();
            if (now % 10 == 0) scene.populate(now % 20 == 0);
            for (ServerPlayer player : party) service.audio.score(player, chapter, scene.goal().kind());
            AdventureMechanics.get(scene.goal().kind()).tick(scene);
        }
        runtime.entrySet().removeIf(entry -> {
            if (service.state().sessions.containsKey(entry.getKey())) return false;
            entry.getValue().boss.close();
            releaseEncounterChunks(entry.getKey(), entry.getValue());
            return true;
        });
    }

    private static boolean inside(Entity player, AdventureJournal.Session session, AdventureCatalog.Chapter chapter) {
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
        if (scene == null) return;
        var options = scene.controlAt(pos);
        if (!scene.useAllowed(player, pos, options)) return;
        if (options != null && options.requiredItem() != null) {
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(options.requiredItem()));
            if (!player.getMainHandItem().is(item) && !player.getOffhandItem().is(item)) {
                player.displayClientMessage(Component.literal("Hold ").append(item.getDescription()), true);
                return;
            }
        }
        for (var secret : scene.chapter.scenario().secrets()) {
            if (!secret.at().offset(scene.origin()).equals(pos)) continue;
            var profile = service.state().profiles.computeIfAbsent(player.getUUID(), ignored -> new AdventureJournal.Profile());
            if (profile.secrets.add(scene.session.chapter + ":" + secret.id()) && service.commit()) {
                player.displayClientMessage(Component.literal("Discovery · " + secret.name()), true);
                scene.line(player, secret.clue());
            }
            return;
        }
        if (scene.level().getBlockState(pos).getBlock() instanceof AdventureControl && scene.switchAt(pos) < 0) {
            player.displayClientMessage(Component.literal("This control is inactive"), true);
            return;
        }
        AdventureMechanics.get(scene.goal().kind()).block(scene, player, pos);
    }

    void actor(ServerPlayer player, Entity actor) {
        var scene = scene(player);
        if (scene == null || slot(actor) != scene.session.slot) return;
        String id = suffix(actor, ACTOR);
        if (id == null) return;
        if (actor instanceof AdventureNpc npc) scene.gesture(npc, player, id);
        boolean objectiveActor = id.equals(scene.goal().actor());
        if (objectiveActor) AdventureMechanics.get(scene.goal().kind()).actor(scene, player, id);
        for (var definition : scene.chapter.scenario().actors()) {
            if (!definition.id().equals(id)) continue;
            if (definition.routine() != null && !objectiveActor && scene.session.residentVisits.add(id)) service.commit();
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
        if (cache != null) {
            cache.stage = -1;
            cache.sceneTransforms.clear();
        }
    }

    void flushResidents() {
        boolean changed = false;
        for (var session : service.state().sessions.values()) {
            var cache = runtime.get(session.slot);
            var chapter = service.compatible(session);
            if (cache == null || chapter == null || session.stage != AdventureJournal.Stage.READY) continue;
            var scene = new Scene(session, chapter, List.of(), cache, service.level().getServer().getTickCount());
            for (var entry : cache.residents.entrySet()) {
                var entity = cache.entities.get(ACTOR + entry.getKey());
                if (entity instanceof AdventureNpc npc && !npc.isRemoved() && npc.onGround()) {
                    scene.snapshot(entry.getKey(), npc, entry.getValue());
                }
            }
            changed |= cache.residentDirty;
        }
        if (changed) service.commit();
    }

    void clean(AdventureJournal.Session session) {
        Runtime cached = runtime.get(session.slot);
        if (cached != null) {
            cached.boss.close();
            releaseEncounterChunks(session.slot, cached);
        }
        for (Entity entity : List.copyOf(ownedEntities(session.slot))) entity.discard();
    }

    boolean validOwned(Entity entity) {
        int slot = slot(entity);
        var session = service.state().sessions.get(slot);
        return session != null && session.stage == AdventureJournal.Stage.READY;
    }

    boolean activeEnemy(Entity entity) {
        int slot = slot(entity);
        var session = service.state().sessions.get(slot);
        var key = suffix(entity, ENEMY);
        return service.failure() == null && entity.isAlive() && session != null && session.stage == AdventureJournal.Stage.READY
            && key != null && key.startsWith(session.objective + ":") && !session.flags.contains("kill:" + key);
    }

    private void releaseEncounterChunks(int slot, Runtime cache) {
        for (ChunkPos chunk : cache.encounterChunks) service.level().getChunkSource().removeRegionTicket(ENCOUNTER, chunk, 2, slot);
        cache.encounterChunks.clear();
    }

    private List<Entity> ownedEntities(int slot) {
        List<Entity> result = new ArrayList<>();
        for (Entity entity : service.level().getAllEntities()) {
            if (owned(entity) && slot(entity) == slot) result.add(entity);
        }
        return result;
    }

    static boolean owned(Entity entity) { return entity.getTags().contains(OWNED); }

    AdventureNpc cinematicActor(int slot, String id) {
        for (Entity entity : ownedEntities(slot)) {
            if (entity instanceof AdventureNpc actor && actor.isAlive()
                && (id.equals(suffix(actor, ACTOR)) || id.equals("boss") && actor.scriptedBoss() && activeEnemy(actor))) return actor;
        }
        return null;
    }

    void cinematicTransform(int slot, List<Scenario.Decoration> edits, AdventureCatalog.Point center, int ticks) {
        var cache = runtime.get(slot);
        if (cache != null && cache.sceneTransforms.size() < 4) {
            cache.sceneTransforms.add(new AdventureTransformation(edits, center, service.level().getServer().getTickCount(), ticks));
        }
    }

    static boolean combatShot(Entity entity) { return entity.getTags().contains(SHOT); }
    static boolean ambient(Entity entity) { return suffix(entity, HABITAT) != null && owned(entity); }

    static void markProjectile(Entity entity, int slot) {
        entity.addTag(OWNED);
        entity.addTag(PREFIX + slot);
        entity.addTag(SHOT);
    }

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

        Scenario.Control controlAt(BlockPos pos) {
            if (goal().controls() == null) return null;
            int index = switchAt(pos);
            return index < 0 ? null : goal().controls().get(index);
        }

        boolean useAllowed(ServerPlayer player, BlockPos pos, Scenario.Control options) {
            var input = new UseInput(pos.immutable(), now);
            var last = cache.interactions.put(player.getUUID(), input);
            if (last == null) return true;
            // Holding Use repeats packets. A held switch should supply one deliberate input.
            int elapsed = now - last.tick();
            int repeat = options == null || options.cooldown() == null ? 10 : options.cooldown();
            return elapsed >= (last.position().equals(pos) ? repeat : 4);
        }

        boolean near(AdventureCatalog.Point local, double radius) {
            Vec3 center = Vec3.atBottomCenterOf(local.offset(origin()));
            return party.stream().anyMatch(player -> player.distanceToSqr(center) <= radius * radius);
        }

        void announce(String message) {
            party.forEach(player -> AdventureSessions.say(player, message));
        }

        void feedback(String message) {
            party.forEach(player -> player.displayClientMessage(Component.literal(message), true));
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
            party.forEach(player -> {
                if (player.connection.hasChannel(BookNetwork.Objective.TYPE)) {
                    net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                        new BookNetwork.Objective(current.getString(), goal().hint()));
                } else player.displayClientMessage(current, true);
            });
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
            feedback("Signal charged for " + seconds + " seconds.");
        }

        int relayTimeRemaining() {
            if (session.progress == 0) return 0;
            int remaining = cache.relayDeadline - now;
            if (cache.relayDeadline != 0 && remaining > 0) {
                if (remaining % 100 == 0) feedback("Signal expires in " + remaining / 20 + " seconds.");
                return (remaining + 19) / 20;
            }
            cache.relayDeadline = 0;
            session.progress = 0;
            session.flags.removeIf(flag -> flag.startsWith("switch:"));
            if (service.commit()) {
                paintControls(goal(), false);
                showObjective();
                feedback("The signal faded. Charge the relays again.");
            }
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
                var options = objective.controls() == null ? null : objective.controls().get(pressed);
                var particle = options == null || options.particle() == null ? ParticleTypes.WAX_ON
                    : (net.minecraft.core.particles.SimpleParticleType) BuiltInRegistries.PARTICLE_TYPE.get(ResourceLocation.parse(options.particle()));
                var sound = options == null || options.sound() == null ? SoundEvents.AMETHYST_BLOCK_CHIME
                    : BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.parse(options.sound()));
                level().sendParticles(particle,center.x,center.y + .32,center.z,25,.28,.43,.28,.08);
                level().playSound(null,pos,sound,SoundSource.BLOCKS,1.1f,1.05f);
                if (!completed) showObjective();
                return;
            }
            if (count >= goal().switches().size()) advance();
            else if (service.commit()) {
                showObjective();
                player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, .7f, 1.2f);
            }
        }

        void advance() { advance(false); }

        private void advance(boolean voiced) {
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
            if (previous.motion() != null) {
                cache.gates.put(previous.id(), new AdventureGate.Opening(now, 0));
                level().playSound(null, previous.open().getFirst().from().offset(origin()),
                    SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, .95f, .62f);
            }
            apply(previous);
            for (ServerPlayer player : party) {
                java.util.function.Consumer<ServerPlayer> show = previous.cutscene() == null ? null : viewer -> {
                    if (service.current(viewer) == session) {
                        service.cinematics.play(viewer, previous.cutscene(), origin(), previous.target());
                    }
                };
                if (previous.motion() != null) {
                    if (show != null) show.accept(player);
                    service.audio.timed(player, session.chapter, previous.outcome());
                } else service.audio.story(player, session.chapter, voiced ? null : previous.outcome(), show);
            }
            if (done) {
                announce("Chapter complete · Trophy recorded: " + chapter.scenario().trophy());
                announce("The gate returns the party shortly. Use /fa trophies to see your collection.");
            } else {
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

        boolean editable(BlockPos pos, net.minecraft.world.level.block.state.BlockState current) {
            return chapter.allowsScriptEdit(pos.subtract(origin()), current);
        }

        void gates() {
            var iter = cache.gates.entrySet().iterator();
            while (iter.hasNext()) {
                var entry = iter.next();
                var plan = chapter.gates().get(entry.getKey());
                var active = entry.getValue();
                int next = plan.stepAt(now - active.tick());
                if (next == active.step() || !plan.place(this, next)) continue;
                if (next == plan.frames().size() - 1) iter.remove();
                else entry.setValue(new AdventureGate.Opening(active.tick(), next));
            }
        }

        void paintControls(Scenario.Goal objective, boolean completed) {
            if (objective.labels() == null) return;
            for (int i = 0; i < objective.switches().size(); i++) {
                var pos = objective.switches().get(i).offset(origin());
                var current = level().getBlockState(pos);
                if (AdventureControl.supports(current)) {
                    editBlock(pos, AdventureControl.activate(current, completed || session.flags.contains("switch:" + i)));
                }
            }
        }

        private void apply(Scenario.Goal completed) {
            paintControls(completed, true);
            if (completed.circuit() != null) AdventureCircuit.paint(this, completed.circuit(), completed.circuit().desired());
            paint(completed.decorate());
            if (completed.motion() != null) {
                if (!cache.gates.containsKey(completed.id())) {
                    var plan = chapter.gates().get(completed.id());
                    if (!plan.place(this, plan.frames().size() - 1)) {
                        cache.gates.put(completed.id(), new AdventureGate.Opening(now - plan.ticks(), -1));
                    }
                }
                return;
            }
            if (completed.open() == null) return;
            for (var box : completed.open()) {
                for (BlockPos p : BlockPos.betweenClosed(box.from().offset(origin()), box.to().offset(origin()))) {
                    editBlock(p, Blocks.AIR.defaultBlockState());
                }
            }
        }

        private void paint(List<Scenario.Decoration> edits) {
            if (edits != null) for (var edit : edits) {
                var material = BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(edit.block())).defaultBlockState();
                editBlock(edit.at().offset(origin()), material);
            }
        }

        void gesture(AdventureNpc actor, ServerPlayer player, String id) {
            actor.getNavigation().stop();
            actor.getLookControl().setLookAt(player, 36, 30);
            actor.combatPose(AdventureNpc.TALK);
            cache.speaking.put(id, now + 40);
        }

        void proximityConversation() {
            var objective = goal();
            if (objective.proximity() == null) return;
            String started = "dialogue:" + objective.id();
            if (session.flags.contains(started)) {
                if (cache.conversationUntil == 0) {
                    cache.conversationUntil = now + objective.outcome().ticks() + 5;
                    for (var player : party) service.audio.story(player, session.chapter, objective.outcome(), null);
                }
                if (now - cache.conversationUntil >= 0) advance(true);
                return;
            }
            if (!(find(ACTOR + objective.actor()) instanceof AdventureNpc speaker)) return;
            int range = objective.proximity();
            var listener = party.stream().filter(player -> player.distanceToSqr(speaker) <= range * range
                && player.hasLineOfSight(speaker)).min(java.util.Comparator.comparingDouble(speaker::distanceToSqr)).orElse(null);
            if (listener == null || party.stream().anyMatch(player -> service.audio.hasDialogue(player, now))) return;
            session.flags.add(started);
            if (!service.commit()) return;
            gesture(speaker, listener, objective.actor());
            cache.speaking.put(objective.actor(), now + objective.outcome().ticks());
            cache.conversationUntil = now + objective.outcome().ticks() + 5;
            for (var player : party) service.audio.story(player, session.chapter, objective.outcome(), null);
        }

        void actors() {
            for (var actor : chapter.scenario().actors()) {
                if (actor.routine() != null) continue;
                if (actor.firstObjective() != null && session.objective + 1 < actor.firstObjective() || !near(actor.at(), 32)) continue;
                var key = ACTOR + actor.id();
                Entity existing = find(key);
                if (existing instanceof Mob npc && actor.companion()) {
                    ServerPlayer closest = party.stream().min(java.util.Comparator.comparingDouble(npc::distanceToSqr)).orElse(null);
                    if (closest != null && npc.distanceToSqr(closest) > 9 && npc.distanceToSqr(closest) < 100) {
                        npc.getNavigation().moveTo(closest, .78);
                    }
                }
                if (existing instanceof AdventureNpc present) {
                    Integer until = cache.speaking.get(actor.id());
                    if (until != null && now - until >= 0) {
                        if (present.combatPose() == AdventureNpc.TALK) present.combatPose(AdventureCombat.IDLE);
                        cache.speaking.remove(actor.id());
                    }
                    if (actor.approach() != null) {
                        int radius = actor.approachRange() == null ? 4 : actor.approachRange();
                        for (var player : party) {
                            if (player.distanceToSqr(present) <= radius * radius && player.hasLineOfSight(present)
                                && cache.greeted.computeIfAbsent(player.getUUID(), ignored -> new HashSet<>()).add(actor.id())) {
                                gesture(present, player, actor.id());
                                line(player, actor.approach());
                            }
                        }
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

        boolean inside(Entity actor) { return AdventurePlay.inside(actor, session, chapter); }

        boolean unobserved(Entity actor) {
            return party.stream().noneMatch(player -> player.distanceToSqr(actor) <= 18 * 18
                || player.distanceToSqr(actor) <= 42 * 42 && player.hasLineOfSight(actor));
        }

        void residents() {
            for (var definition : chapter.scenario().actors()) {
                var routine = definition.routine();
                if (routine == null || definition.firstObjective() != null && session.objective + 1 < definition.firstObjective()) continue;
                var key = ACTOR + definition.id();
                var uuid = AdventureResidents.identity(session.slot, definition.id());
                var saved = session.residents.get(definition.id());
                var location = AdventureResidents.location(definition, saved, origin());
                var npc = level().getEntity(uuid) instanceof AdventureNpc actor ? actor : null;
                var center = npc == null ? location : npc.position();
                boolean nearby = party.stream().anyMatch(player -> player.distanceToSqr(center) <= routine.activation() * routine.activation());
                if (!nearby || !level().hasChunkAt(BlockPos.containing(center))) {
                    if (npc != null && unobserved(npc)) {
                        snapshot(definition.id(), npc, cache.residents.get(definition.id()));
                        npc.discard();
                        cache.entities.remove(key);
                    }
                    continue;
                }
                if (npc == null) {
                    npc = AdventureNpc.TYPE.get().create(level());
                    if (npc == null) continue;
                    npc.setUUID(uuid);
                    npc.addTag(AdventureResidents.VIRTUAL);
                    npc.setInvulnerable(true);
                    npc.look(definition.look());
                    npc.setSilent(true);
                    if (!AdventureResidents.clear(this, npc, location)) {
                        location = Vec3.atBottomCenterOf(definition.at().offset(origin()));
                        if (!AdventureResidents.clear(this, npc, location)) continue;
                    }
                    place(npc, location, definition.name(), key, false);
                    if (!cache.entities.containsKey(key)) continue;
                }
                boolean important = definition.id().equals(goal().actor());
                boolean speaking = now - cache.speaking.getOrDefault(definition.id(), now) < 0;
                if (!speaking && npc.combatPose() == AdventureNpc.TALK) npc.combatPose(AdventureCombat.IDLE);
                npc.interest(AdventureResidents.indicator(definition, important && !speaking,
                    session.residentVisits.contains(definition.id())), routine.indicatorHeight());
                var activity = cache.residents.computeIfAbsent(definition.id(), ignored -> {
                    var initial = new AdventureResidents.Activity();
                    if (saved != null) {
                        initial.next = saved.next();
                        initial.resume = saved.resume();
                    }
                    return initial;
                });
                AdventureResidents.tick(this, definition, npc, activity, important, speaking);
                if (now % 200 == 0 && npc.onGround()) snapshot(definition.id(), npc, activity);
            }
            if (cache.residentDirty && (now % 200 == 0 || party.isEmpty()) && service.commit()) cache.residentDirty = false;
        }

        private void snapshot(String id, AdventureNpc npc, AdventureResidents.Activity activity) {
            if (activity == null || !inside(npc)) return;
            var p = npc.position().subtract(origin().getX(), origin().getY(), origin().getZ());
            var saved = new AdventureResidents.Snapshot(p.x, p.y, p.z, activity.next, activity.resume);
            if (!saved.valid()) return;
            if (!saved.equals(session.residents.put(id, saved))) cache.residentDirty = true;
        }

        void populate(boolean spawn) {
            var habitats = chapter.scenario().habitats();
            if (habitats == null) return;
            for (var habitat : habitats) {
                var key = HABITAT + habitat.id();
                BlockPos home = habitat.at().offset(origin());
                var center = Vec3.atBottomCenterOf(home);
                var existing = cache.entities.get(key);
                boolean nearby = near(habitat.at(), habitat.activation());
                if (!nearby && existing != null) {
                    existing.discard();
                    cache.entities.remove(key);
                    continue;
                }
                if (!nearby) continue;
                existing = find(key);
                if (existing instanceof Mob mob) {
                    if (!mob.isWithinRestriction(home)) mob.restrictTo(home, habitat.radius());
                    if (mob.distanceToSqr(center) > habitat.radius() * habitat.radius() || mob.getY() < home.getY() - 2) {
                        mob.getNavigation().stop();
                        mob.teleportTo(center.x, center.y, center.z);
                        mob.setDeltaMovement(Vec3.ZERO);
                    }
                    continue;
                }
                if (!spawn || !level().hasChunkAt(home)) continue;
                var candidate = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.withDefaultNamespace(habitat.type())).create(level());
                if (!(candidate instanceof Mob animal)) continue;
                animal.setPos(center.x, center.y, center.z);
                if (!level().noCollision(animal, animal.getBoundingBox())) continue;
                animal.setInvulnerable(true);
                animal.restrictTo(home, habitat.radius());
                animal.setPersistenceRequired();
                animal.addTag(OWNED);
                animal.addTag(PREFIX + session.slot);
                animal.addTag(key);
                if (level().addFreshEntity(animal)) cache.entities.put(key, animal);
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
            place(mob, Vec3.atBottomCenterOf(at.offset(origin())), name, key, true);
        }

        private void place(Mob mob, Vec3 position, String name, String key, boolean alwaysName) {
            mob.moveTo(position);
            mob.setCustomName(Component.literal(name));
            mob.setCustomNameVisible(alwaysName);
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
                releaseEncounterChunks(session.slot, cache);
                return;
            }
            if (!prepareCombatChunks(objective.enemies())) return;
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
                    if (enemy.combat() != null) {
                        var actor = AdventureNpc.TYPE.get().create(level());
                        if (actor != null) {
                            bindCombat(actor, enemy, scale, scaling.perExtraPlayer(), true);
                            place(actor, enemy.at(), enemy.name(), key);
                        }
                        continue;
                    } else if ("duelist".equals(enemy.type())) {
                        var duelist = AdventureNpc.TYPE.get().create(level());
                        if (duelist != null) {
                            duelist.look(enemy.look());
                            if (objective.boss() != null && objective.boss().choreographed()) {
                                duelist.armScriptedBoss();
                                duelist.setInvulnerable(true);
                            } else duelist.armAsBoss();
                        }
                        entity = duelist;
                    } else {
                        entity = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.withDefaultNamespace(enemy.type())).create(level());
                    }
                    if (entity instanceof Mob mob) {
                        var health = mob.getAttribute(Attributes.MAX_HEALTH);
                        if (health != null) {
                            double value = AdventureCombat.scaledHealth(enemy, scale, scaling.perExtraPlayer(), party.size());
                            health.setBaseValue(value);
                            mob.setHealth((float) value);
                        }
                        var damage = mob.getAttribute(Attributes.ATTACK_DAMAGE);
                        if (damage != null) damage.setBaseValue(Math.min(7, Math.max(2, damage.getBaseValue() * scale)));
                        if (mob instanceof net.minecraft.world.entity.monster.Zombie zombie) {
                            zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                        }
                        legacyBow(mob);
                        place(mob, enemy.at(), enemy.name(), key);
                    }
                } else if (boss && existing instanceof Mob mob) {
                    tickBoss(mob, enemy);
                } else if (enemy.combat() != null && existing instanceof AdventureNpc actor) {
                    if (actor.combat() == null || !actor.combat().matches(enemy)) {
                        bindCombat(actor, enemy, scale, scaling.perExtraPlayer(), false);
                    }
                } else if (existing instanceof Mob mob) {
                    legacyBow(mob);
                    var at = enemy.at().offset(origin());
                    if (mob.distanceToSqr(Vec3.atBottomCenterOf(at)) > 20 * 20 || mob.getY() < at.getY() - 6) {
                        mob.getNavigation().stop();
                        mob.setTarget(null);
                        mob.teleportTo(at.getX() + .5, at.getY(), at.getZ() + .5);
                        mob.setDeltaMovement(Vec3.ZERO);
                        mob.resetFallDistance();
                    }
                }
            }
            if (dead == objective.enemies().size()) {
                if (boss) cache.boss.close();
                advance();
            }
        }

        private void bossMoment(AdventureBoss.Moment moment, AdventureCatalog.Point focus) {
            cache.bossTransform = moment.transform() == null ? null : new AdventureTransformation(moment.transform(), focus,
                now + moment.ticks() / 3, moment.spread() == null ? 0 : moment.spread());
            for (ServerPlayer player : party) {
                if (moment.camera() != null) service.cinematics.play(player, moment.camera(), origin(), focus);
                service.audio.timed(player, session.chapter, moment.dialogue());
            }
        }

        private void tickBoss(Mob boss, Scenario.Enemy definition) {
            if (cache.bossTransform != null && cache.bossTransform.update(this, now)) cache.bossTransform = null;
            double scale = chapter.manifest().encounterScaling().forDifficulty(session.difficulty);
            cache.boss.tick(boss, party, goal().boss(), scale, now, session.slot,
                Vec3.atBottomCenterOf(definition.at().offset(origin())), moment -> bossMoment(moment, definition.at()));
        }

        private void bindCombat(AdventureNpc actor, Scenario.Enemy enemy, double scale, double partyScale, boolean fresh) {
            var combat = new AdventureCombat(actor, service, enemy, session.slot, session.chapter);
            combat.outfit(scale, partyScale, party.size(), fresh);
            actor.combat(combat);
        }

        private static void legacyBow(Mob mob) {
            if (mob instanceof net.minecraft.world.entity.monster.AbstractSkeleton && mob.getMainHandItem().isEmpty()) {
                mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            }
        }

        private boolean prepareCombatChunks(List<Scenario.Enemy> enemies) {
            if (cache.encounterChunks.isEmpty()) {
                for (var enemy : enemies) {
                    if (enemy.combat() == null) continue;
                    var area = enemy.combat().area();
                    var from = new ChunkPos(area.from().offset(origin()));
                    var to = new ChunkPos(area.to().offset(origin()));
                    for (int x = from.x; x <= to.x; x++) for (int z = from.z; z <= to.z; z++) {
                        cache.encounterChunks.add(new ChunkPos(x, z));
                    }
                }
            }
            boolean loaded = true;
            for (ChunkPos chunk : cache.encounterChunks) {
                level().getChunkSource().addRegionTicket(ENCOUNTER, chunk, 2, session.slot);
                if (!level().areEntitiesLoaded(chunk.toLong())) loaded = false;
            }
            return loaded;
        }
    }
}
