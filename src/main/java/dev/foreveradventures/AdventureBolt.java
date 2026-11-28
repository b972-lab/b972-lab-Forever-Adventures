package dev.foreveradventures;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

final class AdventureBolt extends ThrowableItemProjectile {
    private float damage;

    AdventureBolt(EntityType<? extends AdventureBolt> type, Level level) {
        super(type, level);
    }

    void damage(float value) { damage = value; }

    @Override
    protected Item getDefaultItem() { return Items.FIRE_CHARGE; }

    @Override
    protected double getDefaultGravity() { return 0; }

    @Override
    protected boolean canHitEntity(net.minecraft.world.entity.Entity entity) {
        return super.canHitEntity(entity) && ownerAllows(entity);
    }

    private boolean ownerAllows(net.minecraft.world.entity.Entity entity) {
        return getOwner() instanceof AdventureNpc npc && npc.combat() != null && npc.combat().allows(entity);
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel server && !isRemoved()) {
            server.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 2, .10, .10, .10, .008);
            if (tickCount > 70 || !(getOwner() instanceof AdventureNpc npc) || !npc.isAlive()) discard();
        }
    }

    @Override
    protected void onHit(HitResult hit) {
        if (!(level() instanceof ServerLevel server)) return;
        if (hit instanceof EntityHitResult entityHit && ownerAllows(entityHit.getEntity())) {
            entityHit.getEntity().hurt(damageSources().indirectMagic(this, getOwner()), damage);
        }
        server.sendParticles(ParticleTypes.WITCH, getX(), getY(), getZ(), 12, .24, .24, .24, .05);
        discard();
    }
}
