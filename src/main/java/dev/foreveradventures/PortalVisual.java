package dev.foreveradventures;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

final class PortalVisual extends Entity {
    private static final EntityDataAccessor<Integer> THEME = SynchedEntityData.defineId(PortalVisual.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(PortalVisual.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SCALE = SynchedEntityData.defineId(PortalVisual.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(PortalVisual.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> AXIS = SynchedEntityData.defineId(PortalVisual.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> OPEN = SynchedEntityData.defineId(PortalVisual.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> CLOSE = SynchedEntityData.defineId(PortalVisual.class, EntityDataSerializers.LONG);

    PortalVisual(EntityType<? extends PortalVisual> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(THEME, 0);
        data.define(COLOR, 0xaa80ff);
        data.define(SCALE, 1f);
        data.define(SPEED, 1f);
        data.define(AXIS, false);
        data.define(OPEN, 0L);
        data.define(CLOSE, -1L);
    }

    void configure(Portals.Style style, boolean xAxis) {
        entityData.set(THEME, style.themeIndex());
        entityData.set(COLOR, style.tint());
        entityData.set(SCALE, style.size());
        entityData.set(SPEED, style.rate());
        entityData.set(AXIS, xAxis);
        entityData.set(OPEN, level().getGameTime());
    }

    void close() { entityData.set(CLOSE, level().getGameTime()); }
    int theme() { return entityData.get(THEME); }
    int color() { return entityData.get(COLOR); }
    float scale() { return entityData.get(SCALE); }
    float speed() { return entityData.get(SPEED); }
    boolean xAxis() { return entityData.get(AXIS); }

    float openness(float partial) {
        double age = level().getGameTime() + partial - entityData.get(OPEN);
        long closing = entityData.get(CLOSE);
        double fraction = closing < 0 ? age / 40 : 1 - (level().getGameTime() + partial - closing) / 18;
        float t = (float) Math.clamp(fraction, 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
