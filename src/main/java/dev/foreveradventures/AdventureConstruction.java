package dev.foreveradventures;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.StairsShape;

final class AdventureConstruction {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    // Compute against the assembled blueprint, independent of chunk placement order.
    static BlockState connected(BlockPos position, BlockState state, Map<BlockPos, BlockState> layout) {
        if (state.getBlock() instanceof StairBlock) {
            return state.setValue(BlockStateProperties.STAIRS_SHAPE, stairs(position, state, layout));
        }
        if (!(state.getBlock() instanceof FenceBlock) && !(state.getBlock() instanceof IronBarsBlock)) return state;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            var next = position.relative(direction);
            var neighbor = layout.getOrDefault(next, AIR);
            var face = direction.getOpposite();
            boolean sturdy = neighbor.isFaceSturdy(EmptyBlockGetter.INSTANCE, next, face);
            boolean connects = state.getBlock() instanceof FenceBlock fence
                ? fence.connectsTo(neighbor, sturdy, face)
                : ((IronBarsBlock) state.getBlock()).attachsTo(neighbor, sturdy);
            state = state.setValue(switch (direction) {
                case NORTH -> BlockStateProperties.NORTH;
                case EAST -> BlockStateProperties.EAST;
                case SOUTH -> BlockStateProperties.SOUTH;
                case WEST -> BlockStateProperties.WEST;
                default -> throw new IllegalArgumentException("Expected a horizontal connection");
            }, connects);
        }
        return state;
    }

    private static StairsShape stairs(BlockPos position, BlockState state, Map<BlockPos, BlockState> layout) {
        Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        for (boolean front : new boolean[] {true, false}) {
            var neighbor = layout.getOrDefault(position.relative(front ? facing : facing.getOpposite()), AIR);
            if (!StairBlock.isStairs(neighbor) || neighbor.getValue(BlockStateProperties.HALF) != state.getValue(BlockStateProperties.HALF)) continue;
            Direction across = neighbor.getValue(BlockStateProperties.HORIZONTAL_FACING);
            if (across.getAxis() == facing.getAxis()) continue;
            var side = layout.getOrDefault(position.relative(front ? across.getOpposite() : across), AIR);
            if (StairBlock.isStairs(side) && side.getValue(BlockStateProperties.HORIZONTAL_FACING) == facing
                && side.getValue(BlockStateProperties.HALF) == state.getValue(BlockStateProperties.HALF)) continue;
            boolean left = across == facing.getCounterClockWise();
            if (front) return left ? StairsShape.OUTER_LEFT : StairsShape.OUTER_RIGHT;
            return left ? StairsShape.INNER_LEFT : StairsShape.INNER_RIGHT;
        }
        return StairsShape.STRAIGHT;
    }

    private AdventureConstruction() {}
}
