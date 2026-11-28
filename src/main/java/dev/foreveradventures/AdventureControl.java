package dev.foreveradventures;

import com.mojang.serialization.MapCodec;
import java.io.IOException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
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

    static boolean supports(BlockState state) { return state.getBlock() instanceof AdventureControl || state.is(Blocks.LEVER); }

    static boolean active(BlockState state) {
        return state.getValue(state.is(Blocks.LEVER) ? BlockStateProperties.POWERED : BlockStateProperties.LIT);
    }

    static BlockState activate(BlockState state, boolean lit) {
        return state.setValue(state.is(Blocks.LEVER) ? BlockStateProperties.POWERED : BlockStateProperties.LIT, lit);
    }

    static void validate(Scenario.Control options) throws IOException {
        if (options == null) return;
        var item = options.requiredItem() == null ? null : ResourceLocation.tryParse(options.requiredItem());
        var sound = options.sound() == null ? null : ResourceLocation.tryParse(options.sound());
        var particle = options.particle() == null ? null : ResourceLocation.tryParse(options.particle());
        AdventureCatalog.require(options.requiredItem() == null || item != null && BuiltInRegistries.ITEM.containsKey(item)
            && BuiltInRegistries.ITEM.get(item) != net.minecraft.world.item.Items.AIR, "Unknown required control item");
        AdventureCatalog.require(options.sound() == null || sound != null && BuiltInRegistries.SOUND_EVENT.containsKey(sound),
            "Unknown control sound");
        AdventureCatalog.require(options.particle() == null || particle != null
            && BuiltInRegistries.PARTICLE_TYPE.getOptional(particle).orElse(null) instanceof SimpleParticleType, "Unknown control particle");
        AdventureCatalog.require(options.cooldown() == null || options.cooldown() >= 4 && options.cooldown() <= 60, "Invalid control cooldown");
    }

    static Component prompt(BlockState state) {
        if (state.is(Blocks.LEVER)) return active(state) ? Component.literal("Lever engaged")
            : Component.keybind("key.use").append(" · turn lever");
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
