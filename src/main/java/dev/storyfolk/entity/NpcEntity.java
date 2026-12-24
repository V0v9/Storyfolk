package dev.storyfolk.entity;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import dev.storyfolk.Json;
import dev.storyfolk.ModRegistry;
import dev.storyfolk.core.NpcProfile;
import dev.storyfolk.item.NpcWandItem;
import dev.storyfolk.core.Faction;
import dev.storyfolk.server.ContentManager;
import dev.storyfolk.server.StoryData;
import net.minecraft.world.item.BowItem;
import dev.storyfolk.server.StoryService;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.SkullBlockEntity;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public class NpcEntity extends PathfinderMob {
    private static final EntityDataAccessor<String> SKIN =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> SKIN_TEXTURE =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> SLIM =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> TITLE =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> SPEECH =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);

    private static final EntityDataAccessor<Float> SCALE =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.FLOAT);

    private static final EntityDataAccessor<String> ANIMATION =
            SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);

    private NpcProfile profile = new NpcProfile();
    private int lastSwing;
    private boolean wasFighting;
    private Player talkPartner;
    private int talkTicks;
    private int speechTicks;
    private int speechDelay = 200;

    public NpcEntity(EntityType<? extends NpcEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        if (getNavigation() instanceof GroundPathNavigation navigation) {
            navigation.setCanOpenDoors(true);
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            setDropChance(slot, 0.0F);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.ATTACK_DAMAGE, 3.0D)
                .add(Attributes.FOLLOW_RANGE, 48.0D);
    }

    public static NpcEntity spawn(ServerLevel level, BlockPos pos, float yaw, NpcProfile profile) {
        NpcEntity npc = ModRegistry.NPC.get().create(level);
        if (npc == null) return null;
        npc.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, yaw, 0.0F);
        // без цього тіло й голова дивляться на південь, доки NPC сам не озирнеться
        npc.setYHeadRot(yaw);
        npc.setYBodyRot(yaw);
        profile.home = new int[] {pos.getX(), pos.getY(), pos.getZ()};
        npc.setProfile(profile);
        level.addFreshEntity(npc);
        return npc;
    }

    // Увага: registerGoals викликається з конструктора Mob, коли profile ще null,
    // тому profile читається лише всередині методів, які виконуються пізніше.
    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this) {
            @Override
            public boolean canUse() {
                return profile.swim && super.canUse();
            }
        });
        goalSelector.addGoal(1, new OpenDoorGoal(this, true) {
            @Override
            public boolean canUse() {
                return profile.openDoors && super.canUse();
            }
        });
        goalSelector.addGoal(1, new PanicGoal(this, 1.5D) {
            @Override
            public boolean canUse() {
                return "FLEE".equals(profile.onAttack) && super.canUse();
            }
        });
        goalSelector.addGoal(2, new NpcBowGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2D, true) {
            @Override
            public boolean canUse() {
                return !hasBow() && !"FLEE".equals(profile.onAttack) && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !hasBow() && super.canContinueToUse();
            }

            @Override
            protected double getAttackReachSqr(LivingEntity target) {
                double reach = Math.sqrt(super.getAttackReachSqr(target)) + profile.meleeReach;
                return reach * reach;
            }

            @Override
            protected void checkAndPerformAttack(LivingEntity target, double distance) {
                if (distance > getAttackReachSqr(target) || tickCount - lastSwing < profile.meleeDelay) return;
                lastSwing = tickCount;
                swing(InteractionHand.MAIN_HAND);
                doHurtTarget(target);
            }
        });
        goalSelector.addGoal(3, new NpcRoutineGoal(this));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F) {
            @Override
            public boolean canUse() {
                return profile.lookAtPlayers && super.canUse();
            }
        });
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));

        targetSelector.addGoal(1, new NpcGuardGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                return "FIGHT".equals(profile.onAttack) && super.canUse();
            }
        });
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, false, null) {
            @Override
            public boolean canUse() {
                return profile.fightsMonsters && super.canUse();
            }
        });
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, NpcEntity.class, 10, true, false,
                target -> target instanceof NpcEntity other && isEnemy(other)));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                target -> target instanceof ServerPlayer player && StoryService.isHostile(player, profile.faction)));
    }

    public boolean hasBow() {
        return getMainHandItem().getItem() instanceof BowItem;
    }

    private boolean isEnemy(NpcEntity other) {
        Faction own = ContentManager.factions().get(profile.faction);
        return own != null && own.enemies != null && own.enemies.contains(other.profile.faction);
    }

    @Override
    public float getScale() {
        return entityData.get(SCALE);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SCALE.equals(key)) refreshDimensions();
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel server && profile.respawnSeconds > 0 && !isRemoved() && !dead) {
            StoryData.get(server.getServer()).scheduleRespawn(server, profile);
        }
        String last = level().isClientSide || dead ? "" : randomLine(profile.deathLines);
        if (!last.isEmpty()) {
            for (Player player : level().players()) {
                if (player.distanceToSqr(this) < 256.0D) {
                    player.sendSystemMessage(Component.literal(profile.name + ": " + last));
                }
            }
        }
        super.die(source);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(SKIN, "");
        entityData.define(SKIN_TEXTURE, "");
        entityData.define(SLIM, false);
        entityData.define(TITLE, "");
        entityData.define(SPEECH, "");
        entityData.define(SCALE, 1.0F);
        entityData.define(ANIMATION, "NONE");
    }

    public NpcProfile profile() {
        return profile;
    }

    public void setProfile(NpcProfile next) {
        profile = next.sanitize();
        boolean skinChanged = !profile.skin.equals(entityData.get(SKIN));
        applyProfile();
        applyEquipment();
        setHealth(getMaxHealth());
        if (skinChanged || entityData.get(SKIN_TEXTURE).isEmpty()) loadSkin();
    }

    private void applyProfile() {
        setCustomName(Component.literal(profile.name));
        setCustomNameVisible(profile.showName);
        setGlowingTag(profile.glowing);
        setInvisible(profile.invisible);
        setBase(Attributes.FOLLOW_RANGE, profile.aggroRange);
        setBase(Attributes.ATTACK_KNOCKBACK, profile.knockback);
        setBase(Attributes.KNOCKBACK_RESISTANCE, profile.knockbackResist / 100.0D);
        xpReward = profile.xp;
        if (getNavigation() instanceof GroundPathNavigation navigation) navigation.setCanOpenDoors(profile.openDoors);
        entityData.set(ANIMATION, profile.animation);
        if (!isSleeping()) setPose("SNEAK".equals(profile.animation) ? Pose.CROUCHING : Pose.STANDING);
        setBase(Attributes.MAX_HEALTH, profile.health);
        setBase(Attributes.ATTACK_DAMAGE, profile.damage);
        setBase(Attributes.MOVEMENT_SPEED, profile.speed);
        entityData.set(TITLE, profile.title);
        entityData.set(SLIM, profile.slim);
        entityData.set(SCALE, (float) profile.scale);
        refreshDimensions();
    }

    private void setBase(Attribute attribute, double value) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    private void loadSkin() {
        String skin = profile.skin;
        entityData.set(SKIN, skin);
        entityData.set(SKIN_TEXTURE, "");
        if (level().isClientSide || !skin.matches("[A-Za-z0-9_]{3,16}")) return;
        SkullBlockEntity.updateGameprofile(new GameProfile((UUID) null, skin), filled -> {
            for (Property property : filled.getProperties().get("textures")) {
                if (skin.equals(profile.skin)) entityData.set(SKIN_TEXTURE, property.getValue());
                break;
            }
        });
    }

    public String skin() {
        return entityData.get(SKIN);
    }

    public String skinTexture() {
        return entityData.get(SKIN_TEXTURE);
    }

    public boolean slim() {
        return entityData.get(SLIM);
    }

    public String title() {
        return entityData.get(TITLE);
    }

    public String speech() {
        return entityData.get(SPEECH);
    }

    public void startTalking(Player player) {
        talkPartner = player;
        talkTicks = 600;
    }

    public void stopTalking() {
        talkTicks = 0;
    }

    public boolean isTalking() {
        return talkTicks > 0;
    }

    public void say(String line) {
        entityData.set(SPEECH, line);
        speechTicks = 80;
    }

    public void sayRandom() {
        sayFrom(profile.barks);
    }

    public void sayFrom(String lines) {
        String line = randomLine(lines);
        if (!line.isEmpty()) say(line);
    }

    private String randomLine(String lines) {
        if (lines.isEmpty()) return "";
        String[] parts = lines.split("\\|");
        return parts.length == 0 ? "" : parts[random.nextInt(parts.length)].strip();
    }

    private void healNearby() {
        for (LivingEntity other : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(6.0D),
                e -> e != this && e.isAlive() && (e instanceof Player || e instanceof NpcEntity))) {
            if (other != getTarget() && other.getHealth() < other.getMaxHealth()) other.heal(2.0F);
        }
    }

    public String animation() {
        return entityData.get(ANIMATION);
    }

    // ---------- інвентар ----------

    public static ItemStack parseStack(String snbt) {
        if (snbt == null || snbt.isEmpty()) return ItemStack.EMPTY;
        try {
            return ItemStack.of(TagParser.parseTag(snbt));
        } catch (CommandSyntaxException e) {
            return ItemStack.EMPTY;
        }
    }

    private static String writeStack(ItemStack stack) {
        return stack.isEmpty() ? "" : stack.save(new CompoundTag()).toString();
    }

    private void applyEquipment() {
        EquipmentSlot[] slots = EquipmentSlot.values();
        for (int i = 0; i < Math.min(slots.length, profile.equipment.size()); i++) {
            setItemSlot(slots[i], parseStack(profile.equipment.get(i)));
        }
    }

    private void rememberEquipment() {
        profile.equipment.clear();
        for (EquipmentSlot slot : EquipmentSlot.values()) profile.equipment.add(writeStack(getItemBySlot(slot)));
    }

    public void setEquipment(EquipmentSlot slot, ItemStack stack) {
        setItemSlot(slot, stack.copy());
        rememberEquipment();
    }

    public ItemStack drop(int index) {
        return index < profile.drops.size() ? parseStack(profile.drops.get(index)) : ItemStack.EMPTY;
    }

    public int dropChance(int index) {
        return index < profile.dropChances.size() ? profile.dropChances.get(index) : 100;
    }

    public void setDrop(int index, ItemStack stack) {
        while (profile.drops.size() <= index) profile.drops.add("");
        profile.drops.set(index, writeStack(stack));
    }

    public void setDropChance(int index, int chance) {
        while (profile.dropChances.size() <= index) profile.dropChances.add(100);
        profile.dropChances.set(index, chance);
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean byPlayer) {
        super.dropCustomDeathLoot(source, looting, byPlayer);
        for (int i = 0; i < NpcProfile.DROP_SLOTS; i++) {
            ItemStack stack = drop(i);
            if (!stack.isEmpty() && random.nextInt(100) < dropChance(i)) spawnAtLocation(stack);
        }
    }

    @Override
    public boolean killedEntity(ServerLevel level, LivingEntity victim) {
        sayFrom(profile.killLines);
        return super.killedEntity(level, victim);
    }

    @Override
    public boolean fireImmune() {
        return (profile != null && profile.fireImmune) || super.fireImmune();
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return !profile.potionImmune && super.canBeAffected(effect);
    }

    /** Броня гравця та предмет із лівої руки (як зброя). */
    public void copyEquipment(Player player) {
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            setItemSlot(slot, player.getItemBySlot(slot).copy());
        }
        setItemSlot(EquipmentSlot.MAINHAND, player.getOffhandItem().copy());
        rememberEquipment();
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (level().isClientSide) return;
        if (talkTicks > 0) tickTalking();
        if (isSleeping() && (getTarget() != null || talkTicks > 0 || !"SCHEDULE".equals(profile.behavior))) stopSleeping();
        if (tickCount % 20 == 0 && isAlive() && getHealth() < getMaxHealth()) {
            double amount = getTarget() == null ? profile.regen : profile.combatRegen;
            if (amount > 0) heal((float) amount);
        }
        if (tickCount % 60 == 0 && "HEALER".equals(profile.job)) healNearby();
        boolean fighting = getTarget() != null;
        if (fighting && !wasFighting) sayFrom(profile.attackLines);
        wasFighting = fighting;
        if (speechTicks > 0 && --speechTicks == 0) entityData.set(SPEECH, "");
        if (!fighting && !profile.barks.isEmpty() && --speechDelay <= 0) {
            speechDelay = 300 + random.nextInt(400);
            if (level().getNearestPlayer(this, 10.0D) != null) sayRandom();
        }
    }

    private void tickTalking() {
        talkTicks--;
        if (talkPartner == null || !talkPartner.isAlive() || talkPartner.distanceToSqr(this) > 64.0D) {
            talkTicks = 0;
            return;
        }
        getNavigation().stop();
        getLookControl().setLookAt(talkPartner, 30.0F, 30.0F);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            if (stack.getItem() instanceof NpcWandItem wand) {
                wand.useOnNpc(serverPlayer, stack, this);
            } else {
                sayFrom(profile.interactLines);
                StoryService.interact(serverPlayer, this);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (profile.invulnerable && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (profile.fireImmune && source.is(DamageTypeTags.IS_FIRE)) return false;
        if (profile.fallImmune && source.is(DamageTypeTags.IS_FALL)) return false;
        if (profile.drownImmune && source.is(DamageTypeTags.IS_DROWNING)) return false;
        double resist = 0;
        if (source.is(DamageTypeTags.IS_PROJECTILE)) resist = profile.arrowResist;
        else if (source.is(DamageTypeTags.IS_EXPLOSION)) resist = profile.explosionResist;
        else if (source.getDirectEntity() instanceof LivingEntity) resist = profile.meleeResist;
        if (resist >= 100) return false;
        return super.hurt(source, (float) (amount * (1.0D - resist / 100.0D)));
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return !profile.invulnerable && super.canBeSeenAsEnemy();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByteArray("StoryFolkProfile", Json.GSON.toJson(profile).getBytes(StandardCharsets.UTF_8));
        tag.putString("StoryFolkSkin", entityData.get(SKIN_TEXTURE));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (!tag.contains("StoryFolkProfile")) return;
        String json = new String(tag.getByteArray("StoryFolkProfile"), StandardCharsets.UTF_8);
        NpcProfile loaded = Json.GSON.fromJson(json, NpcProfile.class);
        if (loaded == null) return;
        profile = loaded.sanitize();
        applyProfile();
        String texture = tag.getString("StoryFolkSkin");
        if (texture.isEmpty()) {
            loadSkin();
        } else {
            entityData.set(SKIN, profile.skin);
            entityData.set(SKIN_TEXTURE, texture);
        }
    }
}
