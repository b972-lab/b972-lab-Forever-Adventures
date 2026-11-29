package dev.foreveradventures;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

final class AdventureCinematics {
    static final int MAX_FRAMES = 12;
    static final int MAX_TICKS = 300;
    static final int LOCAL_RANGE = 32;
    private final Map<UUID, Integer> cutEnds = new HashMap<>();
    private final Map<SceneKey, Running> scenes = new HashMap<>();
    private final AdventureSessions sessions;

    record Frame(int tick, double x, double y, double z, float yaw, float pitch, Float fov, String easing, String track) {
        Frame(int tick, double x, double y, double z, float yaw, float pitch) {
            this(tick, x, y, z, yaw, pitch, null, null, null);
        }

        boolean valid() {
            return tick >= 0 && tick <= MAX_TICKS && Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && Float.isFinite(yaw) && Float.isFinite(pitch) && Math.abs(yaw) <= 360 && Math.abs(pitch) <= 90
                && (fov == null || fov >= 25 && fov <= 105)
                && (easing == null || Set.of("smooth", "linear", "ease_in", "ease_out", "cut").contains(easing))
                && (track == null || Scenario.key(track));
        }

        Frame offset(BlockPos origin) {
            return new Frame(tick, x + origin.getX(), y + origin.getY(), z + origin.getZ(), yaw, pitch, fov, easing, track);
        }

        Vec3 eye() { return new Vec3(x, y, z); }

        Frame between(Frame to, double fraction) {
            double t = switch (to.easing == null ? "smooth" : to.easing) {
                case "linear" -> fraction;
                case "ease_in" -> fraction * fraction;
                case "ease_out" -> 1 - (1 - fraction) * (1 - fraction);
                case "cut" -> fraction >= 1 ? 1 : 0;
                default -> fraction * fraction * (3 - 2 * fraction);
            };
            Vec3 eye = eye().lerp(to.eye(), t);
            float head = net.minecraft.util.Mth.rotLerp((float) t, yaw, to.yaw);
            Float lens = fov;
            if (lens == null) lens = to.fov;
            else if (to.fov != null) lens = (float) (lens + (to.fov - lens) * t);
            return new Frame(tick, eye.x, eye.y, eye.z, head, (float) (pitch + (to.pitch - pitch) * t),
                lens, null, t >= 1 ? to.track : track);
        }
    }

    record Cue(int tick, String kind, String actor, AdventureCatalog.Point at, String asset, String pose, Scenario.Line line, Integer count,
               Integer duration, Float facing, List<Scenario.Decoration> changes) {
        Cue(int tick, String kind, String actor, AdventureCatalog.Point at, String asset, String pose, Scenario.Line line, Integer count) {
            this(tick, kind, actor, at, asset, pose, line, count, null, null, null);
        }
    }
    record Cut(List<Frame> frames, int audienceRadius, Integer letterbox, Integer fade, List<Cue> cues) {
        Cut(List<Frame> frames, int audienceRadius) { this(frames, audienceRadius, null, null, null); }
        int bars() { return letterbox == null ? 11 : letterbox; }
        int fadeTicks() { return fade == null ? 6 : fade; }
    }
    private record SceneKey(int slot, Cut cut) {}
    private static final class Running {
        final String chapter;
        final BlockPos origin;
        final int start;
        int position;

        Running(String chapter, BlockPos origin, int start) {
            this.chapter = chapter;
            this.origin = origin;
            this.start = start;
        }
    }

    AdventureCinematics(AdventureSessions sessions) { this.sessions = sessions; }

    static void validate(Cut cut, AdventureCatalog.Point size) throws IOException {
        if (cut == null) return;
        var frames = cut.frames;
        AdventureCatalog.require(frames != null && frames.size() >= 2 && frames.size() <= MAX_FRAMES
            && frames.getFirst() != null && cut.audienceRadius >= 3 && cut.audienceRadius <= 24, "Invalid cinematic count or audience radius");
        AdventureCatalog.require(cut.bars() >= 0 && cut.bars() <= 22 && cut.fadeTicks() >= 0 && cut.fadeTicks() <= 24,
            "Invalid cinematic presentation");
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
        if (cut.cues == null) return;
        AdventureCatalog.require(cut.cues.size() <= 16, "Too many cinematic cues");
        int preceding = 0;
        for (Cue cue : cut.cues) {
            AdventureCatalog.require(cue != null && cue.tick >= preceding && cue.tick <= previous && cue.kind != null,
                "Invalid cinematic cue timing");
            preceding = cue.tick;
            boolean actorCue = Set.of("pose", "move", "turn", "animate").contains(cue.kind);
            AdventureCatalog.require(actorCue == (cue.actor != null), "Cinematic actor is only valid for pose or move");
            AdventureCatalog.require(cue.duration == null || cue.duration >= 10 && cue.duration <= MAX_TICKS, "Invalid cinematic action duration");
            switch (cue.kind) {
                case "pose" -> AdventureCatalog.require(Scenario.key(cue.actor) && AdventureNpc.presentationPose(cue.pose) >= 0,
                    "Cinematic pose requires an actor and known pose");
                case "move" -> AdventureCatalog.require(Scenario.key(cue.actor) && AdventureCatalog.inside(cue.at, size),
                    "Cinematic move requires an actor and destination");
                case "turn" -> AdventureCatalog.require(cue.facing != null && Math.abs(cue.facing) <= 360, "Invalid cinematic facing");
                case "animate" -> AdventureCatalog.require(Scenario.key(cue.asset) && cue.duration != null, "Invalid cinematic clip");
                case "transform" -> {
                    AdventureCatalog.require(AdventureCatalog.inside(cue.at, size) && cue.duration != null && cue.changes != null
                        && !cue.changes.isEmpty() && cue.changes.size() <= 128, "Invalid cinematic transformation");
                    for (var edit : cue.changes) AdventureCatalog.require(Scenario.allowedDecoration(edit, size), "Invalid cinematic block");
                }
                case "voice" -> {
                    AdventureCatalog.require(cue.line != null, "Cinematic voice requires a recorded line");
                    Scenario.validate(cue.line);
                }
                case "sound", "music" -> {
                    var id = cue.asset == null ? null : ResourceLocation.tryParse(cue.asset);
                    AdventureCatalog.require(id != null && BuiltInRegistries.SOUND_EVENT.containsKey(id)
                        && AdventureCatalog.inside(cue.at, size), "Cinematic sound requires a registered sound and position");
                }
                case "particle" -> {
                    var id = cue.asset == null ? null : ResourceLocation.tryParse(cue.asset);
                    AdventureCatalog.require(id != null && BuiltInRegistries.PARTICLE_TYPE.getOptional(id).orElse(null) instanceof SimpleParticleType
                        && AdventureCatalog.inside(cue.at, size) && (cue.count == null || cue.count >= 1 && cue.count <= 48),
                        "Invalid cinematic particle cue");
                }
                default -> throw new IOException("Unknown cinematic cue " + cue.kind);
            }
        }
    }

    static void validateActors(Cut cut, Set<String> ids, boolean boss) throws IOException {
        if (cut == null) return;
        for (var frame : cut.frames) if (frame.track != null) {
            AdventureCatalog.require(ids.contains(frame.track) || boss && frame.track.equals("boss"), "Unknown camera target " + frame.track);
        }
        if (cut.cues != null) for (var cue : cut.cues) if (cue.actor != null) {
            AdventureCatalog.require(ids.contains(cue.actor) || boss && cue.actor.equals("boss"), "Unknown cinematic actor " + cue.actor);
        }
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
        var session = sessions.current(player);
        var profile = sessions.state().profiles.get(player.getUUID());
        boolean enhanced = player.connection.hasChannel(BookNetwork.Timeline.TYPE);
        if (session == null || !player.isAlive() || !player.onGround() || player.isSpectator() || player.isPassenger()
            || profile != null && !profile.cinematics || !(enhanced || player.connection.hasChannel(BookNetwork.Cutscene.TYPE))
            || player.distanceToSqr(Vec3.atBottomCenterOf(focus.offset(origin))) > cut.audienceRadius * cut.audienceRadius) return;
        List<Frame> frames = cut.frames.stream().map(frame -> frame.offset(origin)).toList();
        if (frames.stream().anyMatch(frame -> frame.eye().distanceToSqr(player.position()) > LOCAL_RANGE * LOCAL_RANGE)) return;
        int now = player.getServer().getTickCount();
        cutEnds.put(player.getUUID(), now + frames.getLast().tick() + 2);
        if (cut.cues != null && !cut.cues.isEmpty()) scenes.putIfAbsent(new SceneKey(session.slot, cut), new Running(session.chapter, origin, now));
        if (enhanced) {
            Map<String, Integer> actors = new HashMap<>();
            for (var frame : frames) if (frame.track != null) {
                var actor = sessions.play.cinematicActor(session.slot, frame.track);
                if (actor != null) actors.put(frame.track, actor.getId());
            }
            PacketDistributor.sendToPlayer(player, new BookNetwork.Timeline(frames, cut.bars(), cut.fadeTicks(), actors));
        } else {
            PacketDistributor.sendToPlayer(player, new BookNetwork.Cutscene(frames));
        }
    }

    boolean playing(ServerPlayer player) { return cutEnds.containsKey(player.getUUID()); }

    void stop(ServerPlayer player) {
        if (cutEnds.remove(player.getUUID()) == null) return;
        if (player.connection.hasChannel(BookNetwork.Timeline.TYPE)) {
            PacketDistributor.sendToPlayer(player, new BookNetwork.Timeline(List.of(), 0, 0, Map.of()));
        } else if (player.connection.hasChannel(BookNetwork.Cutscene.TYPE)) {
            PacketDistributor.sendToPlayer(player, new BookNetwork.Cutscene(List.of()));
        }
    }

    void tick(int tick) {
        cutEnds.values().removeIf(end -> tick - end >= 0);
        scenes.entrySet().removeIf(entry -> {
            var key = entry.getKey();
            var session = sessions.state().sessions.get(key.slot);
            var running = entry.getValue();
            if (session == null || session.stage != AdventureJournal.Stage.READY) return true;
            var cues = key.cut.cues;
            while (running.position < cues.size() && tick - running.start >= cues.get(running.position).tick) {
                dispatch(key.slot, running, cues.get(running.position++));
            }
            return tick - running.start > key.cut.frames.getLast().tick();
        });
    }

    private void dispatch(int slot, Running running, Cue cue) {
        var level = sessions.level();
        if (cue.actor != null) {
            var actor = sessions.play.cinematicActor(slot, cue.actor);
            if (actor == null) return;
            int duration = cue.duration == null ? 40 : cue.duration;
            actor.holdForCinematic(duration);
            if (cue.kind.equals("pose")) {
                actor.getNavigation().stop();
                actor.combatPose(AdventureNpc.presentationPose(cue.pose));
            } else if (cue.kind.equals("turn")) {
                actor.getNavigation().stop();
                actor.face(cue.facing);
            } else if (cue.kind.equals("animate")) {
                actor.getNavigation().stop();
                actor.animate(cue.asset, duration);
            } else if (cue.kind.equals("move")) {
                var point = cue.at.offset(running.origin);
                if (level.hasChunkAt(point) && actor.distanceToSqr(Vec3.atBottomCenterOf(point)) < LOCAL_RANGE * LOCAL_RANGE) {
                    actor.getNavigation().moveTo(point.getX() + .5, point.getY(), point.getZ() + .5, .92);
                }
            }
            return;
        }
        if (cue.kind.equals("transform")) {
            sessions.play.cinematicTransform(slot, cue.changes, cue.at, cue.duration);
            return;
        }
        if (cue.kind.equals("voice")) {
            for (var player : level.players()) {
                var session = sessions.current(player);
                if (session != null && session.slot == slot) sessions.audio.timed(player, running.chapter, cue.line);
            }
            return;
        }
        var point = cue.at.offset(running.origin);
        if (!level.hasChunkAt(point)) return;
        var resource = ResourceLocation.parse(cue.asset);
        if (cue.kind.equals("particle")) {
            if (BuiltInRegistries.PARTICLE_TYPE.getOptional(resource).orElse(null) instanceof SimpleParticleType particle) {
                level.sendParticles(particle, point.getX() + .5, point.getY() + .5, point.getZ() + .5,
                    cue.count == null ? 12 : cue.count, .3, .35, .3, .06);
            }
        } else {
            var sound = BuiltInRegistries.SOUND_EVENT.get(resource);
            if (sound != null) level.playSound(null, point, sound, cue.kind.equals("music") ? SoundSource.MUSIC : SoundSource.AMBIENT, .7f, 1);
        }
    }
}
