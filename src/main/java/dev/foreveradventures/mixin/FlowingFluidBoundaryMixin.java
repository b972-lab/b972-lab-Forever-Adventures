package dev.foreveradventures.mixin;

import dev.foreveradventures.AdventureFluidBoundary;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FlowingFluid.class)
abstract class FlowingFluidBoundaryMixin {
    @Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true, remap = false)
    private void foreverAdventures$checkBasin(LevelAccessor level, BlockPos destination, BlockState block,
                                             Direction direction, FluidState fluid, CallbackInfo callback) {
        if (level instanceof ServerLevel server
            && !AdventureFluidBoundary.canSpread(server, destination.relative(direction.getOpposite()), destination)) {
            callback.cancel();
        }
    }
}
