package dev.foreveradventures;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** The vanilla spread hook leaves every unowned fluid source alone. */
public final class AdventureFluidBoundary {
    public static boolean canSpread(ServerLevel level, BlockPos source, BlockPos destination) {
        if (!level.dimension().equals(AdventureSessions.DIMENSION)) return true;
        var sessions = AdventureEvents.sessions(level.getServer());
        if (sessions == null) return true;
        int slot = AdventureSessions.slotAt(source);
        var session = sessions.state().sessions.get(slot);
        var chapter = session == null ? null : sessions.compatible(session);
        if (chapter == null || chapter.water().isEmpty()) return true;
        BlockPos origin = AdventureSessions.origin(slot);
        return !chapter.water().contains(source.subtract(origin))
            || chapter.water().contains(destination.subtract(origin));
    }

    private AdventureFluidBoundary() {}
}
