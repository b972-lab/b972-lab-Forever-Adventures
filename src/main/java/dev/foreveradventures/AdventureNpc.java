package dev.foreveradventures;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class AdventureNpc extends PathfinderMob {
    static boolean validLook(String value) { return Scenario.key(value); }
    static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, ForeverAdventures.ID);
    static final DeferredHolder<EntityType<?>, EntityType<AdventureNpc>> TYPE = TYPES.register("actor",
        () -> EntityType.Builder.of(AdventureNpc::new, MobCategory.MISC).sized(.6f, 1.85f)
            .clientTrackingRange(8).noSummon().build(ForeverAdventures.id("actor").toString()));
    private static final EntityDataAccessor<String> LOOK = SynchedEntityData.defineId(AdventureNpc.class, EntityDataSerializers.STRING);

    private boolean hostile;

    private AdventureNpc(EntityType<? extends AdventureNpc> type, Level level) {
        super(type, level);
    }

    static void attributes(EntityAttributeCreationEvent event) {
        event.put(TYPE.get(), createMobAttributes().add(Attributes.MOVEMENT_SPEED, .29)
            .add(Attributes.MAX_HEALTH, 24).add(Attributes.FOLLOW_RANGE, 28).add(Attributes.ATTACK_DAMAGE, 4).build());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));
    }

    void armAsBoss() {
        if (hostile) return;
        hostile = true;
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1, true));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true,
            target -> target instanceof ServerPlayer player && AdventurePlay.slot(this) > 0
                && inSameSession(player)));
        if (getMainHandItem().isEmpty()) setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
    }

    private boolean inSameSession(ServerPlayer player) {
        var service = AdventureEvents.sessions(player.getServer());
        var current = service == null ? null : service.current(player);
        return current != null && current.slot == AdventurePlay.slot(this);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LOOK, "knight");
    }

    String look() { return entityData.get(LOOK); }

    void look(String value) {
        entityData.set(LOOK, validLook(value) ? value : "knight");
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("AdventureLook", look());
        tag.putBoolean("AdventureHostile", hostile);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        look(tag.getString("AdventureLook"));
        if (tag.getBoolean("AdventureHostile")) armAsBoss();
    }
}
