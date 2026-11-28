package dev.foreveradventures;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

/** Changes the visible structure and its server collision in the same write. */
final class AdventureTransformation {
    private final List<Cell> remaining;
    private final int start;
    private final int duration;
    private final int total;
    private record Cell(Scenario.Decoration edit, int index) {}

    AdventureTransformation(List<Scenario.Decoration> edits, AdventureCatalog.Point center, int start, int duration) {
        this.start = start;
        this.duration = duration;
        var order = new ArrayList<>(edits);
        order.sort(Comparator.comparingDouble(edit -> distance(edit.at(), center)));
        this.remaining = new ArrayList<>();
        for (int i = 0; i < order.size(); i++) this.remaining.add(new Cell(order.get(i), i));
        this.total = order.size();
    }

    static double distance(AdventureCatalog.Point p, AdventureCatalog.Point center) {
        return Math.hypot(p.x() - center.x(), p.z() - center.z()) + Math.max(0, p.y() - center.y()) * .6;
    }

    boolean update(AdventurePlay.Scene scene, int tick) {
        int age = tick - start;
        if (age < 0) return false;
        int ready = age >= duration ? total : Math.min(total, 1 + age * total / Math.max(1, duration));
        int applied = 0;
        int budget = duration == 0 ? total : 12;
        var cursor = remaining.iterator();
        while (cursor.hasNext() && applied < budget) {
            var entry = cursor.next();
            if (entry.index >= ready) break;
            var edit = entry.edit;
            var pos = edit.at().offset(scene.origin());
            if (!scene.level().hasChunkAt(pos)) continue;
            var current = scene.level().getBlockState(pos);
            var next = BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(edit.block())).defaultBlockState();
            if (current == next || !scene.editable(pos, current)) {
                cursor.remove();
                continue;
            }
            if (current.isAir() && !next.isAir() && !scene.level().isUnobstructed(null, net.minecraft.world.phys.shapes.Shapes.create(new AABB(pos)))) continue;
            scene.editBlock(pos, next);
            if (duration > 0 && applied < 5) {
                scene.level().sendParticles(ParticleTypes.END_ROD, pos.getX() + .5, pos.getY() + 1.04,
                    pos.getZ() + .5, 4, .26, .12, .26, .045);
                var debris = next.isAir() ? current : next;
                scene.level().sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, debris),
                    pos.getX() + .5, pos.getY() + .9, pos.getZ() + .5, 5, .22, .18, .22, .11);
            }
            applied++;
            cursor.remove();
        }
        return remaining.isEmpty() || age > duration + 80;
    }
}
