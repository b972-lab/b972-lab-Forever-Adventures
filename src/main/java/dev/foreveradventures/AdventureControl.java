package dev.foreveradventures;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class AdventureControl extends Block {
    static final String WARDSTONE_ID = "wardstone";
    static final String WINCH_ID = "gate_winch";
    static final MapCodec<AdventureControl> CODEC = simpleCodec(AdventureControl::new);
    static final net.neoforged.neoforge.registries.DeferredRegister.Blocks BLOCKS =
        net.neoforged.neoforge.registries.DeferredRegister.createBlocks(ForeverAdventures.ID);
    static final net.neoforged.neoforge.registries.DeferredBlock<AdventureControl> WARDSTONE =
        BLOCKS.register(WARDSTONE_ID, () -> new AdventureControl(controlProperties()));
    static final net.neoforged.neoforge.registries.DeferredBlock<AdventureControl> WINCH =
        BLOCKS.register(WINCH_ID, () -> new AdventureControl(controlProperties()));
    private static final VoxelShape OUTLINE = box(1, 0, 1, 15, 16, 15);

    private static Properties controlProperties() {
        return Properties.of().strength(2).noOcclusion().lightLevel(state -> active(state) ? 12 : 6);
    }

    private AdventureControl(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.LIT, false));
    }

    static boolean active(BlockState state) { return state.getValue(BlockStateProperties.LIT); }

    static BlockState activate(BlockState state, boolean lit) { return state.setValue(BlockStateProperties.LIT, lit); }

    static Component prompt(BlockState state) {
        String name = state.is(WINCH.get()) ? "bridge winch" : "wardstone";
        if (active(state)) return Component.literal(state.is(WINCH.get()) ? "Winch locked in place" : "Wardstone lit");
        return Component.keybind("key.use").append(" · " + name);
    }

    @Override protected MapCodec<AdventureControl> codec() { return CODEC; }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return OUTLINE;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.LIT);
    }
}
