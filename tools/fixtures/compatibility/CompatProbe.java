package dev.foreveradventures.testmod;

import dev.foreveradventures.api.EquipmentIntegration;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.InterModComms;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.InterModEnqueueEvent;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

@Mod(CompatProbe.ID)
public final class CompatProbe {
    static final String ID = "fa_compat_probe";
    private static final ResourceLocation INVENTORY_ID = ResourceLocation.fromNamespaceAndPath(ID, "slots");
    private static final ResourceLocation ADVENTURE = ResourceLocation.fromNamespaceAndPath("forever_adventures", "adventures");
    private static final DeferredRegister<AttachmentType<?>> TYPES =
        DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ID);
    private static final java.util.function.Supplier<AttachmentType<ItemStackHandler>> SLOTS =
        TYPES.register("slots", () -> AttachmentType.serializable(() -> new ItemStackHandler(2)).build());
    private boolean veto;
    private boolean failRestore;

    public CompatProbe(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener(this::registerEquipment);
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(this::travel);
    }

    private void registerEquipment(InterModEnqueueEvent event) {
        if (Boolean.getBoolean("fa.compat.unregistered")) return;
        InterModComms.sendTo("forever_adventures", "equipment-integration", () -> new EquipmentIntegration() {
            @Override public String modVersion() { return "1.0.0"; }
            @Override public String format() { return "probe-1"; }
            @Override public Set<ResourceLocation> attachments() { return Set.of(INVENTORY_ID); }
            @Override public Map<String, IItemHandlerModifiable> slots(ServerPlayer player) {
                return Map.of("probe", new ProbeHandler(player.getData(SLOTS)));
            }
        });
    }

    private void travel(EntityTravelToDimensionEvent event) {
        if (veto && event.getEntity().level().dimension().location().equals(ADVENTURE)) event.setCanceled(true);
    }

    private void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("fa_compat_probe").requires(source -> source.hasPermission(2))
            .then(Commands.literal("block_return").executes(context -> {
                veto = !veto;
                context.getSource().sendSuccess(() -> Component.literal("veto=" + veto), false);
                return 1;
            }))
            .then(Commands.literal("interrupt_restore").executes(context -> {
                failRestore = true;
                context.getSource().sendSuccess(() -> Component.literal("restore interruption armed"), false);
                return 1;
            }))
            .then(Commands.literal("seed").executes(context -> {
                for (ServerPlayer player : context.getSource().getServer().getPlayerList().getPlayers()) {
                    if (EquipmentIntegration.isRestricted(player)) continue;
                    player.getData(SLOTS).setStackInSlot(0, new ItemStack(Items.AMETHYST_SHARD, 7));
                    player.getData(SLOTS).setStackInSlot(1, new ItemStack(Items.DIAMOND, 5));
                }
                return 1;
            })));
    }

    private final class ProbeHandler implements IItemHandlerModifiable {
        private final ItemStackHandler contents;

        ProbeHandler(ItemStackHandler contents) { this.contents = contents; }
        @Override public int getSlots() { return contents.getSlots(); }
        @Override public ItemStack getStackInSlot(int slot) { return contents.getStackInSlot(slot); }
        @Override public int getSlotLimit(int slot) { return contents.getSlotLimit(slot); }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return contents.isItemValid(slot, stack); }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }

        @Override public void setStackInSlot(int slot, ItemStack stack) {
            contents.setStackInSlot(slot, stack);
            if (!stack.isEmpty() && failRestore) {
                failRestore = false;
                throw new IllegalStateException("QA interrupted restore immediately after a protected write");
            }
        }
    }
}
