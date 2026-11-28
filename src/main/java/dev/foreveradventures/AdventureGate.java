package dev.foreveradventures;

import static dev.foreveradventures.AdventureCatalog.require;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class AdventureGate {
    record Motion(int ticks) {}
    record Opening(int tick, int step) {}
    record Plan(int ticks, List<List<AdventureCatalog.Cell>> frames) {
        int stepAt(int elapsed) {
            return Math.min(frames.size() - 1, Math.max(0, elapsed) * (frames.size() - 1) / ticks);
        }

        boolean place(AdventurePlay.Scene scene, int step) {
            var base = scene.origin();
            for (var cell : frames.get(step)) {
                var position = cell.local().offset(base);
                if (!scene.level().hasChunkAt(position)) return false;
                var state = scene.level().getBlockState(position);
                if (state.hasBlockEntity() || !scene.editable(position, state)) {
                    throw new IllegalStateException("Foreign block in animated gate at " + position.toShortString());
                }
            }
            for (var cell : frames.get(step)) scene.editBlock(cell.local().offset(base), cell.state());
            return true;
        }
    }

    static void validate(Motion motion, List<AdventureCatalog.Box> boxes) throws IOException {
        if (motion == null) return;
        require(boxes != null && boxes.size() == 1 && motion.ticks >= 16 && motion.ticks <= 160,
            "A gate needs one opening and 16–160 ticks of lift time");
        var from = boxes.getFirst().from();
        var to = boxes.getFirst().to();
        require((from.x() == to.x() || from.z() == to.z()) && to.y() - from.y() < 7
            && Math.max(to.x() - from.x(), to.z() - from.z()) < 14, "Invalid portcullis dimensions");
    }

    static Plan compile(Scenario.Goal goal, AdventureCatalog.Point size, Map<BlockPos, BlockState> layout,
                        Map<BlockPos, Set<BlockState>> edits) throws IOException {
        var opening = goal.open().getFirst();
        var a = opening.from();
        var b = opening.to();
        int height = b.y() - a.y() + 1;
        require(b.y() + height < size.y(), "Portcullis shaft exits the layout");
        var min = a.offset(BlockPos.ZERO);
        var top = b.offset(BlockPos.ZERO).above(height);
        var area = new ArrayList<BlockPos>();
        var shut = new LinkedHashMap<BlockPos, BlockState>();
        for (var original : BlockPos.betweenClosed(min, top)) {
            var point = original.immutable();
            var state = layout.get(point);
            boolean closed = point.getY() <= b.y();
            require(state != null && (closed ? state.is(Blocks.IRON_BARS) : state.isAir())
                && (!edits.containsKey(point) || closed && edits.get(point).isEmpty()),
                "Portcullis needs authored iron bars and an empty shaft at " + point.toShortString());
            area.add(point);
            if (closed) shut.put(point, state);
        }
        // Overlay only the owned slot on the template while deriving the vanilla connections.
        var frames = new ArrayList<List<AdventureCatalog.Cell>>();
        for (int step = 0; step <= height; step++) {
            var scene = new LinkedHashMap<BlockPos, BlockState>();
            for (var point : area) {
                scene.put(point, shut.getOrDefault(point.below(step), Blocks.AIR.defaultBlockState()));
            }
            var combined = new java.util.HashMap<BlockPos, BlockState>(scene);
            for (var point : area) {
                for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    var side = point.relative(direction);
                    if (layout.containsKey(side)) combined.putIfAbsent(side, layout.get(side));
                }
            }
            var frame = new ArrayList<AdventureCatalog.Cell>();
            scene.forEach((point, state) -> {
                var shaped = AdventureConstruction.connected(point, state, combined);
                frame.add(new AdventureCatalog.Cell(point, shaped));
                edits.computeIfAbsent(point, ignored -> new java.util.HashSet<>()).add(shaped);
            });
            frames.add(List.copyOf(frame));
        }
        return new Plan(goal.motion().ticks, List.copyOf(frames));
    }

    private AdventureGate() {}
}
