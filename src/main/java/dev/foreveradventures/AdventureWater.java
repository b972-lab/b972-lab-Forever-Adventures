package dev.foreveradventures;

import static dev.foreveradventures.AdventureCatalog.require;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class AdventureWater {
    static final int MAX_CELLS = 8192;
    private static final List<Direction> FLOW = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.DOWN);
    record Basin(AdventureCatalog.Point from, AdventureCatalog.Point to) {}

    static Set<BlockPos> validate(List<Basin> basins, AdventureCatalog.Point size, Map<BlockPos, BlockState> layout,
                                  Set<BlockPos> edits) throws IOException {
        if (basins == null || basins.isEmpty()) {
            require(layout.values().stream().allMatch(state -> state.getFluidState().isEmpty()), "Water requires a declared basin");
            return Set.of();
        }
        require(basins.size() <= 24, "Too many water basin volumes");
        Set<BlockPos> cells = new HashSet<>();
        for (Basin basin : basins) {
            var a = basin.from();
            var b = basin.to();
            require(a != null && b != null && a.x() >= 2 && a.z() >= 2 && a.y() >= 1
                && b.x() < size.x() - 2 && b.z() < size.z() - 2 && b.y() < size.y() - 1
                && a.x() <= b.x() && a.y() <= b.y() && a.z() <= b.z(), "Invalid water basin bounds");
            for (BlockPos cell : BlockPos.betweenClosed(a.offset(BlockPos.ZERO), b.offset(BlockPos.ZERO))) {
                cells.add(cell.immutable());
                require(cells.size() <= MAX_CELLS, "Water exceeds the owned fluid cell budget");
            }
        }
        for (var cell : cells) {
            var state = layout.get(cell);
            require(state != null && (state.isAir() || state.is(Blocks.WATER)) && !edits.contains(cell),
                "Fluid cell must be authored air or vanilla water at " + cell.toShortString());
            for (Direction side : FLOW) {
                var wall = cell.relative(side);
                if (cells.contains(wall)) continue;
                var lining = layout.get(wall);
                require(lining != null && lining.getFluidState().isEmpty() && !edits.contains(wall)
                    && lining.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, wall)
                    && !lining.isRandomlyTicking(), "Water has an open or mutable boundary at " + wall.toShortString());
            }
        }
        for (var entry : layout.entrySet()) {
            require(entry.getValue().getFluidState().isEmpty() || cells.contains(entry.getKey()),
                "Water is outside its owned basin at " + entry.getKey().toShortString());
        }
        return java.util.Collections.unmodifiableSet(cells);
    }

    static boolean compatible(BlockState state) {
        return state.isAir() || state.is(Blocks.WATER) || state.is(Blocks.BARRIER);
    }

    private AdventureWater() {}
}
