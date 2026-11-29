package dev.foreveradventures;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

public final class AdventureMechanics {
    private static final Map<String, Mechanic> MECHANICS = new HashMap<>();

    interface Mechanic {
        default void tick(AdventurePlay.Scene scene) {}
        default void block(AdventurePlay.Scene scene, ServerPlayer player, BlockPos position) {}
        default void actor(AdventurePlay.Scene scene, ServerPlayer player, String id) {}
    }

    // New mechanics register a distinct ID and can combine encounters, switches, timed
    // presence and state updates while sharing the session journal and recovery model.
    static void register(String id, Mechanic mechanic) {
        if (MECHANICS.putIfAbsent(id, mechanic) != null) throw new IllegalArgumentException("Duplicate mechanic " + id);
    }

    static boolean known(String id) { return MECHANICS.containsKey(id); }
    static Mechanic get(String id) { return MECHANICS.get(id); }

    static {
        register("talk", new Mechanic() {
            @Override
            public void tick(AdventurePlay.Scene scene) { scene.proximityConversation(); }

            @Override
            public void actor(AdventurePlay.Scene scene, ServerPlayer player, String id) {
                if (scene.goal().proximity() == null && id.equals(scene.goal().actor())) scene.advance();
            }
        });
        register("reach", new Mechanic() {
            @Override
            public void tick(AdventurePlay.Scene scene) {
                if (scene.near(scene.goal().target(), scene.goal().arrivalRadius() == null ? 3 : scene.goal().arrivalRadius())) scene.advance();
            }
        });
        register("combat", new Mechanic() {
            @Override
            public void tick(AdventurePlay.Scene scene) { scene.encounter(false); }
        });
        register("boss", new Mechanic() {
            @Override
            public void tick(AdventurePlay.Scene scene) { scene.encounter(true); }
        });
        register("sequence", new Mechanic() {
            @Override
            public void block(AdventurePlay.Scene scene, ServerPlayer player, BlockPos position) {
                int pressed = scene.switchAt(position);
                if (pressed < 0) return;
                int expected = scene.session().progress;
                if (pressed == expected) scene.recordSwitch(player, expected + 1, pressed);
                else if (pressed != expected - 1) {
                    scene.session().progress = 0;
                    scene.commit();
                    scene.feedback("The pattern faded. Begin with the first switch.");
                }
            }
        });
        register("attune", new Mechanic() {
            @Override
            public void block(AdventurePlay.Scene scene, ServerPlayer player, BlockPos position) {
                int pressed = scene.switchAt(position);
                if (pressed < 0 || !scene.session().flags.add("switch:" + pressed)) return;
                scene.recordSwitch(player, scene.session().progress + 1, pressed);
            }
        });
        register("relay", new Mechanic() {
            @Override
            public void tick(AdventurePlay.Scene scene) {
                scene.relayTimeRemaining();
            }

            @Override
            public void block(AdventurePlay.Scene scene, ServerPlayer player, BlockPos position) {
                int pressed = scene.switchAt(position);
                if (pressed < 0) return;
                if (scene.relayTimeRemaining() == 0) scene.beginRelay();
                if (!scene.session().flags.add("switch:" + pressed)) return;
                scene.recordSwitch(player, scene.session().progress + 1, pressed);
            }
        });
        register("linked_circuit", new Mechanic() {
            @Override
            public void tick(AdventurePlay.Scene scene) {
                AdventureCircuit.paint(scene, scene.goal().circuit(), scene.session().progress);
            }

            @Override
            public void block(AdventurePlay.Scene scene, ServerPlayer player, BlockPos position) {
                int index = scene.switchAt(position);
                if (index >= 0) AdventureCircuit.toggle(scene, player, index);
            }
        });
        register("sustain", new Mechanic() {
            @Override
            public void tick(AdventurePlay.Scene scene) {
                if (scene.near(scene.goal().target(), 5)) {
                    int elapsed = scene.runtime().heldTicks += AdventurePlay.INTERVAL;
                    if (elapsed >= scene.goal().seconds() * 20) scene.advance();
                    else if (elapsed % 100 == 0) scene.feedback((scene.goal().seconds() - elapsed / 20) + " seconds remaining.");
                } else {
                    scene.runtime().heldTicks = 0;
                }
            }
        });
    }

    private AdventureMechanics() {}
}
