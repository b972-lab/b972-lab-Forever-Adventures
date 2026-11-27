package dev.foreveradventures;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

final class AdventureBoss {
    record Pattern(String kind, int cooldown, int windup, double range, double width, float damage, String warning) {}
    record Phase(double healthAtMost, List<Pattern> attacks) {}
    record Moves(List<Phase> phases) {}

    private static final Moves CLASSIC = new Moves(List.of(
        new Phase(1, List.of(new Pattern("burst", 150, 20, 4, 0, 5, "The floor trembles. Back away from the king!"))),
        new Phase(.5, List.of(new Pattern("burst", 100, 20, 6, 0, 5, "The floor trembles. Back away from the king!")))
    ));
    private static final Set<String> KINDS = Set.of("burst", "mark", "fan", "lane");
    private static final double HEIGHT_BAND = 3.2;
    private static final double TARGET_RANGE = 18;

    static void validate(Moves moves) throws IOException {
        if (moves == null) return;
        AdventureCatalog.require(moves.phases != null && !moves.phases.isEmpty() && moves.phases.size() <= 5,
            "Boss requires one to five phases");
        double upper = 2;
        for (Phase phase : moves.phases) {
            AdventureCatalog.require(phase != null && Double.isFinite(phase.healthAtMost) && phase.healthAtMost > 0
                && phase.healthAtMost <= 1 && phase.healthAtMost < upper && (upper != 2 || phase.healthAtMost == 1)
                && phase.attacks != null && !phase.attacks.isEmpty() && phase.attacks.size() <= 8, "Invalid boss phase");
            upper = phase.healthAtMost;
            for (Pattern pattern : phase.attacks) {
                AdventureCatalog.require(pattern != null && pattern.kind != null && KINDS.contains(pattern.kind)
                    && pattern.cooldown >= 40 && pattern.cooldown <= 600 && pattern.cooldown % 10 == 0
                    && pattern.windup >= 20 && pattern.windup < pattern.cooldown && pattern.windup % 10 == 0
                    && pattern.range >= 2 && pattern.range <= 16 && pattern.damage > 0 && pattern.damage <= 20
                    && AdventureCatalog.text(pattern.warning, 130), "Invalid boss attack");
                AdventureCatalog.require(switch (pattern.kind) {
                    case "fan" -> pattern.width >= 15 && pattern.width <= 67;
                    case "lane" -> pattern.width >= 1 && pattern.width <= 5;
                    default -> pattern.width == 0;
                }, "Invalid boss attack width");
            }
        }
    }

    record Strike(Pattern pattern, Vec3 origin, Vec3 forward, int end) {
        private static final Vec3 FORWARD = new Vec3(0, 0, 1);

        static Strike aim(Pattern pattern, Vec3 source, Vec3 target, int now) {
            Vec3 direction = new Vec3(target.x - source.x, 0, target.z - source.z);
            direction = direction.lengthSqr() < 1e-6 ? FORWARD : direction.normalize();
            return new Strike(pattern, pattern.kind.equals("mark") ? target : source, direction, now + pattern.windup);
        }

        boolean contains(Vec3 position) {
            Vec3 relative = position.subtract(origin);
            if (Math.abs(relative.y) > HEIGHT_BAND) return false;
            double length = Math.hypot(relative.x, relative.z);
            double along = relative.x * forward.x + relative.z * forward.z;
            double cross = relative.x * forward.z - relative.z * forward.x;
            return switch (pattern.kind) {
                case "fan" -> length <= pattern.range && along >= length * Math.cos(Math.toRadians(pattern.width));
                case "lane" -> along >= 0 && along <= pattern.range && Math.abs(cross) <= pattern.width;
                default -> length <= pattern.range;
            };
        }

        List<Vec3> outline() {
            List<Vec3> points = new ArrayList<>();
            switch (pattern.kind) {
                case "fan" -> {
                    double heading = Math.atan2(forward.z, forward.x);
                    double half = Math.toRadians(pattern.width);
                    for (int index = 0; index <= 16; index++) {
                        double angle = heading - half + 2 * half * index / 16;
                        points.add(origin.add(pattern.range * Math.cos(angle), .25, pattern.range * Math.sin(angle)));
                    }
                    edges(points, heading - half, heading + half);
                }
                case "lane" -> {
                    double x = -forward.z * pattern.width;
                    double z = forward.x * pattern.width;
                    for (int index = 0; index <= 12; index++) {
                        Vec3 along = origin.add(forward.scale(pattern.range * index / 12));
                        points.add(along.add(x, .25, z));
                        points.add(along.add(-x, .25, -z));
                    }
                }
                default -> {
                    for (int index = 0; index < 26; index++) {
                        double angle = index * Math.PI / 13;
                        points.add(origin.add(pattern.range * Math.cos(angle), .25, pattern.range * Math.sin(angle)));
                    }
                }
            }
            return points;
        }

        private void edges(List<Vec3> points, double left, double right) {
            for (int i = 1; i < 7; i++) {
                double r = pattern.range * i / 7;
                points.add(origin.add(r * Math.cos(left), .25, r * Math.sin(left)));
                points.add(origin.add(r * Math.cos(right), .25, r * Math.sin(right)));
            }
        }
    }

    static final class Fight {
        private ServerBossEvent bar;
        private int phase = -1;
        private int sequence;
        private int ready;
        private Strike strike;

        void tick(Mob boss, List<ServerPlayer> party, Moves configured, double scale, int now) {
            List<ServerPlayer> spectators = party.stream().filter(player -> player.distanceToSqr(boss) < 45 * 45).toList();
            if (spectators.isEmpty()) {
                close();
                return;
            }
            if (bar == null) {
                bar = new ServerBossEvent(boss.getName(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
            }
            for (var player : List.copyOf(bar.getPlayers())) if (!spectators.contains(player)) bar.removePlayer(player);
            spectators.forEach(bar::addPlayer);
            float remaining = Math.clamp(boss.getHealth() / boss.getMaxHealth(), 0, 1);
            bar.setProgress(remaining);

            if (strike != null) {
                if (now - strike.end < 0) {
                    if (now % 20 == 0) particles(boss, strike, false);
                    return;
                }
                resolve(boss, spectators, strike, scale);
                ready = now + strike.pattern.cooldown - strike.pattern.windup;
                strike = null;
                return;
            }

            Moves moves = configured == null ? CLASSIC : configured;
            int newPhase = 0;
            for (int i = 1; i < moves.phases.size(); i++) if (remaining <= moves.phases.get(i).healthAtMost) newPhase = i;
            if (phase != newPhase) {
                phase = newPhase;
                sequence = 0;
                ready = now + moves.phases.get(phase).attacks.getFirst().cooldown
                    - moves.phases.get(phase).attacks.getFirst().windup;
            }
            if (now - ready < 0) return;
            var target = spectators.stream().filter(player -> !player.isCreative() && !player.isSpectator()
                    && player.distanceToSqr(boss) <= TARGET_RANGE * TARGET_RANGE)
                .min(Comparator.comparingDouble(boss::distanceToSqr)).orElse(null);
            if (target == null) return;
            var attacks = moves.phases.get(phase).attacks;
            var pattern = attacks.get(sequence);
            sequence = (sequence + 1) % attacks.size();
            strike = Strike.aim(pattern, boss.position(), target.position(), now);
            for (ServerPlayer player : spectators) {
                player.displayClientMessage(Component.literal(pattern.warning), true);
                player.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.HOSTILE, .8f, .65f);
            }
            particles(boss, strike, false);
        }

        private static void resolve(Mob boss, List<ServerPlayer> party, Strike strike, double scale) {
            particles(boss, strike, true);
            boss.level().playSound(null, boss.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, .5f, .82f);
            float damage = (float) (strike.pattern.damage * scale);
            for (ServerPlayer player : party) {
                if (strike.contains(player.position()) && !player.isCreative() && !player.isSpectator()) {
                    player.hurt(boss.damageSources().mobAttack(boss), damage);
                }
            }
        }

        private static void particles(Mob boss, Strike strike, boolean release) {
            if (boss.level() instanceof net.minecraft.server.level.ServerLevel level) {
                var type = release ? ParticleTypes.CLOUD : ParticleTypes.FLAME;
                for (Vec3 point : strike.outline()) level.sendParticles(type, point.x, point.y, point.z, 1, 0, .03, 0, 0);
            }
        }

        void close() {
            if (bar != null) bar.removeAllPlayers();
            bar = null;
            strike = null;
            phase = -1;
        }
    }

    private AdventureBoss() {}
}
