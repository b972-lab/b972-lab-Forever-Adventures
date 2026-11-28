package dev.foreveradventures;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

final class AdventureSessions {
    static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, ForeverAdventures.id("adventures"));
    static final int LAST_SLOT = 65_535;
    private static final int STRIDE = 512;
    private static final TicketType<Integer> LAYOUT_TICKET = TicketType.create("forever_adventures_layout", Integer::compare, 100);
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private final MinecraftServer server;
    private final AdventureJournal journal;
    final AdventurePlay play;
    final AdventureAudio audio;
    final AdventureShop shop;
    final AdventureCinematics cinematics;
    private final Map<Integer, Cursor> cursors = new HashMap<>();
    private final Map<Integer, Integer> reservations = new HashMap<>();
    private final Map<UUID, Invitation> invitations = new HashMap<>();
    private final AdventureSettings settings;
    final AdventureEquipment equipment;
    private final Map<UUID, ResourceKey<Level>> transit = new HashMap<>();
    private AdventureCatalog.Catalog catalog;
    private String failure;
    private int afterSlot;

    private record Invitation(ResourceKey<Level> level, Vec3 position, BlockPos book, int expiry) {}

    private static final class Cursor {
        final Set<ChunkPos> requested = new HashSet<>();
        int pass;
        int chunk;
        int block;
        int skipped;
    }

    AdventureSessions(MinecraftServer server) throws IOException {
        this.server = server;
        var folder = server.getWorldPath(LevelResource.ROOT).resolve(ForeverAdventures.ID);
        catalog = AdventureCatalog.load(server);
        journal = new AdventureJournal(folder);
        play = new AdventurePlay(this);
        audio = new AdventureAudio(server);
        shop = new AdventureShop(this);
        cinematics = new AdventureCinematics(this);
        settings = AdventureSettings.load(folder.resolve("server.properties"));
        equipment = new AdventureEquipment(settings);
        verifyDimension();
        for (var session : journal.state.sessions.values()) {
            if (session.members.isEmpty() && session.stage != AdventureJournal.Stage.CLEANING) {
                reservations.put(session.slot, server.getTickCount() + 3600);
            }
        }
        ForeverAdventures.LOG.info("Forever Adventures loaded {} chapters and {} sessions", chapters().size(), journal.state.sessions.size());
    }

    ServerLevel level() { return server.getLevel(DIMENSION); }
    Map<String, AdventureCatalog.Chapter> chapters() { return catalog.latest(); }
    AdventureJournal.State state() { return journal.state; }
    String failure() { return failure; }
    int limit() { return settings.sessionLimit(); }
    String budgets() {
        return "Generation " + settings.generation().writes() + " writes / " + settings.generation().millis()
            + " ms, cleanup " + settings.cleanup().writes() + " writes / " + settings.cleanup().millis()
            + " ms, prefetch " + settings.prefetch() + " chunks";
    }

    private void verifyDimension() throws IOException {
        var adventure = level();
        var type = ResourceKey.create(Registries.DIMENSION_TYPE, ForeverAdventures.id("adventure_space"));
        if (adventure == null || !adventure.dimensionTypeRegistration().is(type)
            || adventure.getMinBuildHeight() != 0 || adventure.getHeight() != 160
            || !(adventure.getChunkSource().getGenerator() instanceof net.minecraft.world.level.levelgen.FlatLevelSource flat)
            || flat.getClass() != net.minecraft.world.level.levelgen.FlatLevelSource.class) {
            throw new IOException("Missing or overridden Forever Adventures void dimension");
        }
        var layout = flat.settings();
        var encoded = net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings.CODEC
            .encodeStart(server.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), layout).result();
        if (!layout.getLayersInfo().isEmpty() || !layout.getBiome().is(net.minecraft.world.level.biome.Biomes.THE_VOID)
            || !layout.structureOverrides().map(set -> set.size() == 0).orElse(false)
            || !(encoded.orElse(null) instanceof net.minecraft.nbt.CompoundTag data)
            || data.getBoolean("lakes") || data.getBoolean("features")) {
            throw new IOException("Forever Adventures dimension must use undecorated, empty void generation");
        }
    }

    boolean transitAllowed(ServerPlayer player, ResourceKey<Level> destination) {
        return destination.equals(transit.get(player.getUUID()));
    }

    private boolean transfer(ServerPlayer player, ServerLevel destination, Vec3 position, float yaw, float pitch) {
        transit.put(player.getUUID(), destination.dimension());
        try {
            player.teleportTo(destination, position.x, position.y, position.z, yaw, pitch);
            return player.level() == destination;
        } finally {
            transit.remove(player.getUUID());
        }
    }

    private boolean equipmentAllowed(ServerPlayer player, AdventureCatalog.Manifest manifest) {
        if (AdventureInventory.pending(player)) {
            say(player, "Resolve your pending adventure equipment recovery before entering.");
            return false;
        }
        if (!AdventureInventory.restricted(manifest)) return true;
        String reason = equipment.blocked();
        if (reason == null) return true;
        say(player, reason);
        return false;
    }

    boolean markers(UUID id) {
        var profile = state().profiles.get(id);
        return profile == null || profile.markers;
    }

    static BlockPos origin(int slot) {
        return new BlockPos((slot & 255) * STRIDE, 48, (slot >>> 8) * STRIDE);
    }

    static int slotAt(BlockPos position) {
        int x = Math.floorDiv(position.getX(), STRIDE);
        int z = Math.floorDiv(position.getZ(), STRIDE);
        return x < 0 || x > 255 || z < 0 || z > 255 ? -1 : (z << 8) + x;
    }

    boolean commit() {
        if (failure != null) return false;
        try {
            journal.save();
            return true;
        } catch (IOException exception) {
            pause(exception);
            return false;
        }
    }

    void pause(Exception exception) {
        if (failure == null) {
            failure = exception.toString();
            ForeverAdventures.LOG.error("Adventure engine stopped accepting changes", exception);
            for (int slot : List.copyOf(cursors.keySet())) releaseCursor(slot);
        }
    }

    AdventureCatalog.Chapter compatible(AdventureJournal.Session session) {
        return catalog.resolve(session.chapter, session.revision);
    }

    int reload() throws IOException {
        var replacement = AdventureCatalog.load(server);
        for (var session : state().sessions.values()) {
            if (replacement.resolve(session.chapter, session.revision) == null) {
                throw new IOException("Revision conflict for session " + session.slot + " (" + session.chapter + ")");
            }
        }
        catalog = replacement;
        return chapters().size();
    }

    List<BookNetwork.Entry> open(ServerPlayer player, BlockPos book) {
        invitations.put(player.getUUID(), new Invitation(player.level().dimension(), player.position(), book, server.getTickCount() + 1200));
        List<BookNetwork.Entry> entries = new ArrayList<>();
        UUID id = player.getUUID();
        for (var chapter : chapters().values()) {
            var m = chapter.manifest();
            var resumable = resumable(id, m.id());
            if (catalog.hidden().contains(m.id()) && resumable == null) continue;
            var profile = state().profiles.get(id);
            BookNetwork.Status status = !unlocked(id, chapter) ? BookNetwork.Status.LOCKED :
                resumable != null ? BookNetwork.Status.ACTIVE :
                profile != null && profile.completed.contains(m.id()) ? BookNetwork.Status.COMPLETED : BookNetwork.Status.AVAILABLE;
            entries.add(new BookNetwork.Entry(m.id(), m.title(), m.summary(), chapter.artwork(), status));
        }
        return entries;
    }

    private boolean unlocked(UUID player, AdventureCatalog.Chapter chapter) {
        var profile = state().profiles.get(player);
        var manifest = chapter.manifest();
        Boolean override = profile == null ? null : profile.access.get(manifest.id());
        if (override != null) return override;
        return manifest.requires() == null || profile != null && profile.completed.contains(manifest.requires());
    }

    private AdventureJournal.Session resumable(UUID player, String chapter) {
        for (var session : state().sessions.values()) {
            if (session.chapter.equals(chapter) && session.stage != AdventureJournal.Stage.CLEANING
                && (session.owner.equals(player) || session.members.contains(player))) return session;
        }
        return null;
    }

    void select(ServerPlayer player, BookNetwork.Select request) {
        var invite = invitations.remove(player.getUUID());
        if (failure != null || player.level().dimension().equals(DIMENSION) || invite == null || !player.isAlive()
            || player.isSpectator() || server.getTickCount() - invite.expiry > 0
            || !player.level().dimension().equals(invite.level) || invite.position.distanceToSqr(player.position()) > 36) return;
        if (invite.book == null) {
            if (!player.getMainHandItem().is(LivingBook.ITEM.get()) && !player.getOffhandItem().is(LivingBook.ITEM.get())) return;
        } else if (!player.serverLevel().getBlockState(invite.book).is(LivingBook.BLOCK.get())
            || player.distanceToSqr(Vec3.atCenterOf(invite.book)) > 49) return;
        var chapter = chapters().get(request.chapter());
        if (chapter == null || !unlocked(player.getUUID(), chapter)) return;
        var existing = resumable(player.getUUID(), request.chapter());
        if (existing == null && catalog.hidden().contains(request.chapter())) return;
        if (existing != null) chapter = compatible(existing);
        if (chapter == null) {
            say(player, "This session needs its original chapter revision. Contact a server administrator.");
            return;
        }
        if (!equipmentAllowed(player, chapter.manifest())) return;
        if (existing != null && existing.stage == AdventureJournal.Stage.READY
            && existing.objective >= chapter.scenario().goals().size()) {
            say(player, "This party is finishing its adventure.");
            return;
        }
        var session = existing == null ? reserve(player, chapter, request.difficulty()) : existing;
        if (session == null) return;
        boolean summoned = AdventureEvents.portals(server).summon(player, chapter.portal(),
            () -> failure == null && state().sessions.get(session.slot) == session && session.stage != AdventureJournal.Stage.CLEANING,
            entrant -> join(entrant, session));
        if (summoned) {
            if (session.members.isEmpty()) reservations.put(session.slot, server.getTickCount() + 3600);
            audio.line(player, session.chapter, chapter.manifest().portal().voice());
        } else if (existing == null) {
            reset(session);
        }
    }

    private AdventureJournal.Session reserve(ServerPlayer owner, AdventureCatalog.Chapter chapter, BookNetwork.Difficulty difficulty) {
        if (state().sessions.size() >= limit() || state().nextSlot > LAST_SLOT) {
            say(owner, "No adventure spaces are available.");
            return null;
        }
        var session = new AdventureJournal.Session();
        session.slot = state().nextSlot++;
        session.owner = owner.getUUID();
        session.chapter = chapter.manifest().id();
        session.revision = chapter.revision();
        session.difficulty = difficulty;
        state().sessions.put(session.slot, session);
        reservations.put(session.slot, server.getTickCount() + 3600);
        return commit() ? session : null;
    }

    private boolean join(ServerPlayer player, AdventureJournal.Session session) {
        if (failure != null || !player.isAlive() || player.isSpectator() || player.level().dimension().equals(DIMENSION)
            || state().sessions.get(session.slot) != session || session.stage == AdventureJournal.Stage.CLEANING) return false;
        var chapter = compatible(session);
        if (chapter == null || !unlocked(player.getUUID(), chapter)) {
            say(player, "This chapter is locked for you.");
            return false;
        }
        if (session.stage != AdventureJournal.Stage.READY) {
            say(player, "The realm is forming. Step out and try again in a moment.");
            return false;
        }
        if (session.objective >= chapter.scenario().goals().size()) return false;
        if (!equipmentAllowed(player, chapter.manifest())) return false;
        UUID id = player.getUUID();
        var earlier = state().visits.get(id);
        if (earlier != null && !earlier.returning() && state().sessions.containsKey(earlier.slot()) && earlier.slot() != session.slot) {
            say(player, "Use /fa leave to detach from your previous entry before joining this gate.");
            return false;
        }
        if (!session.members.contains(id) && session.members.size() >= chapter.manifest().maxPlayers()) {
            say(player, "This party is full.");
            return false;
        }
        var anchor = new AdventureJournal.Anchor(player.level().dimension().location().toString(), player.getX(), player.getY(),
            player.getZ(), player.getYRot(), player.getXRot());
        Vec3 target = AdventurePlay.entry(session, chapter);
        if (!safe(level(), player, target)) {
            say(player, "The realm entrance is obstructed. Contact a server administrator.");
            return false;
        }
        boolean newMember = session.members.add(id);
        state().visits.put(id, new AdventureJournal.Visit(session.slot, anchor, false));
        if (!commit()) return false;
        float yaw = session.objective == 0 && chapter.manifest().startYaw() != null ? chapter.manifest().startYaw() : 0;
        if (!AdventureInventory.enter(player, chapter.manifest(), equipment)
            || !transfer(player, level(), target, yaw, 0)) {
            if (newMember) session.members.remove(id);
            if (earlier == null) state().visits.remove(id);
            else state().visits.put(id, earlier);
            commit();
            if (player.connection.isAcceptingMessages()) AdventureInventory.restore(player, equipment);
            return false;
        }
        reservations.remove(session.slot);
        sendAtmosphere(player, chapter);
        player.displayClientMessage(Component.literal(chapter.manifest().title() + " · " + session.difficulty.label), true);
        return player.level().dimension().equals(DIMENSION);
    }

    AdventureJournal.Session current(ServerPlayer player) {
        if (!player.level().dimension().equals(DIMENSION)) return null;
        var visit = state().visits.get(player.getUUID());
        if (visit == null || visit.returning()) return null;
        return state().sessions.get(visit.slot());
    }

    boolean leave(ServerPlayer player) {
        if (!player.level().dimension().equals(DIMENSION)) {
            return AdventureInventory.pending(player) && AdventureInventory.restore(player, equipment);
        }
        var visit = state().visits.get(player.getUUID());
        if (visit == null) return false;
        if (!visit.returning()) {
            state().visits.put(player.getUUID(), new AdventureJournal.Visit(visit.slot(), visit.anchor(), true));
            if (failure == null && !commit()) return false;
        }
        var anchor = visit.anchor();
        var destination = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(anchor.dimension())));
        Vec3 point = new Vec3(anchor.x(), anchor.y(), anchor.z());
        if (destination == null || destination == level() || !safe(destination, player, point)) {
            destination = server.overworld();
            point = Vec3.atBottomCenterOf(destination.getSharedSpawnPos());
            if (!safe(destination, player, point)) {
                var surface = destination.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                    destination.getSharedSpawnPos());
                point = Vec3.atBottomCenterOf(surface);
            }
            if (!safe(destination, player, point)) {
                say(player, "No safe return was found. Contact a server administrator.");
                return false;
            }
            say(player, "Your original position is obstructed. Returning you to world spawn.");
        }
        AdventureInventory.clearTransient(player);
        if (!transfer(player, destination, point, anchor.yaw(), anchor.pitch())) {
            say(player, "Another mod prevented the return. Your original equipment is still stored.");
            return false;
        }
        return !AdventureInventory.pending(player);
    }

    private static boolean safe(ServerLevel destination, ServerPlayer player, Vec3 point) {
        var feet = BlockPos.containing(point);
        destination.getChunkAt(feet);
        return destination.isInWorldBounds(feet.above()) && destination.getWorldBorder().isWithinBounds(feet)
            && destination.getBlockState(feet.below()).isFaceSturdy(destination, feet.below(), net.minecraft.core.Direction.UP)
            && destination.getFluidState(feet).isEmpty() && destination.getFluidState(feet.above()).isEmpty()
            && !destination.getBlockCollisions(player, player.getBoundingBox().move(point.subtract(player.position()))).iterator().hasNext();
    }

    void reset(AdventureJournal.Session session) {
        if (failure != null || session.stage == AdventureJournal.Stage.CLEANING) return;
        session.stage = AdventureJournal.Stage.CLEANING;
        releaseCursor(session.slot);
        reservations.remove(session.slot);
        commit();
    }

    private void sendAtmosphere(ServerPlayer player, AdventureCatalog.Chapter chapter) {
        if (!player.connection.hasChannel(BookNetwork.Atmosphere.TYPE)) return;
        var atmosphere = chapter.manifest().atmosphere();
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, atmosphere == null
            ? new BookNetwork.Atmosphere(0, 0, 0)
            : new BookNetwork.Atmosphere(atmosphere.color(), atmosphere.near(), atmosphere.far()));
    }

    void login(ServerPlayer player) {
        var visit = current(player);
        var active = visit == null ? null : compatible(visit);
        if (active != null) sendAtmosphere(player, active);
        if (!player.level().dimension().equals(DIMENSION)) {
            AdventureInventory.restore(player, equipment);
            return;
        }
        var session = current(player);
        var chapter = session == null ? null : compatible(session);
        if (session == null || session.stage != AdventureJournal.Stage.READY || chapter == null || failure != null
            || AdventureInventory.restricted(chapter.manifest()) && !AdventureInventory.active(player, equipment)) {
            if (player.connection.isAcceptingMessages() && !leave(player)) {
                say(player, "No active visit could be recovered. Contact a server administrator.");
            }
        }
    }

    void tick() {
        if (failure != null || level() == null) return;
        int now = server.getTickCount();
        if (now % 200 == 0) invitations.values().removeIf(invitation -> now - invitation.expiry > 0);
        var pending = new ArrayList<AdventureJournal.Session>();
        for (var session : List.copyOf(state().sessions.values())) {
            Integer expiration = reservations.get(session.slot);
            if (expiration != null && now - expiration >= 0 && session.members.isEmpty()) reset(session);
            if (session.stage != AdventureJournal.Stage.READY && compatible(session) != null) pending.add(session);
        }
        pending.sort(java.util.Comparator.<AdventureJournal.Session, Boolean>comparing(session -> session.slot <= afterSlot)
            .thenComparingInt(session -> session.slot));
        for (var session : pending) {
            afterSlot = session.slot;
            if (session.stage == AdventureJournal.Stage.CLEANING && !extract(session)) continue;
            processLayout(session, compatible(session));
            break;
        }
        if (failure == null) {
            play.tick(now);
            audio.tick(now);
            shop.tick(now);
            cinematics.tick(now);
        }
    }

    private boolean extract(AdventureJournal.Session session) {
        boolean clear = true;
        for (ServerPlayer player : List.copyOf(level().players())) {
            var visit = state().visits.get(player.getUUID());
            if (visit != null && visit.slot() == session.slot && !leave(player)) clear = false;
        }
        return clear;
    }

    private void processLayout(AdventureJournal.Session session, AdventureCatalog.Chapter chapter) {
        boolean building = session.stage == AdventureJournal.Stage.BUILDING;
        var budget = building ? settings.generation() : settings.cleanup();
        long start = System.nanoTime();
        Cursor cursor = cursors.get(session.slot);
        if (cursor == null) {
            if (!building) play.clean(session);
            cursor = new Cursor();
            cursors.put(session.slot, cursor);
        }
        BlockPos origin = origin(session.slot);
        var source = level().getChunkSource();
        boolean phased = !chapter.wetChunks().isEmpty();
        boolean sealing = phased && !building && cursor.pass == 0;
        boolean wet = phased && (building ? cursor.pass == 1 : cursor.pass != 1);
        var chunks = wet ? chapter.wetChunks() : chapter.chunks();
        for (int i = cursor.chunk; i < Math.min(cursor.chunk + settings.prefetch(), chunks.size()); i++) {
            ChunkPos pos = chunkAt(origin, chunks.get(i));
            source.addRegionTicket(LAYOUT_TICKET, pos, 0, session.slot);
            cursor.requested.add(pos);
        }
        for (int writes = 0; writes < budget.writes() && cursor.chunk < chunks.size(); writes++) {
            if (writes > 0 && System.nanoTime() - start >= budget.nanos()) break;
            var group = chunks.get(cursor.chunk);
            ChunkPos chunk = chunkAt(origin, group);
            if (source.getChunkNow(chunk.x, chunk.z) == null) break;
            var cell = group.cells().get(cursor.block++);
            BlockPos pos = origin.offset(cell.local());
            var existing = level().getBlockState(pos);
            if (sealing) {
                if (!AdventureWater.compatible(existing)) {
                    throw new IllegalStateException("Foreign block in a basin at " + pos.toShortString());
                }
                if (!existing.is(Blocks.BARRIER)) level().setBlock(pos, Blocks.BARRIER.defaultBlockState(), FLAGS);
            } else if (building && wet) {
                if (!existing.isAir() && !existing.is(Blocks.WATER)) {
                    throw new IllegalStateException("Foreign block in a basin at " + pos.toShortString());
                }
                if (cell.state().is(Blocks.WATER)) {
                    if (existing != cell.state()) level().setBlock(pos, cell.state(), FLAGS);
                    level().scheduleTick(pos, net.minecraft.world.level.material.Fluids.WATER, 5);
                }
            } else if (building) {
                if (existing.hasBlockEntity() || !existing.isAir() && existing != cell.state()) {
                    throw new IllegalStateException("Foreign block in adventure slot " + session.slot + " at " + pos.toShortString());
                }
                if (existing != cell.state()) level().setBlock(pos, cell.state(), FLAGS);
            } else if (!existing.isAir()) {
                if (!existing.hasBlockEntity() && (wet ? existing.is(Blocks.BARRIER) : chapter.owns(cell, existing))) {
                    level().setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
                } else {
                    cursor.skipped++;
                }
            }
            if (cursor.block == group.cells().size()) {
                cursor.block = 0;
                cursor.chunk++;
                cursor.requested.remove(chunk);
                source.removeRegionTicket(LAYOUT_TICKET, chunk, 0, session.slot);
            }
        }
        if (cursor.chunk == chunks.size()) {
            if (phased && cursor.pass < (building ? 1 : 2)) {
                cursor.pass++;
                cursor.chunk = 0;
                return;
            }
            level().save(null, true, false);
            releaseCursor(session.slot);
            if (building) session.stage = AdventureJournal.Stage.READY;
            else {
                if (cursor.skipped > 0) ForeverAdventures.LOG.warn("Cleanup left {} foreign blocks untouched in retired slot {}",
                    cursor.skipped, session.slot);
                state().sessions.remove(session.slot);
            }
            commit();
        }
    }

    private static ChunkPos chunkAt(BlockPos origin, AdventureCatalog.ChunkLayout layout) {
        return new ChunkPos((origin.getX() >> 4) + layout.x(), (origin.getZ() >> 4) + layout.z());
    }

    private void releaseCursor(int slot) {
        Cursor cursor = cursors.remove(slot);
        if (cursor != null) {
            for (ChunkPos chunk : cursor.requested) level().getChunkSource().removeRegionTicket(LAYOUT_TICKET, chunk, 0, slot);
        }
    }

    static void say(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal(message));
    }
}
