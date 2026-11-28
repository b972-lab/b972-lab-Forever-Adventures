package dev.foreveradventures;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import static dev.foreveradventures.AdventureCatalog.inside;
import static dev.foreveradventures.AdventureCatalog.require;

/** Logical residents materialize in loaded regions. The session journal owns their location. */
final class AdventureResidents {
    static final String VIRTUAL = "fa_virtual_resident";

    record Routine(List<Stop> stops, double speed, int activation, Boolean loop, String indicator, Float indicatorHeight) {}
    record Stop(AdventureCatalog.Point at, int waitTicks, Float facing, String pose, String clip, String item,
                Integer after, Integer before, Integer dayFrom, Integer dayTo) {
        boolean available(int objective, int day) {
            boolean time = dayFrom == null || (dayFrom <= dayTo
                ? day >= dayFrom && day < dayTo : day >= dayFrom || day < dayTo);
            return time && (after == null || objective >= after) && (before == null || objective < before);
        }
    }
    record Snapshot(double x, double y, double z, int next, long resume) {
        boolean valid() {
            return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && x >= 0 && x < 448 && y >= 0 && y < 80 && z >= 0 && z < 448
                && next >= 0 && next <= 12 && resume >= 0;
        }
    }
    static final class Activity {
        long retry;
        long resume;
        int next;
    }

    static void validate(Scenario.Actor actor, AdventureCatalog.Point size, int objectives) throws IOException {
        Routine routine = actor.routine();
        if (routine == null) return;
        require(!actor.companion() && routine.stops != null && !routine.stops.isEmpty() && routine.stops.size() <= 12
            && routine.speed >= .35 && routine.speed <= 1.25 && routine.activation >= 16 && routine.activation <= 56
            && (routine.indicator == null || List.of("story", "optional", "shop", "none").contains(routine.indicator))
            && (routine.indicatorHeight == null || routine.indicatorHeight >= 0 && routine.indicatorHeight <= 1.5),
            "Invalid resident routine " + actor.id());
        for (Stop stop : routine.stops) {
            require(stop != null && inside(stop.at, size) && actor.at().offset(BlockPos.ZERO).distSqr(stop.at.offset(BlockPos.ZERO)) <= 24 * 24
                && stop.waitTicks >= 10 && stop.waitTicks <= 600
                && (stop.facing == null || Math.abs(stop.facing) <= 360)
                && (stop.pose == null || AdventureNpc.presentationPose(stop.pose) >= 0)
                && (stop.clip == null || Scenario.key(stop.clip))
                && (stop.after == null || stop.after >= 1 && stop.after <= objectives)
                && (stop.before == null || stop.before >= 1 && stop.before <= objectives + 1)
                && (stop.after == null || stop.before == null || stop.after < stop.before)
                && validHours(stop), "Invalid resident stop " + actor.id());
            if (stop.item != null) {
                var id = ResourceLocation.tryParse(stop.item);
                require(id != null && !BuiltInRegistries.ITEM.get(id).equals(Items.AIR), "Unknown activity item " + stop.item);
            }
        }
    }

    private static boolean validHours(Stop stop) {
        return stop.dayFrom == null && stop.dayTo == null || stop.dayFrom != null && stop.dayTo != null
            && stop.dayFrom >= 0 && stop.dayFrom < 24000 && stop.dayTo >= 0 && stop.dayTo < 24000
            && !stop.dayFrom.equals(stop.dayTo);
    }

    static UUID identity(int slot, String id) {
        return UUID.nameUUIDFromBytes(("forever_adventures:resident:" + slot + ":" + id).getBytes(StandardCharsets.UTF_8));
    }

    static int indicator(Scenario.Actor actor, boolean important, boolean previouslyUsed) {
        String mode = actor.routine().indicator;
        if ("none".equals(mode)) return 0;
        if (important) return 1;
        if ((mode == null || "shop".equals(mode)) && actor.shop() != null) return 3;
        return !previouslyUsed && "optional".equals(mode) ? 2 : 0;
    }

    private static Vec3 point(AdventureCatalog.Point at, BlockPos origin) {
        return Vec3.atBottomCenterOf(at.offset(origin));
    }

    static Vec3 location(Scenario.Actor definition, Snapshot save, BlockPos origin) {
        Vec3 home = point(definition.at(), origin);
        if (save == null || !save.valid()) return home;
        Vec3 remembered = new Vec3(save.x + origin.getX(), save.y + origin.getY(), save.z + origin.getZ());
        return home.distanceToSqr(remembered) <= 26 * 26 ? remembered : home;
    }

    static void tick(AdventurePlay.Scene scene, Scenario.Actor definition, AdventureNpc npc, Activity activity,
                     boolean attending, boolean speaking) {
        if (speaking || npc.cinematicBusy()) return;
        var home = point(definition.at(), scene.origin());
        var now = scene.level().getGameTime();
        var routine = definition.routine();
        if (!scene.inside(npc) || npc.distanceToSqr(home) > 27 * 27 || npc.getY() < home.y - 6) {
            npc.getNavigation().stop();
            if (scene.unobserved(npc) && clear(scene, npc, home)) {
                npc.teleportTo(home.x, home.y, home.z);
                npc.setDeltaMovement(Vec3.ZERO);
            }
            return;
        }
        if (attending) {
            if (now >= activity.retry && npc.distanceToSqr(home) > 2.25) {
                activity.retry = now + 25;
                navigate(scene, npc, home, routine.speed, home);
            }
            return;
        }
        if (now < activity.resume || now < activity.retry) return;
        int day = (int) Math.floorMod(scene.level().getDayTime(), 24000);
        var stops = routine.stops;
        for (int i = 0; i < stops.size(); i++) {
            int index = (activity.next + i) % stops.size();
            Stop stop = stops.get(index);
            if (!stop.available(scene.session().objective + 1, day)) continue;
            Vec3 destination = point(stop.at, scene.origin());
            if (npc.distanceToSqr(destination) <= 1.44) {
                npc.getNavigation().stop();
                if (stop.facing != null) npc.face(stop.facing);
                npc.combatPose(stop.pose == null ? AdventureCombat.IDLE : AdventureNpc.presentationPose(stop.pose));
                if (stop.clip != null) npc.animate(stop.clip, stop.waitTicks);
                npc.setItemSlot(EquipmentSlot.MAINHAND, stop.item == null ? ItemStack.EMPTY
                    : new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(stop.item))));
                activity.resume = now + stop.waitTicks;
                activity.next = Boolean.FALSE.equals(routine.loop) ? Math.min(index + 1, stops.size() - 1)
                    : (index + 1) % stops.size();
            } else {
                activity.retry = now + 25;
                npc.combatPose(AdventureCombat.IDLE);
                if (!navigate(scene, npc, destination, routine.speed, home)) {
                    activity.next = (index + 1) % stops.size();
                }
            }
            return;
        }
        activity.retry = now + 40;
    }

    static boolean clear(AdventurePlay.Scene scene, AdventureNpc npc, Vec3 target) {
        var pos = BlockPos.containing(target);
        return scene.level().hasChunkAt(pos) && scene.level().getFluidState(pos).isEmpty()
            && scene.level().loadedAndEntityCanStandOn(pos.below(), npc)
            && scene.level().noCollision(npc, npc.getBoundingBox().move(target.subtract(npc.position())));
    }

    private static boolean navigate(AdventurePlay.Scene scene, AdventureNpc npc, Vec3 target, double speed, Vec3 home) {
        if (!clear(scene, npc, target)) return false;
        var path = npc.getNavigation().createPath(BlockPos.containing(target), 0);
        if (path == null || !path.canReach()) return false;
        for (int i = 0; i < path.getNodeCount(); i++) {
            var node = path.getNode(i);
            var pos = new BlockPos(node.x, node.y, node.z);
            if (!scene.level().hasChunkAt(pos) || !scene.level().getFluidState(pos).isEmpty()
                || home.distanceToSqr(Vec3.atBottomCenterOf(pos)) > 26 * 26 || pos.getY() < home.y - 5) return false;
        }
        return npc.getNavigation().moveTo(path, speed);
    }
}
