package dev.foreveradventures;

import java.io.IOException;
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

    record Style(String theme, String color, Float scale, Float speed) {
        static final Style DEFAULT = new Style("arcane", "#ac78ff", 1f, 1f);
        private static final List<String> THEMES = List.of("arcane", "tech", "rift", "cosmic", "haunted", "elemental");

        static void validate(Style style) throws IOException {
            if (style == null) return;
            AdventureCatalog.require((style.theme == null || THEMES.contains(style.theme))
                && (style.color == null || style.color.matches("#[0-9a-fA-F]{6}"))
                && style.size() >= .75f && style.size() <= 1.35f
                && style.rate() >= .35f && style.rate() <= 2.5f, "Invalid portal theme, color, scale or speed");
        }

        int themeIndex() { return theme == null ? 0 : THEMES.indexOf(theme); }
        int tint() { return Integer.parseInt((color == null ? DEFAULT.color : color).substring(1), 16); }
        float size() { return scale == null ? 1 : scale; }
        float rate() { return speed == null ? 1 : speed; }
    }

    record Presentation(String npc, String look, String invitation, SimpleParticleType particle, SoundEvent sound, int duration, Style style) {}

    boolean summon(ServerPlayer summoner, Presentation appearance, BooleanSupplier available,
                   Predicate<ServerPlayer> onEntry) {
        if (entrances.size() >= LIMIT) {
            summoner.sendSystemMessage(Component.literal("Too many gates are open. Try again when a gate closes."));
            return false;
        }
        ServerLevel level = summoner.serverLevel();
        Direction forward = summoner.getDirection();
        for (Direction direction : List.of(forward, forward.getClockWise(), forward.getCounterClockWise(), forward.getOpposite())) {
            for (int distance : new int[] {4, 5, 3, 6}) for (int offset : new int[] {0, 1, -1, 2, -2}) {
                BlockPos feet = summoner.blockPosition().relative(direction, distance).offset(0, offset, 0);
                BlockPos npcFeet = feet.relative(direction.getClockWise(), appearance.style.size() > 1.1f ? 3 : 2);
                if (!safe(level, feet) || !safe(level, npcFeet)
                    || !safe(level, feet.relative(direction)) || !safe(level, feet.relative(direction.getOpposite()))) continue;
                Vec3 center = Vec3.atBottomCenterOf(feet);
                boolean xAxis = direction.getAxis() == Direction.Axis.X;
                double wide = .9 * appearance.style.size();
                double x = xAxis ? .3 : wide;
                double z = xAxis ? wide : .3;
                AABB opening = new AABB(center.x - x, center.y, center.z - z, center.x + x,
                    center.y + 2.34 * appearance.style.size(), center.z + z);
                if (!level.noCollision(opening.inflate(.13, 0, .13)) || entrances.stream().anyMatch(gate ->
                    gate.level == level && gate.opening.inflate(1.5).intersects(opening))) continue;

                AdventureNpc npc = AdventureNpc.TYPE.get().create(level);
                PortalVisual visual = AdventureNpc.GATE.get().create(level);
                if (npc == null || visual == null) return false;
                npc.moveTo(Vec3.atBottomCenterOf(npcFeet));
                npc.setCustomName(Component.literal(appearance.npc()));
                npc.setCustomNameVisible(true);
                npc.look(appearance.look());
                npc.setSilent(true);
                npc.setInvulnerable(true);
                npc.addTag(NPC_TAG);
                visual.setPos(center.x, center.y, center.z);
                visual.configure(appearance.style, xAxis);
                if (!level.addFreshEntity(npc)) return false;
                if (!level.addFreshEntity(visual)) {
                    npc.discard();
                    return false;
                }
                Entrance entrance = new Entrance(level, center, opening, xAxis, npc, visual, appearance, available, onEntry);
                entrance.refreshOccupants();
                entrances.add(entrance);
                level.playSound(null, feet, appearance.sound(), SoundSource.BLOCKS, .8f, .9f);
                summoner.displayClientMessage(Component.literal("Walk into the gate when it opens"), true);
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
            gate.discard();
            return true;
        });
    }

    void close() {
        entrances.forEach(Entrance::discard);
        entrances.clear();
    }

    private static final class Entrance {
        final ServerLevel level;
        final Vec3 center;
        final AABB opening;
        final boolean xAxis;
        final AdventureNpc npc;
        final PortalVisual visual;
        final Presentation appearance;
        final BooleanSupplier available;
        final Predicate<ServerPlayer> onEntry;
        final Set<UUID> occupants = new HashSet<>();
        final Set<UUID> joined = new HashSet<>();
        int age;
        int ending = -1;

        Entrance(ServerLevel level, Vec3 center, AABB opening, boolean xAxis, AdventureNpc npc, PortalVisual visual,
                 Presentation appearance, BooleanSupplier available, Predicate<ServerPlayer> onEntry) {
            this.level = level;
            this.center = center;
            this.opening = opening;
            this.xAxis = xAxis;
            this.npc = npc;
            this.visual = visual;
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

        void discard() {
            npc.discard();
            visual.discard();
        }

        boolean tick() {
            age++;
            if (ending >= 0) return age - ending < 18 && !visual.isRemoved();
            if (visual.isRemoved()) return false;
            if (age >= appearance.duration() || npc.isRemoved() || !available.getAsBoolean()) {
                ending = age;
                visual.close();
                if (!npc.isRemoved()) level.playSound(null, BlockPos.containing(center), appearance.sound(), SoundSource.BLOCKS, .5f, .55f);
                return true;
            }
            refreshOccupants();
            if (age % 5 == 0) {
                double scale = Math.min(1, age / 40d) * appearance.style.size();
                for (int i = 0; i < 6; i++) {
                    double angle = i * Math.TAU / 6 + age * .048;
                    double width = Math.cos(angle) * .92 * scale;
                    level.sendParticles(appearance.particle(), center.x + (xAxis ? 0 : width),
                        center.y + 1.17 * appearance.style.size() + Math.sin(angle) * 1.15 * scale,
                        center.z + (xAxis ? width : 0), 1, .04, .05, .04, 0);
                }
            }
            return true;
        }
    }
}
