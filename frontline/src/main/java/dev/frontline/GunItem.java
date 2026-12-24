package dev.frontline;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.network.PacketDistributor;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

public class GunItem extends Item {
    public record Stats(String sound, float damage, int delay, int magazine, int reloadTicks, double range,
                        double spread, int pellets, boolean auto, float recoil, float zoom) {
        /** Наскільки підняти модель, щоб приціл опинився по центру екрана. */
        public float aimHeight() {
            return zoom < 0.5F ? 0.25F : 0.29F;
        }
    }

    private static final Map<UUID, Long> LAST_SHOT = new HashMap<>();

    public final Stats stats;
    private final Supplier<Item> ammo;

    public GunItem(Properties properties, Stats stats, Supplier<Item> ammo) {
        super(properties);
        this.stats = stats;
        this.ammo = ammo;
    }

    public static int loaded(ItemStack stack) {
        return stack.getTag() == null ? 0 : stack.getTag().getInt("Ammo");
    }

    public static boolean reloading(ItemStack stack) {
        return stack.getTag() != null && stack.getTag().contains("ReloadEnd");
    }

    public static boolean has(ItemStack stack, String tag) {
        return stack.getTag() != null && stack.getTag().getBoolean(tag);
    }

    public int magazine(ItemStack stack) {
        return has(stack, "ExtendedMag") ? stats.magazine() + (stats.magazine() + 1) / 2 : stats.magazine();
    }

    public boolean automatic(ItemStack stack) {
        return stats.auto() && !has(stack, "Semi");
    }

    public void fire(ServerPlayer player, ItemStack stack, boolean aiming) {
        if (reloading(stack)) return;
        long now = player.level().getGameTime();
        Long last = LAST_SHOT.get(player.getUUID());
        // один тік запасу на нерівномірність мережі
        if (last != null && now >= last && now - last < Math.max(1, stats.delay() - 1)) return;
        if (loaded(stack) <= 0) {
            play(player, "empty", 1.0F);
            reload(player, stack);
            return;
        }
        LAST_SHOT.put(player.getUUID(), now);
        if (!player.isCreative()) stack.getOrCreateTag().putInt("Ammo", loaded(stack) - 1);
        double spread = stats.spread();
        if (aiming) spread *= 0.35D;
        else if (stats.zoom() < 0.5F) spread = 0.06D; // снайперська без прицілу неточна
        if (player.isShiftKeyDown()) spread *= 0.6D;
        if (player.isSprinting() || !player.onGround()) spread = spread * 2.0D + 0.02D;
        shoot(player, stack, spread);
    }

    /** Постріл від гравця або моба. */
    public void shoot(LivingEntity shooter, ItemStack stack, double spread) {
        if (!(shooter.level() instanceof ServerLevel level)) return;
        Map<LivingEntity, Float> hits = new HashMap<>();
        Set<LivingEntity> heads = new HashSet<>();
        for (int i = 0; i < stats.pellets(); i++) trace(level, shooter, spread, hits, heads);
        hits.forEach((target, damage) -> {
            target.invulnerableTime = 0;
            boolean hurt = target.hurt(shooter instanceof Player player
                    ? level.damageSources().playerAttack(player)
                    : level.damageSources().mobAttack(shooter), damage);
            if (hurt && shooter instanceof ServerPlayer player) {
                Frontline.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                        new Frontline.Hit(heads.contains(target)));
            }
        });
        Vec3 muzzle = shooter.getEyePosition().add(shooter.getLookAngle().scale(1.6D)).add(0.0D, -0.25D, 0.0D);
        boolean quiet = has(stack, "Suppressor");
        if (!quiet) {
            // дим лише для інших гравців: стрільцю він закриває приціл
            for (ServerPlayer viewer : level.players()) {
                if (viewer != shooter) {
                    level.sendParticles(viewer, ParticleTypes.SMOKE, false, muzzle.x, muzzle.y, muzzle.z,
                            2, 0.03D, 0.03D, 0.03D, 0.01D);
                }
            }
        }
        play(shooter, quiet ? "shot_suppressed" : stats.sound(), 0.94F + shooter.getRandom().nextFloat() * 0.12F);
    }

    private static void play(LivingEntity source, String sound, float pitch) {
        source.level().playSound(null, source.getX(), source.getY(), source.getZ(),
                Frontline.SOUND.get(sound).get(), SoundSource.PLAYERS, 1.0F, pitch);
    }

    private void trace(ServerLevel level, LivingEntity shooter, double spread,
                       Map<LivingEntity, Float> hits, Set<LivingEntity> heads) {
        Vec3 direction = shooter.getLookAngle().add(
                shooter.getRandom().nextGaussian() * spread,
                shooter.getRandom().nextGaussian() * spread,
                shooter.getRandom().nextGaussian() * spread).normalize();
        Vec3 start = shooter.getEyePosition();
        Vec3 end = start.add(direction.scale(stats.range()));
        BlockHitResult block = level.clip(new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();

        LivingEntity nearest = null;
        Vec3 point = null;
        for (Entity entity : level.getEntities(shooter, new AABB(start, end).inflate(1.0D),
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator())) {
            Optional<Vec3> hit = entity.getBoundingBox().inflate(0.1D).clip(start, end);
            if (hit.isPresent() && (point == null || start.distanceToSqr(hit.get()) < start.distanceToSqr(point))) {
                nearest = (LivingEntity) entity;
                point = hit.get();
            }
        }
        Vec3 impact = point != null ? point : end;
        double length = start.distanceTo(impact);
        for (double d = 4.0D; d < length; d += 4.0D) {
            Vec3 p = start.add(direction.scale(d));
            level.sendParticles(ParticleTypes.CRIT, p.x, p.y - 0.15D, p.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        if (nearest != null) {
            boolean head = point.y > nearest.getEyeY() - 0.25D;
            if (head) heads.add(nearest);
            // після половини дальності шкода плавно падає до 60%
            double falloff = 1.0D - 0.4D * Math.max(0.0D, length / stats.range() - 0.5D) * 2.0D;
            hits.merge(nearest, (float) (stats.damage() * falloff * (head ? 1.8D : 1.0D)), Float::sum);
        } else if (block.getType() != HitResult.Type.MISS) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(block.getBlockPos())),
                    impact.x, impact.y, impact.z, 6, 0.05D, 0.05D, 0.05D, 0.05D);
        }
    }

    public void toggleMode(ServerPlayer player, ItemStack stack) {
        if (!stats.auto()) return;
        boolean semi = !has(stack, "Semi");
        stack.getOrCreateTag().putBoolean("Semi", semi);
        play(player, "empty", 1.4F);
        player.displayClientMessage(Component.translatable(semi ? "frontline.mode.semi" : "frontline.mode.auto"), true);
    }

    /** Обвіс із лівої руки ставиться; з порожньою лівою рукою всі обвіси знімаються. */
    public void attach(ServerPlayer player, ItemStack stack) {
        if (reloading(stack)) return;
        ItemStack off = player.getOffhandItem();
        String tag = off.is(Frontline.SUPPRESSOR.get()) ? "Suppressor"
                : off.is(Frontline.EXTENDED_MAG.get()) ? "ExtendedMag"
                : off.is(Frontline.GRIP.get()) ? "Grip" : null;
        if (tag != null) {
            if (has(stack, tag)) return;
            stack.getOrCreateTag().putBoolean(tag, true);
            off.shrink(1);
        } else if (off.isEmpty()) {
            detach(player, stack, "Suppressor", Frontline.SUPPRESSOR.get());
            detach(player, stack, "ExtendedMag", Frontline.EXTENDED_MAG.get());
            detach(player, stack, "Grip", Frontline.GRIP.get());
            int extra = loaded(stack) - magazine(stack);
            if (extra > 0) {
                stack.getOrCreateTag().putInt("Ammo", magazine(stack));
                if (!player.isCreative()) give(player, new ItemStack(ammo.get(), extra));
            }
        } else {
            return;
        }
        play(player, "empty", 0.8F);
    }

    private static void detach(ServerPlayer player, ItemStack stack, String tag, Item item) {
        if (!has(stack, tag)) return;
        stack.getTag().remove(tag);
        give(player, new ItemStack(item));
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        player.getInventory().add(stack);
        if (!stack.isEmpty()) player.drop(stack, false);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                return HumanoidModel.ArmPose.CROSSBOW_HOLD;
            }
        });
    }

    public void reload(ServerPlayer player, ItemStack stack) {
        if (reloading(stack) || loaded(stack) >= magazine(stack)) return;
        if (!player.isCreative() && player.getInventory().countItem(ammo.get()) == 0) {
            player.displayClientMessage(Component.translatable("frontline.no_ammo"), true);
            return;
        }
        stack.getOrCreateTag().putLong("ReloadEnd", player.level().getGameTime() + stats.reloadTicks());
        play(player, "reload", 1.0F);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof ServerPlayer player) || !reloading(stack)) return;
        if (!selected) {
            stack.getTag().remove("ReloadEnd");
            return;
        }
        if (level.getGameTime() < stack.getTag().getLong("ReloadEnd")) return;
        stack.getTag().remove("ReloadEnd");
        int need = magazine(stack) - loaded(stack);
        if (!player.isCreative()) need = takeAmmo(player.getInventory(), need);
        stack.getTag().putInt("Ammo", loaded(stack) + need);
    }

    private int takeAmmo(Inventory inventory, int need) {
        int taken = 0;
        for (int i = 0; i < inventory.getContainerSize() && taken < need; i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(ammo.get())) {
                int count = Math.min(need - taken, stack.getCount());
                stack.shrink(count);
                taken += count;
            }
        }
        return taken;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal(loaded(stack) + " / " + magazine(stack)));
        tooltip.add(Component.translatable("frontline.hint"));
    }
}
