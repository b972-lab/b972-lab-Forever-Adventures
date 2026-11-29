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
    static final int BOSS_SIT = 7, BOSS_IMPACT = 8, BOSS_LUNGE = 9, BOSS_RECOVERY = 10;
    static final int KNEEL = 11, TALK = 12;
    static boolean validLook(String value) { return Scenario.key(value); }

    static int presentationPose(String name) {
        return switch (name == null ? "" : name) {
            case "idle", "stand" -> AdventureCombat.IDLE;
            case "seated" -> BOSS_SIT;
            case "kneel" -> KNEEL;
            case "speak" -> TALK;
            case "cast" -> AdventureCombat.CAST;
            case "guard" -> AdventureCombat.GUARD;
            case "signal" -> AdventureCombat.SIGNAL;
            default -> -1;
        };
    }
    static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, ForeverAdventures.ID);
    static final DeferredHolder<EntityType<?>, EntityType<AdventureNpc>> TYPE = TYPES.register("actor",
        () -> EntityType.Builder.of(AdventureNpc::new, MobCategory.MISC).sized(.6f, 1.85f)
            .clientTrackingRange(8).noSummon().build(ForeverAdventures.id("actor").toString()));
    static final DeferredHolder<EntityType<?>, EntityType<AdventureBolt>> BOLT = TYPES.register("combat_bolt",
        () -> EntityType.Builder.<AdventureBolt>of(AdventureBolt::new, MobCategory.MISC).sized(.3f, .3f)
            .clientTrackingRange(6).updateInterval(2).noSummon().build(ForeverAdventures.id("combat_bolt").toString()));
    static final DeferredHolder<EntityType<?>, EntityType<PortalVisual>> GATE = TYPES.register("dimensional_gate",
        () -> EntityType.Builder.<PortalVisual>of(PortalVisual::new, MobCategory.MISC).sized(2.8f, 3.3f)
            .clientTrackingRange(8).updateInterval(10).noSummon().noSave().build(ForeverAdventures.id("dimensional_gate").toString()));
    private static final EntityDataAccessor<String> LOOK = SynchedEntityData.defineId(AdventureNpc.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> COMBAT_POSE = SynchedEntityData.defineId(AdventureNpc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COMBAT_STYLE = SynchedEntityData.defineId(AdventureNpc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> COMBATANT = SynchedEntityData.defineId(AdventureNpc.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> ANIMATION = SynchedEntityData.defineId(AdventureNpc.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ANIMATION_START = SynchedEntityData.defineId(AdventureNpc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ANIMATION_LENGTH = SynchedEntityData.defineId(AdventureNpc.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Integer> INTEREST = SynchedEntityData.defineId(AdventureNpc.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> INTEREST_HEIGHT = SynchedEntityData.defineId(AdventureNpc.class, EntityDataSerializers.FLOAT);
    private long scriptedUntil;
    private boolean hostile;
    private boolean scriptedBoss;
    private AdventureCombat combat;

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
        entityData.set(COMBATANT, true);
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1, true));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true,
            target -> target instanceof ServerPlayer player && AdventurePlay.slot(this) > 0
                && inSameSession(player)));
        if (getMainHandItem().isEmpty()) setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
    }

    void armScriptedBoss() {
        scriptedBoss = true;
        entityData.set(COMBATANT, true);
        if (getMainHandItem().isEmpty()) setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
    }

    boolean scriptedBoss() { return scriptedBoss; }

    @Override
    public boolean isPushable() {
        return !getTags().contains(AdventureResidents.VIRTUAL) && super.isPushable();
    }

    private boolean inSameSession(ServerPlayer player) {
        var service = AdventureEvents.sessions(player.getServer());
        var current = service == null ? null : service.current(player);
        return current != null && current.slot == AdventurePlay.slot(this);
    }

    AdventureCombat combat() { return combat; }

    void combat(AdventureCombat next) {
        if (combat != null) goalSelector.removeGoal(combat);
        combat = next;
        entityData.set(COMBATANT, true);
        goalSelector.addGoal(1, next);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(LOOK, "knight");
        data.define(COMBAT_POSE, 0);
        data.define(COMBAT_STYLE, 0);
        data.define(COMBATANT, false);
        data.define(ANIMATION, "");
        data.define(ANIMATION_START, 0);
        data.define(ANIMATION_LENGTH, 1);
        data.define(INTEREST, 0);
        data.define(INTEREST_HEIGHT, .45f);
    }

    String look() { return entityData.get(LOOK); }

    void look(String value) {
        entityData.set(LOOK, validLook(value) ? value : "knight");
    }

    int combatPose() { return entityData.get(COMBAT_POSE); }
    boolean combatant() { return entityData.get(COMBATANT); }
    void combatPose(int pose) { entityData.set(COMBAT_POSE, pose); }
    int combatStyle() { return entityData.get(COMBAT_STYLE); }
    void combatStyle(int style) { entityData.set(COMBAT_STYLE, style); }

    void animate(String clip, int ticks) {
        entityData.set(ANIMATION_START, (int) level().getGameTime());
        entityData.set(ANIMATION_LENGTH, Math.max(1, ticks));
        entityData.set(ANIMATION, clip);
    }

    int interest() { return entityData.get(INTEREST); }
    float interestHeight() { return entityData.get(INTEREST_HEIGHT); }
    void interest(int value, Float height) {
        entityData.set(INTEREST, value);
        entityData.set(INTEREST_HEIGHT, height == null ? .45f : height);
    }
    void face(float yaw) {
        setYRot(yaw);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
    }
    void holdForCinematic(int ticks) { scriptedUntil = level().getGameTime() + ticks; }
    boolean cinematicBusy() { return level().getGameTime() < scriptedUntil; }

    String animation() { return entityData.get(ANIMATION); }

    float animationProgress(float partial) {
        int elapsed = (int) level().getGameTime() - entityData.get(ANIMATION_START);
        return Math.clamp((elapsed + partial) / entityData.get(ANIMATION_LENGTH), 0f, 1f);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("AdventureLook", look());
        tag.putBoolean("AdventureHostile", hostile);
        tag.putBoolean("AdventureScriptedBoss", scriptedBoss);
        tag.putInt("AdventureCombatStyle", combatStyle());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        look(tag.getString("AdventureLook"));
        combatStyle(Math.clamp(tag.getInt("AdventureCombatStyle"), 0, 2));
        if (tag.getBoolean("AdventureScriptedBoss")) {
            armScriptedBoss();
            setNoGravity(false);
        }
        else if (tag.getBoolean("AdventureHostile")) armAsBoss();
    }
}
