package dev.foreveradventures;

import dev.foreveradventures.api.EquipmentIntegration;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

/** Optional bridge for the published Curios 9.5.1+1.21.1 API. */
final class CuriosEquipment implements EquipmentIntegration {
    static final String ID = "curios";
    static final String VERSION = "9.5.1+1.21.1";
    private static final String API = "top.theillusivec4.curios.api.";
    private final Method inventory;
    private final Method curios;
    private final Method equipped;
    private final Method cosmetic;
    private final Method modifiers;
    private final Method cachedModifiers;

    CuriosEquipment() throws ReflectiveOperationException {
        var api = Class.forName(API + "CuriosApi");
        var handler = Class.forName(API + "type.capability.ICuriosItemHandler");
        var group = Class.forName(API + "type.inventory.ICurioStacksHandler");
        inventory = api.getMethod("getCuriosInventory", LivingEntity.class);
        curios = handler.getMethod("getCurios");
        equipped = group.getMethod("getStacks");
        cosmetic = group.getMethod("getCosmeticStacks");
        modifiers = group.getMethod("getModifiers");
        cachedModifiers = group.getMethod("getCachedModifiers");
        var curio = api.getMethod("getCurio", ItemStack.class);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.RightClickItem event) -> {
            if (!(event.getEntity() instanceof ServerPlayer player) || !EquipmentIntegration.isRestricted(player)) return;
            try {
                // CurioCanEquipEvent is also used to load persisted slots. Guard the user action
                // instead, so Curios never migrates an original item during restore or login.
                if (((Optional<?>) curio.invoke(null, event.getItemStack())).isPresent()) event.setCanceled(true);
            } catch (ReflectiveOperationException | LinkageError exception) {
                event.setCanceled(true);
                ForeverAdventures.LOG.error("Curios item-use guard failed", exception);
            }
        });
    }

    @Override public String modVersion() { return VERSION; }
    @Override public String format() { return "stable-slots-1"; }
    @Override public Set<ResourceLocation> attachments() {
        return Set.of(ResourceLocation.fromNamespaceAndPath(ID, "inventory"));
    }

    @Override
    public Map<String, IItemHandlerModifiable> slots(ServerPlayer player) {
        var slots = new LinkedHashMap<String, IItemHandlerModifiable>();
        try {
            var handler = ((Optional<?>) inventory.invoke(null, player)).orElseThrow();
            for (var entry : ((Map<?, ?>) curios.invoke(handler)).entrySet()) {
                Object group = entry.getValue();
                if (!((Map<?, ?>) modifiers.invoke(group)).isEmpty() || !((Set<?>) cachedModifiers.invoke(group)).isEmpty()) {
                    throw new IllegalStateException("Curios slot-count modifiers are active");
                }
                slots.put(entry.getKey() + "/equipped", (IItemHandlerModifiable) equipped.invoke(group));
                slots.put(entry.getKey() + "/cosmetic", (IItemHandlerModifiable) cosmetic.invoke(group));
            }
            return slots;
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Curios equipment API unavailable", exception);
        }
    }
}
