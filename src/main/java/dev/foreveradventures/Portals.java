package dev.foreveradventures;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Portals {
    static final String NPC_TAG = "forever_adventures.portal_knight";
    private static final int LIMIT = 16;
    private final List<Entrance> entrances = new ArrayList<>();

    record Presentation(String npc, String look, String invitation, SimpleParticleType particle, SoundEvent sound, int duration) {}

    boolean summon(ServerPlayer summoner, Presentation appearance, BooleanSupplier available,
                   Predicate<ServerPlayer> onEntry) {
        if (entrances.size() >= LIMIT) {
            summoner.sendSystemMessage(Component.literal("Too many gates are open. Try again when a gate closes."));
            return false;
        }
        ServerLevel level = summoner.serverLevel();
        Direction forward = summoner.getDirection();
        for (Direction direction : List.of(forward, forward.getClockWise(), forward.getCounterClockWise(), forward.getOpposite())) {
            BlockPos ground = summoner.blockPosition().relative(direction, 4);
            for (int offset : new int[] {0, 1, -1}) {
                BlockPos feet = ground.offset(0, offset, 0);
                BlockPos npcFeet = feet.relative(direction.getClockWise(), 2);
                if (!safe(level, feet) || !safe(level, npcFeet)) continue;
                Vec3 center = Vec3.atBottomCenterOf(feet);
                boolean xAxis = direction.getAxis() == Direction.Axis.X;
                double x = xAxis ? .3 : .9;
                double z = xAxis ? .9 : .3;
                AABB opening = new AABB(center.x - x, center.y, center.z - z, center.x + x, center.y + 2.4, center.z + z);
                if (!level.noCollision(opening) || entrances.stream().anyMatch(gate ->
                    gate.level == level && gate.opening.inflate(1.5).intersects(opening))) continue;

                AdventureNpc npc = AdventureNpc.TYPE.get().create(level);
                if (npc == null) return false;
                npc.moveTo(Vec3.atBottomCenterOf(npcFeet));
                npc.setCustomName(Component.literal(appearance.npc()));
                npc.setCustomNameVisible(true);
                npc.look(appearance.look());
                npc.setSilent(true);
                npc.setInvulnerable(true);
                npc.addTag(NPC_TAG);
                if (!level.addFreshEntity(npc)) return false;

                Entrance entrance = new Entrance(level, center, opening, xAxis, npc, appearance, available, onEntry);
                entrance.refreshOccupants();
                entrances.add(entrance);
                level.playSound(null, feet, appearance.sound(), SoundSource.BLOCKS, .8f, .9f);
                summoner.sendSystemMessage(Component.literal(appearance.npc() + " · " + appearance.invitation()));
                summoner.sendSystemMessage(Component.literal("Walk through the gate to join. It opens in two seconds."));
                return true;
            }
        }
        summoner.sendSystemMessage(Component.literal("The gate needs level ground and clear space. Try the book in an open area."));
        return false;
    }

    private static boolean safe(ServerLevel level, BlockPos feet) {
        return level.hasChunkAt(feet) && level.isInWorldBounds(feet.above(2)) && level.getWorldBorder().isWithinBounds(feet)
            && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
            && level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir()
            && level.getBlockState(feet.above(2)).isAir();
    }

    void tick() {
        entrances.removeIf(gate -> {
            if (gate.tick()) return false;
            gate.npc.discard();
            return true;
        });
    }

    void close() {
        entrances.forEach(gate -> gate.npc.discard());
        entrances.clear();
    }

    private static final class Entrance {
        final ServerLevel level;
        final Vec3 center;
        final AABB opening;
        final boolean xAxis;
        final AdventureNpc npc;
        final Presentation appearance;
        final BooleanSupplier available;
        final Predicate<ServerPlayer> onEntry;
        final Set<UUID> occupants = new HashSet<>();
        final Set<UUID> joined = new HashSet<>();
        int age;

        Entrance(ServerLevel level, Vec3 center, AABB opening, boolean xAxis, AdventureNpc npc,
                 Presentation appearance, BooleanSupplier available, Predicate<ServerPlayer> onEntry) {
            this.level = level;
            this.center = center;
            this.opening = opening;
            this.xAxis = xAxis;
            this.npc = npc;
            this.appearance = appearance;
            this.available = available;
            this.onEntry = onEntry;
        }

        void refreshOccupants() {
            Set<UUID> current = new HashSet<>();
            for (ServerPlayer player : level.getPlayers(candidate -> candidate.isAlive() && !candidate.isSpectator()
                && candidate.getBoundingBox().intersects(opening))) {
                UUID id = player.getUUID();
                current.add(id);
                if (age >= 40 && !occupants.contains(id) && !joined.contains(id) && onEntry.test(player)) joined.add(id);
            }
            occupants.clear();
            occupants.addAll(current);
        }

        boolean tick() {
            if (++age >= appearance.duration() || npc.isRemoved() || !available.getAsBoolean()) return false;
            refreshOccupants();
            if (age % 3 == 0) {
                double scale = Math.min(1, age / 40d);
                for (int i = 0; i < 22; i++) {
                    double angle = i * Math.PI / 11 + age * .028;
                    double width = Math.cos(angle) * .89 * scale;
                    level.sendParticles(appearance.particle(), center.x + (xAxis ? 0 : width),
                        center.y + 1.18 + Math.sin(angle) * 1.12 * scale,
                        center.z + (xAxis ? width : 0), 1, .02, .025, .02, 0);
                }
            }
            return true;
        }
    }
}
