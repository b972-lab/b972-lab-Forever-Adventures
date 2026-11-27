package dev.foreveradventures;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

final class AdventureCinematics {
    static final int MAX_FRAMES = 12;
    static final int MAX_TICKS = 300;
    static final int LOCAL_RANGE = 32;
    private final Map<UUID, Integer> cutEnds = new HashMap<>();
    private final AdventureSessions sessions;

    record Frame(int tick, double x, double y, double z, float yaw, float pitch) {
        boolean valid() {
            return tick >= 0 && tick <= MAX_TICKS && Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && Float.isFinite(yaw) && Float.isFinite(pitch) && Math.abs(yaw) <= 360 && Math.abs(pitch) <= 90;
        }

        Frame offset(BlockPos origin) {
            return new Frame(tick, x + origin.getX(), y + origin.getY(), z + origin.getZ(), yaw, pitch);
        }

        Vec3 eye() { return new Vec3(x, y, z); }

        Frame between(Frame to, double fraction) {
            double t = fraction * fraction * (3 - 2 * fraction);
            Vec3 eye = eye().lerp(to.eye(), t);
            float head = net.minecraft.util.Mth.rotLerp((float) t, yaw, to.yaw);
            return new Frame(tick, eye.x, eye.y, eye.z, head, (float) (pitch + (to.pitch - pitch) * t));
        }
    }

    record Cut(List<Frame> frames, int audienceRadius) {}

    AdventureCinematics(AdventureSessions sessions) { this.sessions = sessions; }

    static void validate(Cut cut, AdventureCatalog.Point size) throws IOException {
        if (cut == null) return;
        var frames = cut.frames;
        AdventureCatalog.require(frames != null && frames.size() >= 2 && frames.size() <= MAX_FRAMES
            && cut.audienceRadius >= 3 && cut.audienceRadius <= 24, "Invalid cinematic count or audience radius");
        int previous = -1;
        Vec3 first = frames.getFirst().eye();
        for (var frame : frames) {
            AdventureCatalog.require(frame != null && frame.valid() && frame.tick > previous
                && (previous >= 0 || frame.tick == 0) && frame.eye().distanceToSqr(first) <= LOCAL_RANGE * LOCAL_RANGE
                && frame.x >= 0 && frame.x < size.x() && frame.y >= 1 && frame.y < size.y() && frame.z >= 0 && frame.z < size.z(),
                "Invalid cinematic keyframe order or bounds");
            previous = frame.tick;
        }
        AdventureCatalog.require(previous >= 15, "Cinematic must last at least 15 ticks");
    }

    static Frame sample(List<Frame> frames, double tick) {
        for (int i = 1; i < frames.size(); i++) {
            Frame to = frames.get(i);
            if (tick <= to.tick) {
                Frame from = frames.get(i - 1);
                return from.between(to, Math.clamp((tick - from.tick) / (to.tick - from.tick), 0, 1));
            }
        }
        return frames.getLast();
    }

    void play(ServerPlayer player, Cut cut, BlockPos origin, AdventureCatalog.Point focus) {
        var profile = sessions.state().profiles.get(player.getUUID());
        if (!player.isAlive() || player.isSpectator() || profile != null && !profile.cinematics
            || !player.connection.hasChannel(BookNetwork.Cutscene.TYPE)
            || player.distanceToSqr(Vec3.atBottomCenterOf(focus.offset(origin))) > cut.audienceRadius * cut.audienceRadius) return;
        List<Frame> frames = cut.frames.stream().map(frame -> frame.offset(origin)).toList();
        if (frames.stream().anyMatch(frame -> frame.eye().distanceToSqr(player.position()) > LOCAL_RANGE * LOCAL_RANGE)) return;
        cutEnds.put(player.getUUID(), player.getServer().getTickCount() + frames.getLast().tick() + 20);
        PacketDistributor.sendToPlayer(player, new BookNetwork.Cutscene(frames));
    }

    void stop(ServerPlayer player) {
        if (cutEnds.remove(player.getUUID()) != null && player.connection.hasChannel(BookNetwork.Cutscene.TYPE)) {
            PacketDistributor.sendToPlayer(player, new BookNetwork.Cutscene(List.of()));
        }
    }

    void tick(int tick) {
        if (tick % 20 == 0) cutEnds.values().removeIf(end -> tick - end >= 0);
    }
}
