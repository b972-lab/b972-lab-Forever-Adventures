package dev.foreveradventures;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static dev.foreveradventures.AdventureCatalog.*;

record Scenario(List<Actor> actors, List<Goal> goals, List<Secret> secrets, String trophy, String score, int scoreTicks) {
    record Actor(String id, String name, String look, Point at, boolean companion, Line greeting, Line lore, AdventureShop.Definition shop, Integer firstObjective) {}
    record Line(String speaker, String text, String voice, int ticks) {}
    record Enemy(String type, Point at, double health, String name, String look) {}
    record Goal(String id, String kind, String title, String hint, Point checkpoint, Point target, String actor,
                List<Point> switches, List<Enemy> enemies, int seconds, List<Box> open, Line cue, Line outcome, AdventureCinematics.Cut cutscene, AdventureBoss.Moves boss, Integer cooperativeSeconds, AdventureCircuit.Definition circuit, List<Decoration> decorate, List<String> labels) {}
    record Decoration(Point at, String block) {}
    private static final Set<String> DECORATIONS = Set.of("air", "gold_block", "sea_lantern", "glowstone", "ochre_froglight",
        "pearlescent_froglight", "verdant_froglight", "moss_block", "dark_prismarine", "quartz_block");

    record Secret(String id, Point at, String name, Line clue) {}

    static void validate(Scenario story, Point size) throws IOException {
        require(story != null && text(story.trophy, 80), "Missing story or trophy");
        require(story.actors != null && story.actors.size() <= 16, "Invalid actor list");
        require(story.goals != null && !story.goals.isEmpty() && story.goals.size() <= 64, "Invalid goal count");
        require(story.secrets != null && story.secrets.size() <= 24, "Invalid secret list");
        require(story.score == null || key(story.score) && story.scoreTicks >= 400 && story.scoreTicks <= 12_000, "Invalid score");
        Set<String> actorIds = new HashSet<>();
        for (Actor actor : story.actors) {
            require(actor != null && key(actor.id) && actorIds.add(actor.id) && text(actor.name, 80)
                && AdventureNpc.validLook(actor.look) && inside(actor.at, size), "Invalid actor");
            require(actor.firstObjective == null || actor.firstObjective >= 1 && actor.firstObjective <= story.goals.size(), "Invalid actor entrance objective");
            validate(actor.greeting);
            validate(actor.lore);
            AdventureShop.validate(actor.shop, story.goals.size());
        }
        Set<String> objectives = new HashSet<>();
        for (Goal goal : story.goals) {
            require(goal != null && key(goal.id) && objectives.add(goal.id) && text(goal.title, 90) && text(goal.hint, 260)
                && inside(goal.checkpoint, size) && inside(goal.target, size), "Invalid objective");
            require(goal.kind != null && AdventureMechanics.known(goal.kind), "Unknown mechanic " + goal.kind);
            require(goal.actor == null || actorIds.contains(goal.actor), "Unknown actor for " + goal.id);
            require(!"talk".equals(goal.kind) || goal.actor != null, "Talk objective requires an actor");
            require(goal.switches == null || goal.switches.size() <= 16 && goal.switches.stream().allMatch(point -> inside(point, size)),
                "Invalid switches for " + goal.id);
            require(goal.labels == null || "attune".equals(goal.kind) && goal.switches != null
                && goal.labels.size() == goal.switches.size() && goal.labels.stream().allMatch(label -> text(label, 40)),
                "Control labels must match the attune switches");
            require(!Set.of("sequence", "attune", "relay").contains(goal.kind) || goal.switches != null && !goal.switches.isEmpty(),
                "This mechanic requires switches");
            require(!"relay".equals(goal.kind) || goal.seconds >= 12 && goal.seconds <= 120, "Invalid relay duration");
            require(!"sustain".equals(goal.kind) || goal.seconds >= 4 && goal.seconds <= 180, "Invalid sustain duration");
            require(goal.enemies == null || goal.enemies.size() <= 18, "Too many encounter enemies");
            if (goal.enemies != null) for (Enemy enemy : goal.enemies) {
                require(enemy != null && Set.of("zombie", "husk", "skeleton", "stray", "vindicator", "silverfish", "spider", "duelist").contains(enemy.type)
                    && ("duelist".equals(enemy.type) ? "boss".equals(goal.kind) && AdventureNpc.validLook(enemy.look) : enemy.look == null)
                    && enemy.health >= 4 && enemy.health <= 260 && inside(enemy.at, size) && text(enemy.name, 80), "Invalid enemy");
            }
            require(!Set.of("combat", "boss").contains(goal.kind) || goal.enemies != null && !goal.enemies.isEmpty(), "Missing encounter enemies");
            require(!"boss".equals(goal.kind) || goal.enemies.size() == 1, "Boss objectives have exactly one boss");
            require(goal.open == null || goal.open.size() <= 10, "Too many environmental changes");
            if (goal.open != null) for (Box box : goal.open) {
                var a = box.from();
                var b = box.to();
                require(inside(a, size) && inside(b, size) && a.x() <= b.x() && a.y() <= b.y() && a.z() <= b.z()
                    && (b.x() - a.x() + 1) * (b.y() - a.y() + 1) * (b.z() - a.z() + 1) <= 256
                    && "minecraft:air".equals(box.block()), "Invalid door volume");
            }
            validate(goal.cue);
            validate(goal.outcome);
            AdventureCinematics.validate(goal.cutscene, size);
            require(goal.boss == null || "boss".equals(goal.kind), "Attack patterns require a boss goal");
            AdventureBoss.validate(goal.boss);
            require("linked_circuit".equals(goal.kind) == (goal.circuit != null), "Invalid circuit mechanic assignment");
            if (goal.circuit != null) AdventureCircuit.validate(goal.circuit, goal.switches, size);
            require(goal.decorate == null || goal.decorate.size() <= 128, "Too many decorations");
            if (goal.decorate != null) for (var edit : goal.decorate) {
                require(edit != null && inside(edit.at, size) && edit.block != null && DECORATIONS.contains(edit.block),
                    "Invalid scene decoration");
            }
            require(goal.cooperativeSeconds == null || "relay".equals(goal.kind) && goal.cooperativeSeconds >= 12
                && goal.cooperativeSeconds <= 120, "Invalid cooperative relay duration");
        }
        Set<String> secretIds = new HashSet<>();
        for (Secret secret : story.secrets) {
            require(secret != null && key(secret.id) && secretIds.add(secret.id) && inside(secret.at, size)
                && text(secret.name, 80), "Invalid secret");
            validate(secret.clue);
        }
    }

    static void validate(Line line) throws IOException {
        if (line == null) return;
        require(text(line.speaker, 60) && text(line.text, 300) && key(line.voice) && line.ticks >= 20 && line.ticks <= 600,
            "Invalid voiced line");
    }

    static boolean key(String id) {
        return id != null && id.matches("[a-z0-9_]{1,64}");
    }
}
