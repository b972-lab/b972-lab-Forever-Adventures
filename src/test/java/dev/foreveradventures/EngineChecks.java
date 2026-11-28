package dev.foreveradventures;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;

public final class EngineChecks {
    private static int passed;

    public static void main(String[] args) throws Exception {
        check("directional boss shapes", EngineChecks::shapes);
        check("invalid boss schema", EngineChecks::bossSchema);
        check("managed boss attack and phase schema", EngineChecks::managedBoss);
        check("combat roles, arena edges and scaling", EngineChecks::combatSchema);
        check("cinematic easing and angle wrap", EngineChecks::cinematic);
        check("cinematic cuts preserve lens and actor target", EngineChecks::timeline);
        check("portal themes keep independent shapes and bounds", EngineChecks::portalStyle);
        check("overlapping circuit reachability", EngineChecks::circuit);
        check("trade preserves cost on insufficient funds and full inventory", EngineChecks::tradeFailure);
        check("trade merges reward and never consumes a customized stack", EngineChecks::trade);
        check("original journal schema and stable trophies", EngineChecks::journal);
        check("deployment budgets, session cap and exact passive classification", EngineChecks::settings);
        check("resident identity, overnight schedule and saved bounds", EngineChecks::residents);
        check("scene wave orders the floor and pillar base before its roof", EngineChecks::transformOrder);
        System.out.println("Passed " + passed + " engine checks.");
    }

    private static void residents() {
        var night = new AdventureResidents.Stop(new AdventureCatalog.Point(8, 5, 8), 40, null,
            null, null, null, 2, 5, 22000, 2000);
        require(night.available(2, 23200) && night.available(4, 1000), "Night availability wraps midnight");
        require(!night.available(5, 1000) && !night.available(3, 5000), "Story and clock both gate the stop");
        require(AdventureResidents.identity(1, "tessa").equals(AdventureResidents.identity(1, "tessa"))
            && !AdventureResidents.identity(1, "tessa").equals(AdventureResidents.identity(2, "tessa")), "Stable slot-local identity");
        require(new AdventureResidents.Snapshot(8.5, 5, 8.5, 1, 46).valid()
            && !new AdventureResidents.Snapshot(Double.NaN, 5, 8, 1, 46).valid(), "Unsafe journal coordinate");
    }

    private static void transformOrder() {
        var center = new AdventureCatalog.Point(20, 8, 20);
        double base = AdventureTransformation.distance(new AdventureCatalog.Point(30, 8, 20), center);
        require(AdventureTransformation.distance(new AdventureCatalog.Point(21, 7, 20), center) < base,
            "Nearby floor applies before a far column");
        require(AdventureTransformation.distance(new AdventureCatalog.Point(30, 13, 20), center) > base,
            "Pillar builds from its foot");
    }

    private static void shapes() {
        Vec3 source = Vec3.ZERO;
        Vec3 target = new Vec3(8, 0, 0);
        var burst = AdventureBoss.Strike.aim(pattern("burst", 4, 0), source, target, 20);
        var fan = AdventureBoss.Strike.aim(pattern("fan", 8, 32), source, target, 20);
        var lane = AdventureBoss.Strike.aim(pattern("lane", 8, 2), source, target, 20);
        var mark = AdventureBoss.Strike.aim(pattern("mark", 3, 0), source, target, 20);
        require(burst.contains(new Vec3(3, 0, 0)) && !burst.contains(new Vec3(5, 0, 0)), "Burst radius");
        require(fan.contains(new Vec3(5, 0, 1)) && !fan.contains(new Vec3(-5, 0, 0)), "Fan direction");
        require(lane.contains(new Vec3(6, 0, 1)) && !lane.contains(new Vec3(6, 0, 3)), "Lane width");
        require(mark.contains(target) && !mark.contains(source) && !mark.contains(target.add(0, 5, 0)), "Marked footprint");
        require(mark.end() == 50, "Windup end");
        for (var strike : List.of(burst, fan, lane, mark)) require(!strike.outline().isEmpty(), "Attack needs visible outline");
    }

    private static AdventureBoss.Pattern pattern(String kind, double range, double width) {
        return new AdventureBoss.Pattern(kind, 100, 30, range, width, 4, "Move outside the outline.");
    }

    private static void bossSchema() throws Exception {
        var move = new AdventureBoss.Moves(List.of(new AdventureBoss.Phase(1, List.of(pattern("burst", 5, 0))),
            new AdventureBoss.Phase(.5, List.of(pattern("lane", 8, 2)))));
        AdventureBoss.validate(move);
        try {
            AdventureBoss.validate(new AdventureBoss.Moves(List.of(new AdventureBoss.Phase(.7, List.of(pattern("fan", 8, 32))))));
            throw new AssertionError("Missing baseline phase");
        } catch (java.io.IOException expected) {
            require(expected.getMessage().contains("phase"), "Phase rejection");
        }
    }

    private static void cinematic() throws Exception {
        var frames = List.of(new AdventureCinematics.Frame(0, 4, 2, 5, 170, 0),
            new AdventureCinematics.Frame(80, 8, 4, 9, -170, 40));
        AdventureCinematics.validate(new AdventureCinematics.Cut(frames, 12), new AdventureCatalog.Point(16, 16, 16));
        var middle = AdventureCinematics.sample(frames, 40);
        require(middle.eye().equals(new Vec3(6, 3, 7)) && Math.abs(middle.yaw()) == 180 && middle.pitch() == 20, "Camera midpoint");
        double early = AdventureCinematics.sample(frames, 10).x();
        require(early < 4.5 && early > 4, "Camera eases instead of snapping");
    }

    private static void managedBoss() throws Exception {
        var blocks = new AdventureCatalog.Point(32, 24, 32);
        var managed = new AdventureBoss.Moves(List.of(
            new AdventureBoss.Phase(1, List.of(pattern("charge", 8, 1.4))),
            new AdventureBoss.Phase(.45, List.of(pattern("volley", 9, 0)))),
            true, new AdventureBoss.Moment(32, null, null, null, "signal", 1.4), 24, 14);
        AdventureBoss.validate(managed, blocks);
        var charged = AdventureBoss.Strike.aim(pattern("charge", 8, 1.4), Vec3.ZERO, new Vec3(7, 0, 0), 50);
        require(charged.contains(new Vec3(6, 0, 1)) && !charged.contains(new Vec3(6, 0, 3)), "Charge corridor");
        try {
            AdventureBoss.validate(new AdventureBoss.Moves(managed.phases()), blocks);
            throw new AssertionError("Managed attacks leaked into the older schema");
        } catch (java.io.IOException expected) {
            require(expected.getMessage().contains("attack"), "Managed schema should explain incompatible attacks");
        }
    }

    private static void timeline() throws Exception {
        var frames = List.of(new AdventureCinematics.Frame(0, 2, 4, 5, 0, 0, 78f, null, null),
            new AdventureCinematics.Frame(40, 8, 4, 5, 40, 10, 52f, "cut", "boss"));
        var scene = new AdventureCinematics.Cut(frames, 20, 14, 9, List.of(
            new AdventureCinematics.Cue(25, "move", "boss", new AdventureCatalog.Point(6, 4, 5), null, null, null, null)));
        AdventureCinematics.validate(scene, new AdventureCatalog.Point(32, 24, 32));
        AdventureCinematics.validateActors(scene, java.util.Set.of(), true);
        require(AdventureCinematics.sample(frames, 39).fov() == 78f, "Preserve lens before cut");
        var cut = AdventureCinematics.sample(frames, 40);
        require(cut.eye().equals(new Vec3(8, 4, 5)) && cut.fov() == 52f && "boss".equals(cut.track()), "Camera cut and track");
    }

    private static void portalStyle() throws Exception {
        var tech = new Portals.Style("tech", "#64cdee", .95f, 1.2f);
        Portals.Style.validate(tech);
        require(tech.themeIndex() != Portals.Style.DEFAULT.themeIndex()
            && tech.tint() == 0x64cdee && tech.rate() == 1.2f, "Independent portal appearance");
        try {
            Portals.Style.validate(new Portals.Style("tech", "#64cdee", 2f, 1.2f));
            throw new AssertionError("Accepted a portal outside its safe maximum size");
        } catch (java.io.IOException expected) {
            require(expected.getMessage().contains("scale"), "Portal scale diagnostic");
        }
    }

    private static void combatSchema() throws Exception {
        var start = new AdventureCatalog.Point(2, 1, 2);
        var end = new AdventureCatalog.Point(12, 7, 12);
        var bounds = new AdventureCombat.Bounds(start, end);
        var box = bounds.box(new net.minecraft.core.BlockPos(512, 48, 0));
        require(box.contains(new Vec3(524.5, 55, 12.5)) && !box.contains(new Vec3(525, 55, 12.5)), "Exclusive arena edge");
        for (String key : List.of("guard", "archer", "heavy", "assassin", "mage", "commander")) {
            require(AdventureCombat.Role.find(key) != null, "Unknown authored role " + key);
        }
        var config = new AdventureCombat.Definition(bounds, null, null, null, 20, 12, null, null, null, null,
            null, null, new AdventureCombat.Scaling(1.25, 1.0, .25), null);
        var archer = new Scenario.Enemy("archer", start, 16, "Archer", null, config);
        require(AdventureCombat.scaledHealth(archer, .8, .12, 3) == 24, "Difficulty and explicit party scale");
        try {
            var invalid = new Scenario.Enemy("archer", new AdventureCatalog.Point(13, 1, 2), 16, "Archer", null, config);
            AdventureCombat.validate(invalid, new AdventureCatalog.Point(16, 16, 16));
            throw new AssertionError("Accepted a home outside its combat arena");
        } catch (java.io.IOException expected) {
            require(expected.getMessage().contains("area"), "Arena rejection diagnostic");
        }
    }

    private static void circuit() {
        require(AdventureCircuit.reachable(List.of(3, 6, 12), 9), "Tideglass solution");
        require(!AdventureCircuit.reachable(List.of(3, 6, 12), 1), "Impossible single channel");
        require(AdventureCircuit.reachable(List.of(3, 6, 7), 5), "Skyglass solution");
    }

    private static void tradeFailure() {
        var full = List.of(new TradePlan.Slot(3, 64, true, false), new TradePlan.Slot(64, 64, false, false));
        require(TradePlan.exchange(full, 2, 3, 64).counts() == null, "Full inventory has no slot to receive trade");
        require(TradePlan.exchange(full, 4, 3, 64).counts() == null, "Insufficient payment must fail");
        require(full.getFirst().count() == 3, "Rejected trade must retain source");
    }

    private static void trade() {
        var inventory = List.of(new TradePlan.Slot(2, 64, false, false),
            new TradePlan.Slot(2, 64, true, false), new TradePlan.Slot(62, 64, false, true));
        var result = TradePlan.exchange(inventory, 2, 4, 64);
        require(result.counts() != null && java.util.Arrays.equals(result.counts(), new int[] {2, 2, 64})
            && result.replaced()[1], "Reward replaces consumed stack and merges");
        require(inventory.get(2).count() == 62, "Planning must not mutate live inventory");
        var smaller = TradePlan.exchange(List.of(new TradePlan.Slot(5, 64, true, false)), 5, 1, 64);
        require(smaller.replaced()[0] && smaller.counts()[0] == 1, "Smaller reward must replace item identity");
    }

    private static void journal() throws Exception {
        Path root = Files.createTempDirectory("fa-engine-check");
        Path json = root.resolve("adventures.json");
        String id = UUID.randomUUID().toString();
        try {
            Files.writeString(json, """
                {"version":1,"nextSlot":1,"sessions":{},"visits":{},"profiles":{"%s":{"trophies":["forgotten_kingdom"],
                "secrets":[],"markers":true,"completed":["forgotten_kingdom"],"access":{}}}}
                """.formatted(id));
            var journal = new AdventureJournal(root);
            var profile = journal.state.profiles.get(UUID.fromString(id));
            require(profile.cinematics && profile.trophies.contains("forgotten_kingdom"), "Legacy profile migration");
            profile.cinematics = false;
            journal.save();
            var loaded = new AdventureJournal(root).state.profiles.get(UUID.fromString(id));
            require(!loaded.cinematics && loaded.completed.contains("forgotten_kingdom"), "Persisted accessibility and completion");
        } finally {
            Files.deleteIfExists(json);
            Files.deleteIfExists(root);
        }
    }

    private static void settings() throws Exception {
        Path root = Files.createTempDirectory("fa-settings-check");
        Path file = root.resolve("server.properties");
        try {
            var defaults = AdventureSettings.load(file);
            require(defaults.sessionLimit() == 2 && defaults.generation().writes() == 1600
                && defaults.cleanup().nanos() == 4_000_000L, "Deployment defaults");
            Files.writeString(file, """
                session-limit=8
                generation-writes-per-tick=700
                generation-millis-per-tick=3
                cleanup-writes-per-tick=300
                cleanup-millis-per-tick=2
                layout-prefetch-chunks=2
                passive-mod.testmod=1.2.0
                passive-attachments=testmod:profile
                """);
            var custom = AdventureSettings.load(file);
            require(custom.sessionLimit() == 8 && custom.generation().writes() == 700
                && custom.generation().millis() == 3 && custom.cleanup().writes() == 300
                && custom.cleanup().millis() == 2 && custom.prefetch() == 2
                && custom.passiveMods().get("testmod").equals("1.2.0") && custom.passiveAttachments().size() == 1,
                "Independent budgets and passive attachment keys");
            for (String invalid : List.of("session-limit=0", "cleanup-writes-per-tick=8193", "generation-millis-per-tick=bad",
                "passive-mod.testmod=*", "passive-attachments=unknown:equipment")) {
                Files.writeString(file, invalid);
                try {
                    AdventureSettings.load(file);
                    throw new AssertionError("Accepted invalid configuration: " + invalid);
                } catch (java.io.IOException expected) {
                    require(!expected.getMessage().isBlank(), "Configuration diagnostic");
                }
            }
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(root);
        }
    }

    private static void check(String name, Verified test) throws Exception {
        test.run();
        passed++;
        System.out.println("PASS " + name);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    @FunctionalInterface
    private interface Verified { void run() throws Exception; }
}
