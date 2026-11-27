package dev.foreveradventures;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class LivingBook extends BaseEntityBlock {
    private static final MapCodec<LivingBook> CODEC = simpleCodec(LivingBook::new);
    static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ForeverAdventures.ID);
    static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ForeverAdventures.ID);
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ForeverAdventures.ID);
    static final DeferredBlock<LivingBook> BLOCK = BLOCKS.register("living_book",
        () -> new LivingBook(BlockBehaviour.Properties.of().strength(1).lightLevel(state -> 7).noOcclusion()));
    static final DeferredItem<BlockItem> ITEM = ITEMS.register("living_book", () ->
        new BlockItem(BLOCK.get(), new Item.Properties().stacksTo(1).rarity(Rarity.RARE)) {
            @Override
            public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
                if (player instanceof ServerPlayer serverPlayer) BookNetwork.open(serverPlayer, null);
                return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
            }
        });

    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Placed>> ENTITY = ENTITIES.register("living_book",
        () -> BlockEntityType.Builder.of(Placed::new, BLOCK.get()).build(null));

    public static final class Placed extends BlockEntity {
        private Placed(BlockPos pos, BlockState state) {
            super(ENTITY.get(), pos, state);
        }
    }

    @Override protected MapCodec<LivingBook> codec() { return CODEC; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Placed(pos, state); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }

    private static final VoxelShape SHAPE = box(1, 1, 3, 15, 11, 13);

    private LivingBook(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) BookNetwork.open(serverPlayer, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        level.addParticle(ParticleTypes.ENCHANT, pos.getX() + random.nextDouble(), pos.getY() + 0.45 + random.nextDouble() * 0.5,
            pos.getZ() + random.nextDouble(), 0, 0.15, 0);
    }
}
