package dev.foreveradventures;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

final class AdventureCircuit {
    record Indicator(AdventureCatalog.Point at, String label) {}
    record Definition(List<Indicator> indicators, List<Integer> effects, int desired) {}

    static void validate(Definition circuit, List<AdventureCatalog.Point> switches, AdventureCatalog.Point size) throws IOException {
        AdventureCatalog.require(circuit != null && circuit.indicators != null && circuit.indicators.size() >= 2
            && circuit.indicators.size() <= 10 && switches != null && !switches.isEmpty() && switches.size() <= 12
            && circuit.effects != null && circuit.effects.size() == switches.size(), "Invalid linked circuit");
        int width = 1 << circuit.indicators.size();
        AdventureCatalog.require(circuit.desired > 0 && circuit.desired < width, "Circuit target mask is invalid");
        var coordinates = new HashSet<>(switches);
        AdventureCatalog.require(coordinates.size() == switches.size(), "Repeated circuit switch");
        var labels = new HashSet<String>();
        for (Indicator signal : circuit.indicators) {
            AdventureCatalog.require(signal != null && AdventureCatalog.inside(signal.at, size) && coordinates.add(signal.at)
                && AdventureCatalog.text(signal.label, 20) && labels.add(signal.label), "Invalid circuit indicator");
        }
        for (Integer effect : circuit.effects) AdventureCatalog.require(effect != null && effect > 0 && effect < width, "Invalid circuit effect");
        AdventureCatalog.require(reachable(circuit.effects, circuit.desired), "Unsolvable circuit");
    }

    static boolean reachable(List<Integer> effects, int desired) {
        Set<Integer> masks = new HashSet<>();
        masks.add(0);
        for (int effect : effects) {
            for (int reachable : List.copyOf(masks)) masks.add(reachable ^ effect);
        }
        return masks.contains(desired);
    }

    static void paint(AdventurePlay.Scene scene, Definition circuit, int mask) {
        for (int i = 0; i < circuit.indicators.size(); i++) {
            var indicator = circuit.indicators.get(i);
            var pos = indicator.at.offset(scene.origin());
            if (scene.level().getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) continue;
            var state = ((mask >> i) & 1) != 0 ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.DARK_PRISMARINE.defaultBlockState();
            scene.editBlock(pos, state);
        }
    }

    static void toggle(AdventurePlay.Scene scene, ServerPlayer player, int index) {
        Definition circuit = scene.goal().circuit();
        int mask = scene.session().progress ^ circuit.effects.get(index);
        scene.session().progress = mask;
        if (mask == circuit.desired) {
            scene.advance();
        } else if (scene.commit()) {
            paint(scene, circuit, mask);
            var active = new java.util.ArrayList<String>();
            for (int i = 0; i < circuit.indicators.size(); i++) {
                if (((mask >> i) & 1) != 0) active.add(circuit.indicators.get(i).label);
            }
            player.displayClientMessage(Component.literal(active.isEmpty() ? "All channels closed" : "Open channels · " + String.join(", ", active)), true);
        }
    }

    private AdventureCircuit() {}
}
