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
        check("cinematic easing and angle wrap", EngineChecks::cinematic);
        check("overlapping circuit reachability", EngineChecks::circuit);
        check("trade preserves cost on insufficient funds and full inventory", EngineChecks::tradeFailure);
        check("trade merges reward and never consumes a customized stack", EngineChecks::trade);
        check("original journal schema and stable trophies", EngineChecks::journal);
        check("deployment budgets, session cap and exact passive classification", EngineChecks::settings);
        System.out.println("Passed " + passed + " engine checks.");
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
