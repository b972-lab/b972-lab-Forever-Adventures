package dev.foreveradventures.api;

import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

/**
 * Stable, directly writable player equipment for restricted adventure visits.
 * Submit an instance through NeoForge IMC to forever_adventures with method "equipment-integration".
 * Registration applies to the sending mod ID and one exact installed version.
 */
public interface EquipmentIntegration {
    String modVersion();

    /** Stable identifier for its slot snapshot format. Change this if stored names or semantics change. */
    String format();

    /** Attachment IDs fully accounted for by this integration. Unrelated player data stays in place. */
    Set<ResourceLocation> attachments();

    /**
     * Return all equipment partitions for this player. Keys must be durable across restarts.
     * Throw if storage is unavailable, pending migration, resized dynamically, or unsafe to restore.
     * Handlers must expose all actual slots, set exact stacks synchronously, and persist in the
     * same player NBT as NeoForge persistent data. Setters must not drop, export, or clone items.
     * The provider must prevent gameplay, menu, automation, and network access to these slots
     * while {@link #isRestricted(ServerPlayer)} is true. Adapters for separately saved data cannot
     * use this contract.
     */
    Map<String, IItemHandlerModifiable> slots(ServerPlayer player);

    /** True while Forever Adventures holds a snapshot for this player. Server thread only. */
    static boolean isRestricted(ServerPlayer player) {
        return player.getPersistentData().contains("ForeverAdventuresInventory");
    }
}
