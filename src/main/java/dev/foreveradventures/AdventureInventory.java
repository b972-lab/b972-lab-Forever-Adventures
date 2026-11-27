package dev.foreveradventures;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import dev.foreveradventures.api.EquipmentIntegration;

final class AdventureInventory {
    private static final String KEY = "ForeverAdventuresInventory";
    private static final Set<String> MODES = Set.of("keep", "temporary", "empty");

    record Equipment(int slot, String item, int count) {}

    static void validate(String mode, List<Equipment> equipment) throws java.io.IOException {
        AdventureCatalog.require(mode != null && MODES.contains(mode), "Unsupported inventory policy");
        if (!"temporary".equals(mode)) {
            AdventureCatalog.require(equipment == null || equipment.isEmpty(), "Only temporary policy accepts a kit");
            return;
        }
        AdventureCatalog.require(equipment != null && !equipment.isEmpty() && equipment.size() <= 41, "Missing temporary kit");
        var slots = new HashSet<Integer>();
        for (var entry : equipment) {
            AdventureCatalog.require(entry != null && entry.slot >= 0 && entry.slot < 41 && slots.add(entry.slot),
                "Invalid or duplicate kit slot");
            ResourceLocation id = ResourceLocation.tryParse(entry.item);
            var item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            AdventureCatalog.require(id != null && id.getNamespace().equals("minecraft") && item != null
                && item != net.minecraft.world.item.Items.AIR && entry.count > 0 && entry.count <= new ItemStack(item).getMaxStackSize(),
                "Invalid temporary kit stack");
        }
    }

    static boolean restricted(AdventureCatalog.Manifest policy) {
        return !"keep".equals(policy.inventory());
    }

    static boolean pending(ServerPlayer player) {
        return EquipmentIntegration.isRestricted(player);
    }

    static boolean enter(ServerPlayer player, AdventureCatalog.Manifest policy, AdventureEquipment equipment) {
        if (pending(player)) return false;
        if (!restricted(policy)) return true;

        try {
            equipment.checkPlayer(player);
            // Return the normal cursor and crafting stacks before taking the snapshot.
            player.closeContainer();
            var inventory = player.getInventory();
            CompoundTag original = new CompoundTag();
            original.putInt("Version", 2);
            original.putString("Phase", "Entering");
            original.put("Items", inventory.save(new ListTag()));
            original.putInt("Selected", inventory.selected);
            original.putInt("Mode", player.gameMode.getGameModeForPlayer().getId());
            original.putInt("Level", player.experienceLevel);
            original.putInt("Experience", player.totalExperience);
            original.putFloat("ExperienceProgress", player.experienceProgress);
            var external = equipment.capture(player);
            original.put("Equipment", external);
            var changes = equipment.plan(player, external, "Entering");
            loadVanilla(player, original); // Check the snapshot before any stored item is cleared.

            // Active inventory, supported equipment and this marker share one player NBT save.
            player.getPersistentData().put(KEY, original);
            if (!setMode(player, GameType.ADVENTURE)) {
                if (setMode(player, GameType.byId(original.getInt("Mode")))) {
                    player.getPersistentData().remove(KEY);
                    AdventureSessions.say(player, "Another mod prevented the adventure game mode.");
                } else {
                    quarantine(player, "Original game mode could not be recovered", null);
                }
                return false;
            }
            changes.forEach(AdventureEquipment.Change::clear);
            inventory.clearContent();
            inventory.selected = 0;
            setExperience(player, 0, 0, 0);
            if ("temporary".equals(policy.inventory())) {
                for (var gear : policy.equipment()) {
                    inventory.setItem(gear.slot, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(gear.item)), gear.count));
                }
            }
            original.putString("Phase", "Active");
            sync(player);
            return true;
        } catch (RuntimeException | LinkageError exception) {
            if (pending(player)) return quarantine(player, "Restricted inventory transfer was interrupted", exception);
            ForeverAdventures.LOG.warn("Restricted inventory entry refused for {}: {}", player.getUUID(), exception.getMessage());
            AdventureSessions.say(player, "Adventure equipment could not be safely stored. " + exception.getMessage());
            return false;
        }
    }

    static boolean active(ServerPlayer player, AdventureEquipment equipment) {
        if (!pending(player)) return false;
        try {
            CompoundTag original = player.getPersistentData().getCompound(KEY);
            loadVanilla(player, original);
            if (original.getInt("Version") == 2) {
                if (!"Active".equals(original.getString("Phase"))) return false;
                equipment.plan(player, original.getCompound("Equipment"), "Active");
            } else {
                equipment.plan(player, new CompoundTag(), "Active");
            }
            return player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE;
        } catch (RuntimeException | LinkageError exception) {
            return quarantine(player, exception.getMessage(), exception);
        }
    }

    static boolean restore(ServerPlayer player, AdventureEquipment equipment) {
        if (!pending(player)) return true;
        if (equipment == null) return quarantine(player, "Equipment compatibility configuration unavailable", null);
        try {
            CompoundTag original = player.getPersistentData().getCompound(KEY);
            ListTag items = loadVanilla(player, original);
            int version = original.getInt("Version");
            String phase = version == 1 ? "Active" : original.getString("Phase");
            var changes = equipment.plan(player, original.getCompound("Equipment"), phase);
            if (!setMode(player, GameType.byId(original.getInt("Mode")))) {
                return quarantine(player, "Original game mode was refused", null);
            }
            // Set the phase before the first mutation so a replay accepts only original or empty
            // slots. Active visits accept only empty external slots and quarantine unexpected items.
            if (version == 2) original.putString("Phase", "Restoring");
            clearTransient(player);
            player.closeContainer();
            changes.forEach(AdventureEquipment.Change::restore);
            var inventory = player.getInventory();
            inventory.load(items);
            inventory.selected = original.getInt("Selected");
            setExperience(player, original.getInt("Level"), original.getInt("Experience"), original.getFloat("ExperienceProgress"));
            player.getPersistentData().remove(KEY);
            sync(player);
            return true;
        } catch (RuntimeException | LinkageError exception) {
            return quarantine(player, exception.getMessage(), exception);
        }
    }

    static void clearTransient(ServerPlayer player) {
        if (!pending(player)) return;
        player.containerMenu.setCarried(ItemStack.EMPTY);
        player.inventoryMenu.setCarried(ItemStack.EMPTY);
        player.inventoryMenu.clearCraftingContent();
    }

    private static ListTag loadVanilla(ServerPlayer player, CompoundTag original) {
        int version = original.getInt("Version");
        if ((version != 1 && version != 2) || !original.contains("Items", Tag.TAG_LIST)
            || !original.contains("Selected", Tag.TAG_INT) || !original.contains("Mode", Tag.TAG_INT)
            || !original.contains("Level", Tag.TAG_INT) || !original.contains("Experience", Tag.TAG_INT)
            || !original.contains("ExperienceProgress", Tag.TAG_FLOAT)
            || version == 2 && (!original.contains("Equipment", Tag.TAG_COMPOUND)
                || !Set.of("Entering", "Active", "Restoring").contains(original.getString("Phase")))) {
            throw new IllegalStateException("Malformed stored inventory");
        }
        int selected = original.getInt("Selected");
        int gameMode = original.getInt("Mode");
        int level = original.getInt("Level");
        int experience = original.getInt("Experience");
        float progress = original.getFloat("ExperienceProgress");
        if (selected < 0 || selected > 8 || gameMode < 0 || gameMode > 3 || level < 0 || experience < 0
            || !Float.isFinite(progress) || progress < 0 || progress >= 1) throw new IllegalStateException("Invalid stored player state");
        ListTag items = original.getList("Items", Tag.TAG_COMPOUND);
        if (items.size() != ((ListTag) original.get("Items")).size()) throw new IllegalStateException("Invalid stored stack list");
        Set<Integer> slots = new HashSet<>();
        for (Tag item : items) {
            CompoundTag itemTag = (CompoundTag) item;
            int slot = Byte.toUnsignedInt(itemTag.getByte("Slot"));
            if (!itemTag.contains("Slot", Tag.TAG_BYTE) || !(slot < 36 || slot >= 100 && slot <= 103 || slot == 150)
                || !slots.add(slot) || ItemStack.parse(player.registryAccess(), item).isEmpty()) {
                throw new IllegalStateException("Unreadable stored inventory slot " + slot);
            }
        }
        return items;
    }

    private static boolean setMode(ServerPlayer player, GameType mode) {
        if (player.gameMode.getGameModeForPlayer() != mode) player.setGameMode(mode);
        return player.gameMode.getGameModeForPlayer() == mode;
    }

    private static void sync(ServerPlayer player) {
        player.inventoryMenu.broadcastFullState();
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(player.getInventory().selected));
    }

    private static void setExperience(ServerPlayer player, int level, int experience, float progress) {
        player.setExperienceLevels(level);
        player.totalExperience = experience;
        player.experienceProgress = progress;
    }

    private static boolean quarantine(ServerPlayer player, String reason, Throwable cause) {
        ForeverAdventures.LOG.error("Unrestorable temporary inventory snapshot for {}: {}", player.getUUID(), reason, cause);
        player.connection.disconnect(Component.literal("Your adventure equipment snapshot needs administrator recovery."));
        return false;
    }

    private AdventureInventory() {}
}
