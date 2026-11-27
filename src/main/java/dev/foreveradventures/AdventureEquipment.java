package dev.foreveradventures;

import dev.foreveradventures.api.EquipmentIntegration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.InterModComms;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.InterModProcessEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.wrapper.PlayerInvWrapper;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

final class AdventureEquipment {
    private static final Set<String> CORE = Set.of("minecraft", "neoforge", ForeverAdventures.ID);
    private static final int MAX_SLOTS = 256;
    private static final Set<String> REJECTED = new java.util.HashSet<>();
    private static final Map<String, EquipmentIntegration> INTEGRATIONS = new LinkedHashMap<>();

    static void register(InterModProcessEvent event) {
        var curios = ModList.get().getModContainerById(CuriosEquipment.ID);
        if (curios.isPresent() && curios.get().getModInfo().getVersion().toString().equals(CuriosEquipment.VERSION)) {
            try {
                INTEGRATIONS.put(CuriosEquipment.ID, new CuriosEquipment());
            } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
                ForeverAdventures.LOG.error("Curios equipment integration unavailable. Restricted entry will be blocked.", exception);
            }
        }
        var messages = InterModComms.getMessages(ForeverAdventures.ID, "equipment-integration"::equals);
        messages.forEach(message -> {
            String mod = message.senderModId();
            if (CORE.contains(mod) || CuriosEquipment.ID.equals(mod)) {
                ForeverAdventures.LOG.warn("Custom equipment integration ignored for reserved mod ID {}", mod);
                return;
            }
            try {
                if (REJECTED.contains(mod) || !(message.messageSupplier().get() instanceof EquipmentIntegration adapter)
                    || adapter.modVersion().isBlank() || !adapter.format().matches("[a-z0-9_.-]{1,64}")
                    || !adapter.attachments().stream().allMatch(id -> id.getNamespace().equals(mod))
                    || INTEGRATIONS.putIfAbsent(mod, adapter) != null) {
                    throw new IllegalArgumentException("Invalid or duplicate equipment integration");
                }
            } catch (RuntimeException | LinkageError exception) {
                INTEGRATIONS.remove(mod);
                REJECTED.add(mod);
                ForeverAdventures.LOG.error("Equipment integration rejected for {}", mod, exception);
            }
        });
    }

    private final Map<String, EquipmentIntegration> enabled = new LinkedHashMap<>();
    private final List<String> unsupported = new ArrayList<>();
    private final AdventureSettings settings;

    AdventureEquipment(AdventureSettings settings) {
        this.settings = settings;
        for (var mod : ModList.get().getMods()) {
            String id = mod.getModId();
            if (CORE.contains(id)) continue;
            String version = mod.getVersion().toString();
            EquipmentIntegration adapter = INTEGRATIONS.get(id);
            if (adapter != null && version.equals(adapter.modVersion())) enabled.put(id, adapter);
            else if (CuriosEquipment.ID.equals(id) || REJECTED.contains(id) || adapter != null
                || !version.equals(settings.passiveMods().get(id))) {
                unsupported.add(id + "@" + version);
            }
        }
    }

    String blocked() {
        return unsupported.isEmpty() ? null : "Restricted inventory is blocked by unreviewed or unsupported mods: "
            + String.join(", ", unsupported);
    }

    String summary() {
        return "Equipment integrations " + enabled.keySet() + ", reviewed passive mods " + settings.passiveMods().keySet()
            + ", unsupported mods " + unsupported;
    }

    void checkPlayer(ServerPlayer player) {
        String blocked = blocked();
        if (blocked != null) throw new IllegalStateException(blocked);
        for (var entry : NeoForgeRegistries.ATTACHMENT_TYPES.entrySet()) {
            var id = entry.getKey().location();
            if (CORE.contains(id.getNamespace()) || settings.passiveAttachments().contains(id) || !player.hasData(entry.getValue())) continue;
            var adapter = enabled.get(id.getNamespace());
            if (adapter == null || !adapter.attachments().contains(id)) {
                throw new IllegalStateException("Unaccounted player attachment " + id);
            }
        }
        var inventory = player.getInventory();
        if (inventory.getClass() != net.minecraft.world.entity.player.Inventory.class || inventory.getContainerSize() != 41) {
            throw new IllegalStateException("The vanilla inventory layout has been replaced");
        }
        var combined = player.getCapability(Capabilities.ItemHandler.ENTITY);
        if (combined == null || combined.getClass() != PlayerInvWrapper.class) {
            throw new IllegalStateException("Unaccounted combined player inventory capability");
        }
        if (player.getCapability(Capabilities.ItemHandler.ENTITY_AUTOMATION, null) != null) {
            throw new IllegalStateException("Unaccounted player inventory automation capability");
        }
        for (Direction side : Direction.values()) {
            if (player.getCapability(Capabilities.ItemHandler.ENTITY_AUTOMATION, side) != null) {
                throw new IllegalStateException("Unaccounted sided player inventory automation capability");
            }
        }
    }

    CompoundTag capture(ServerPlayer player) {
        checkPlayer(player);
        CompoundTag result = new CompoundTag();
        for (var entry : enabled.entrySet()) {
            var adapter = entry.getValue();
            CompoundTag saved = new CompoundTag();
            saved.putString("Version", adapter.modVersion());
            saved.putString("Format", adapter.format());
            CompoundTag groups = new CompoundTag();
            for (var group : slots(adapter, player).entrySet()) {
                var handler = group.getValue();
                CompoundTag state = new CompoundTag();
                state.putInt("Size", handler.getSlots());
                ListTag items = new ListTag();
                for (int slot = 0; slot < handler.getSlots(); slot++) {
                    ItemStack item = handler.getStackInSlot(slot);
                    if (item.isEmpty()) continue;
                    CompoundTag savedItem = new CompoundTag();
                    savedItem.putInt("Slot", slot);
                    savedItem.put("Item", item.save(player.registryAccess()));
                    savedItem.putString("State", "Live");
                    items.add(savedItem);
                }
                state.put("Items", items);
                groups.put(group.getKey(), state);
            }
            saved.put("Slots", groups);
            result.put(entry.getKey(), saved);
        }
        return result;
    }

    record Change(IItemHandlerModifiable handler, int slot, ItemStack original, CompoundTag journal) {
        void clear() { move(ItemStack.EMPTY, "Clearing", "Stored"); }
        void restore() { move(original, "Applying", "Live"); }

        private void move(ItemStack contents, String inProgress, String done) {
            if (ItemStack.matches(handler.getStackInSlot(slot), contents)) return;
            journal.putString("State", inProgress);
            try {
                handler.setStackInSlot(slot, contents.copy());
            } finally {
                if (ItemStack.matches(handler.getStackInSlot(slot), contents)) {
                    journal.putString("State", done);
                }
            }
            if (!done.equals(journal.getString("State"))) {
                throw new IllegalStateException("Equipment handler did not accept the exact stack");
            }
        }
    }

    List<Change> plan(ServerPlayer player, CompoundTag snapshots, String phase) {
        checkPlayer(player);
        if (!snapshots.getAllKeys().equals(enabled.keySet())) {
            throw new IllegalStateException("Installed equipment integrations differ from the saved visit");
        }
        List<Change> changes = new ArrayList<>();
        for (String mod : snapshots.getAllKeys()) {
            var adapter = enabled.get(mod);
            CompoundTag saved = snapshots.getCompound(mod);
            if (!adapter.modVersion().equals(saved.getString("Version")) || !adapter.format().equals(saved.getString("Format"))
                || !saved.contains("Slots", Tag.TAG_COMPOUND)) throw new IllegalStateException("Incompatible snapshot for " + mod);
            var current = slots(adapter, player);
            var groups = saved.getCompound("Slots");
            if (!groups.getAllKeys().equals(current.keySet())) throw new IllegalStateException("Equipment partitions changed in " + mod);
            for (var group : current.entrySet()) {
                var handler = group.getValue();
                var savedGroup = groups.getCompound(group.getKey());
                int size = handler.getSlots();
                if (!savedGroup.contains("Size", Tag.TAG_INT) || savedGroup.getInt("Size") != size
                    || !savedGroup.contains("Items", Tag.TAG_LIST)) throw new IllegalStateException("Equipment capacity changed in " + mod);
                var original = new CompoundTag[size];
                var items = savedGroup.getList("Items", Tag.TAG_COMPOUND);
                if (items.size() != ((ListTag) savedGroup.get("Items")).size()) throw new IllegalStateException("Malformed equipment list");
                for (Tag value : items) {
                    var item = (CompoundTag) value;
                    int index = item.getInt("Slot");
                    if (!item.contains("Slot", Tag.TAG_INT) || index < 0 || index >= size || original[index] != null) {
                        throw new IllegalStateException("Malformed equipment slot");
                    }
                    original[index] = item;
                }
                for (int slot = 0; slot < size; slot++) {
                    var entry = original[slot];
                    var present = handler.getStackInSlot(slot);
                    if (entry == null) {
                        if (!present.isEmpty()) throw new IllegalStateException("Unexpected item in protected slot of " + mod);
                        continue;
                    }
                    var item = ItemStack.parse(player.registryAccess(), entry.get("Item"))
                        .filter(stack -> !stack.isEmpty()).orElseThrow();
                    if (!handler.isItemValid(slot, item)) throw new IllegalStateException("Saved item is no longer valid in " + mod);
                    String state = entry.getString("State");
                    if (state.isEmpty() && phase.equals("Active") && present.isEmpty()) {
                        entry.putString("State", "Stored");
                        state = "Stored";
                    }
                    if (state.equals("Stored") && present.isEmpty()
                        || state.equals("Live") && !phase.equals("Active") && ItemStack.matches(item, present)) {
                        changes.add(new Change(handler, slot, item, entry));
                    } else {
                        throw new IllegalStateException("Protected slot no longer matches its recovery record in " + mod);
                    }
                }
            }
        }
        return changes;
    }

    private static Map<String, IItemHandlerModifiable> slots(EquipmentIntegration adapter, ServerPlayer player) {
        var slots = Map.copyOf(adapter.slots(player));
        Set<IItemHandlerModifiable> distinct = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        int capacity = 0;
        for (var group : slots.entrySet()) {
            int size = group.getValue().getSlots();
            if (!group.getKey().matches("[a-z0-9_.:/-]{1,96}") || size < 0 || size > MAX_SLOTS
                || (capacity += size) > MAX_SLOTS || slots.size() > MAX_SLOTS || !distinct.add(group.getValue())) {
                throw new IllegalStateException("Unsafe equipment slot layout");
            }
        }
        return slots;
    }
}
