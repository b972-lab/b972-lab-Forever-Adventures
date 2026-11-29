package dev.foreveradventures;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

final class AdventureCatalog {
    private static final Gson JSON = new Gson();

    record Point(int x, int y, int z) {
        BlockPos offset(BlockPos origin) { return origin.offset(x, y, z); }
    }

    record Box(Point from, Point to, String block) {}

    record Placement(Point from, Point to, BlockState state) {
        int lengthX() { return to.x - from.x + 1; }
        int lengthZ() { return to.z - from.z + 1; }
        int size() { return lengthX() * lengthZ() * (to.y - from.y + 1); }

        BlockPos pos(BlockPos origin, int index) {
            return origin.offset(from.x + index % lengthX(), from.y + index / (lengthX() * lengthZ()),
                from.z + index / lengthX() % lengthZ());
        }
    }

    record Portal(String npc, String look, String invitation, String particle, String sound, int seconds, Scenario.Line voice, Portals.Style style) {}

    record Manifest(int schema, String id, String title, String summary, String requires, int maxPlayers,
                    Point size, Point start, Portal portal, String inventory, List<AdventureInventory.Equipment> equipment,
                    Scaling scaling, Atmosphere atmosphere, Float startYaw, Boolean connectBlocks, List<AdventureWater.Basin> basins) {
        Scaling encounterScaling() { return scaling == null ? Scaling.DEFAULT : scaling; }
    }

    record Atmosphere(String fog, float near, float far) {
        int color() { return Integer.parseInt(fog.substring(1), 16); }
    }

    record Scaling(double easy, double normal, double hard, double perExtraPlayer) {
        static final Scaling DEFAULT = new Scaling(.7, 1, 1.35, .27);

        double forDifficulty(BookNetwork.Difficulty difficulty) {
            return switch (difficulty) {
                case EASY -> easy;
                case NORMAL -> normal;
                case HARD -> hard;
            };
        }

        boolean valid() {
            return easy >= .2 && easy <= normal && normal <= hard && hard <= 2.5
                && perExtraPlayer >= 0 && perExtraPlayer <= 1;
        }
    }

    record Cell(BlockPos local, BlockState state) {}
    record ChunkLayout(int x, int z, List<Cell> cells) {}

    record Chapter(Manifest manifest, String revision, List<ChunkLayout> chunks, Portals.Presentation portal, Scenario scenario,
                   Map<BlockPos, java.util.Set<BlockState>> alterations, List<ChunkLayout> wetChunks, Map<String, AdventureGate.Plan> gates, java.util.Set<BlockPos> water) {
        boolean owns(Cell cell, BlockState state) {
            var alternate = alterations.get(cell.local());
            return cell.state() == state || alternate != null && alternate.contains(state);
        }

        boolean allowsScriptEdit(BlockPos local, BlockState state) {
            var allowed = alterations.get(local);
            return allowed != null && (state.isAir() || allowed.contains(state));
        }

        ResourceLocation artwork() { return ForeverAdventures.id("textures/chapter/" + manifest.id + ".png"); }
    }

    record Revision(String chapter, String digest) {}

    record Catalog(Map<String, Chapter> latest, Map<Revision, Chapter> archived, java.util.Set<String> hidden) {
        Chapter resolve(String id, String digest) {
            var current = latest.get(id);
            if (current != null && current.revision().equals(digest)) return current;
            return archived.get(new Revision(id, digest));
        }
    }

    static Catalog load(MinecraftServer server) throws IOException {
        Map<String, Chapter> chapters = new LinkedHashMap<>();
        Map<Revision, Chapter> archived = new LinkedHashMap<>();
        var resources = server.getResourceManager().listResources("adventures", key ->
            key.getNamespace().equals(ForeverAdventures.ID) && key.getPath().endsWith("/manifest.json"));
        require(resources.size() <= BookNetwork.CHAPTER_LIMIT * 4, "Too many chapter resources");
        for (ResourceLocation key : resources.keySet().stream().sorted().toList()) {
            String[] parts = key.getPath().split("/");
            require(parts.length == 3 || parts.length == 5 && parts[2].equals("revisions")
                && parts[3].matches("[0-9a-f]{64}"), "Invalid chapter manifest path " + key);
            String id = parts[1];
            try {
                Chapter chapter = readChapter(server, key, id);
                if (parts.length == 3) chapters.put(id, chapter);
                else {
                    require(parts[3].equals(chapter.revision()), "Archived chapter digest mismatch");
                    archived.put(new Revision(id, parts[3]), chapter);
                }
            } catch (RuntimeException | IOException exception) {
                throw new IOException(key + ": " + exception.getMessage(), exception);
            }
        }
        require(chapters.size() <= BookNetwork.CHAPTER_LIMIT, "Too many chapters");
        for (Chapter chapter : chapters.values()) {
            var seen = new java.util.HashSet<String>();
            for (String next = chapter.manifest.requires; next != null; next = chapters.get(next).manifest.requires) {
                require(chapters.containsKey(next), chapter.manifest.id + " requires an unknown chapter " + next);
                require(seen.add(next), "Cyclic chapter prerequisite for " + chapter.manifest.id);
            }
        }
        var visibility = ForeverAdventures.id("adventures/visibility.json");
        var hidden = server.getResourceManager().getResource(visibility).isEmpty() ? new String[0]
            : decode(read(server, visibility, 8192), String[].class);
        require(hidden != null && java.util.Arrays.stream(hidden).allMatch(chapters::containsKey), "Unknown hidden chapter");
        return new Catalog(Collections.unmodifiableMap(chapters), Collections.unmodifiableMap(archived),
            java.util.Set.copyOf(java.util.Arrays.asList(hidden)));
    }

    private static Chapter readChapter(MinecraftServer server, ResourceLocation key, String id) throws IOException {
        String path = key.getPath().substring(0, key.getPath().length() - "manifest.json".length());
        byte[] manifestBytes = read(server, key, 32_768);
        byte[] layoutBytes = read(server, ForeverAdventures.id(path + "layout.json"), 12_000_000);
        byte[] storyBytes = read(server, ForeverAdventures.id(path + "scenario.json"), 524_288);
        Manifest manifest = decode(manifestBytes, Manifest.class);
        validate(manifest, id);
        var layout = parseLayout(server, decode(layoutBytes, Box[].class), manifest.size);
        Scenario scenario = decode(storyBytes, Scenario.class);
        Scenario.validate(scenario, manifest.size);
        Map<BlockPos, java.util.Set<BlockState>> alterations = new LinkedHashMap<>();
        for (var goal : scenario.goals()) {
            if (goal.open() != null) for (var box : goal.open()) {
                for (BlockPos pos : BlockPos.betweenClosed(box.from().offset(BlockPos.ZERO), box.to().offset(BlockPos.ZERO))) {
                    alterations.computeIfAbsent(pos.immutable(), ignored -> new java.util.HashSet<>());
                }
            }
            if (goal.decorate() != null) for (var edit : goal.decorate()) {
                decoration(layout, alterations, edit);
            }
            cinematicEdits(goal.cutscene(), layout, alterations);
            if (goal.boss() != null) {
                var intro = goal.boss().intro();
                if (intro != null) {
                    cinematicEdits(intro.camera(), layout, alterations);
                    if (intro.transform() != null) for (var edit : intro.transform()) decoration(layout, alterations, edit);
                }
                for (var phase : goal.boss().phases()) {
                    var moment = phase.entrance();
                    if (moment != null) {
                        cinematicEdits(moment.camera(), layout, alterations);
                        if (moment.transform() != null) for (var edit : moment.transform()) decoration(layout, alterations, edit);
                    }
                }
            }
            if (goal.circuit() != null) for (var indicator : goal.circuit().indicators()) {
                require(authored(layout, indicator.at()), "Circuit indicator outside authored footprint");
                alterations.computeIfAbsent(indicator.at().offset(BlockPos.ZERO), ignored -> new java.util.HashSet<>()).addAll(java.util.Set.of(
                    net.minecraft.world.level.block.Blocks.SEA_LANTERN.defaultBlockState(),
                    net.minecraft.world.level.block.Blocks.DARK_PRISMARINE.defaultBlockState()));
            }
        }
        Portal p = manifest.portal;
        var particle = BuiltInRegistries.PARTICLE_TYPE.getOptional(ResourceLocation.parse(p.particle)).orElseThrow();
        require(particle instanceof SimpleParticleType, "Portal particle requires parameters");
        var sound = BuiltInRegistries.SOUND_EVENT.getOptional(ResourceLocation.parse(p.sound)).orElseThrow();
        var presentation = new Portals.Presentation(p.npc, p.look, p.invitation, (SimpleParticleType) particle, sound, p.seconds * 20, p.style == null ? Portals.Style.DEFAULT : p.style);
        MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException exception) { throw new IllegalStateException(exception); }
        digest.update(manifestBytes);
        digest.update((byte) 0);
        digest.update(layoutBytes);
        digest.update((byte) 0);
        digest.update(storyBytes);
        var blocks = compile(layout);
        if (Boolean.TRUE.equals(manifest.connectBlocks)) {
            // Vec3i hashes cluster on wide, shallow maps. A chained map avoids
            // low-entropy linear probing during dedicated-server startup.
            var snapshot = new java.util.HashMap<>(blocks);
            blocks.replaceAll((position, state) -> AdventureConstruction.connected(position, state, snapshot));
        }
        Map<String, AdventureGate.Plan> gates = new LinkedHashMap<>();
        for (var goal : scenario.goals()) if (goal.motion() != null) {
            gates.put(goal.id(), AdventureGate.compile(goal, manifest.size, blocks, alterations));
        }
        var water = AdventureWater.validate(manifest.basins, manifest.size, blocks, alterations.keySet());
        var declared = new java.util.HashSet<BlockPos>();
        for (var goal : scenario.goals()) if (goal.labels() != null) {
            for (var point : goal.switches()) require(declared.add(point.offset(BlockPos.ZERO)), "Control declared twice");
        }
        var controls = new java.util.HashSet<BlockPos>();
        for (var entry : blocks.entrySet()) {
            Cell cell = new Cell(entry.getKey(), entry.getValue());
            if (cell.state().getBlock() instanceof AdventureControl
                || declared.contains(cell.local()) && AdventureControl.supports(cell.state())) {
                require(!AdventureControl.active(cell.state()), "Labeled controls must start inactive");
                controls.add(cell.local());
                alterations.computeIfAbsent(cell.local(), ignored -> new java.util.HashSet<>())
                    .add(AdventureControl.activate(cell.state(), true));
            }
            var allowed = alterations.get(cell.local());
            if (allowed != null) allowed.add(cell.state());
        }
        require(controls.equals(declared), "Every custom control must be assigned to one labeled objective");
        return new Chapter(manifest, HexFormat.of().formatHex(digest.digest()), chunks(blocks, water, false),
            presentation, scenario, Map.copyOf(alterations), chunks(blocks, water, true), Map.copyOf(gates), water);
    }

    private static void validate(Manifest m, String id) throws IOException {
        require(m != null && m.schema == 1, "Unsupported chapter schema");
        require(m.id != null && m.id.matches("[a-z0-9_]{1,64}") && id.equals(m.id), "Chapter ID differs from folder");
        require(text(m.title, 49) && text(m.summary, 230), "Title or chapter summary has an invalid length");
        require(m.maxPlayers >= 1 && m.maxPlayers <= 8, "Unsupported party size");
        require(m.size != null && m.size.x >= 8 && m.size.x <= 448 && m.size.y >= 4 && m.size.y <= 80
            && m.size.z >= 8 && m.size.z <= 448, "Unsupported world bounds");
        require(inside(m.start, m.size) && m.start.y > 0 && m.start.y + 2 < m.size.y, "Start outside the environment");
        require(m.startYaw == null || Float.isFinite(m.startYaw) && Math.abs(m.startYaw) <= 180, "Invalid arrival direction");
        AdventureInventory.validate(m.inventory, m.equipment);
        require(m.scaling == null || m.scaling.valid(), "Invalid encounter scaling");
        var atmosphere = m.atmosphere;
        require(atmosphere == null || atmosphere.fog != null && atmosphere.fog.matches("#[0-9a-fA-F]{6}")
            && atmosphere.near >= 4 && atmosphere.near < atmosphere.far && atmosphere.far <= 160, "Invalid authored fog");
        require(m.portal != null && text(m.portal.npc, 64) && text(m.portal.invitation, 250) && m.portal.seconds >= 45
            && m.portal.seconds <= 180 && AdventureNpc.validLook(m.portal.look), "Invalid portal presentation");
        Scenario.validate(m.portal.voice);
        Portals.Style.validate(m.portal.style);
    }

    private static List<Placement> parseLayout(MinecraftServer server, Box[] boxes, Point size) throws IOException {
        require(boxes != null && boxes.length > 0 && boxes.length <= 65_000, "Invalid layout length");
        List<Placement> layout = new ArrayList<>(boxes.length);
        int operations = 0;
        var lookup = server.registryAccess().lookupOrThrow(Registries.BLOCK);
        for (Box box : boxes) {
            Point a = box.from;
            Point b = box.to;
            require(inside(a, size) && inside(b, size) && a.x <= b.x && a.y <= b.y && a.z <= b.z, "Invalid layout coordinates");
            try {
                var state = BlockStateParser.parseForBlock(lookup, box.block, false).blockState();
                require(ResourceLocation.parse(box.block.split("\\[", 2)[0]).getNamespace().equals("minecraft")
                    || state.getBlock() instanceof AdventureControl && !AdventureControl.active(state),
                    "Only vanilla layout blocks and inactive adventure controls are supported");
                require(!state.hasBlockEntity() && (state.getFluidState().isEmpty() || state.is(net.minecraft.world.level.block.Blocks.WATER))
                    && !(state.getBlock() instanceof FallingBlock),
                    "Unsafe layout block " + box.block);
                Placement placement = new Placement(a, b, state);
                operations += placement.size();
                require(operations <= 720_000, "Layout exceeds block write budget");
                layout.add(placement);
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException exception) {
                throw new IOException("Unrecognized block state " + box.block, exception);
            }
        }
        return List.copyOf(layout);
    }

    private static Map<BlockPos, BlockState> compile(List<Placement> layout) {
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        for (Placement placement : layout) {
            for (int i = 0; i < placement.size(); i++) {
                blocks.put(placement.pos(BlockPos.ZERO, i), placement.state);
            }
        }
        return blocks;
    }

    private static List<ChunkLayout> chunks(Map<BlockPos, BlockState> blocks, java.util.Set<BlockPos> water, boolean wet) {
        Map<ChunkPos, List<Cell>> chunks = new LinkedHashMap<>();
        for (var entry : blocks.entrySet()) {
            if (wet != water.contains(entry.getKey())) continue;
            var pos = entry.getKey();
            chunks.computeIfAbsent(new ChunkPos(pos), ignored -> new ArrayList<>()).add(new Cell(pos, entry.getValue()));
        }
        return chunks.entrySet().stream()
            .map(entry -> new ChunkLayout(entry.getKey().x, entry.getKey().z, List.copyOf(entry.getValue())))
            .toList();
    }

    private static boolean authored(List<Placement> layout, Point p) {
        return layout.stream().anyMatch(box ->
            box.from.x <= p.x && box.to.x >= p.x && box.from.y <= p.y && box.to.y >= p.y && box.from.z <= p.z && box.to.z >= p.z);
    }

    private static void cinematicEdits(AdventureCinematics.Cut cut, List<Placement> layout,
                                       Map<BlockPos, java.util.Set<BlockState>> alterations) throws IOException {
        if (cut == null || cut.cues() == null) return;
        for (var cue : cut.cues()) if ("transform".equals(cue.kind())) {
            for (var edit : cue.changes()) decoration(layout, alterations, edit);
        }
    }

    private static void decoration(List<Placement> layout, Map<BlockPos, java.util.Set<BlockState>> alterations,
                                   Scenario.Decoration edit) throws IOException {
        require(authored(layout, edit.at()), "Decoration outside authored footprint");
        var state = BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(edit.block())).defaultBlockState();
        alterations.computeIfAbsent(edit.at().offset(BlockPos.ZERO), ignored -> new java.util.HashSet<>()).add(state);
    }

    static boolean inside(Point p, Point size) {
        return p != null && p.x >= 0 && p.y >= 0 && p.z >= 0 && p.x < size.x && p.y < size.y && p.z < size.z;
    }

    static boolean text(String value, int maximum) {
        return value != null && !value.isBlank() && value.length() <= maximum;
    }

    static void require(boolean valid, String message) throws IOException {
        if (!valid) throw new IOException(message);
    }

    static byte[] read(MinecraftServer server, ResourceLocation path, int maximum) throws IOException {
        try (InputStream input = server.getResourceManager().open(path)) {
            byte[] value = input.readNBytes(maximum + 1);
            require(value.length <= maximum, path + " exceeds resource size limit");
            return value;
        }
    }

    static <T> T decode(byte[] bytes, Class<T> type) {
        return JSON.fromJson(new String(bytes, StandardCharsets.UTF_8), type);
    }

    private AdventureCatalog() {}
}
