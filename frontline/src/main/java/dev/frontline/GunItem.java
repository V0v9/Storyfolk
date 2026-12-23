package dev.frontline;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

public class GunItem extends Item {
    public record Stats(float damage, int delay, int magazine, int reloadTicks, double range,
                        double spread, int pellets, boolean auto, float recoil, float zoom) {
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

    public void fire(ServerPlayer player, ItemStack stack) {
        if (reloading(stack)) return;
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        Long last = LAST_SHOT.get(player.getUUID());
        // один тік запасу на нерівномірність мережі
        if (last != null && now >= last && now - last < Math.max(1, stats.delay() - 1)) return;
        if (loaded(stack) <= 0) {
            reload(player, stack);
            return;
        }
        LAST_SHOT.put(player.getUUID(), now);
        if (!player.isCreative()) stack.getOrCreateTag().putInt("Ammo", loaded(stack) - 1);

        Map<LivingEntity, Float> hits = new HashMap<>();
        for (int i = 0; i < stats.pellets(); i++) trace(player, hits);
        hits.forEach((target, damage) -> {
            target.invulnerableTime = 0;
            target.hurt(level.damageSources().playerAttack(player), damage);
        });
        float pitch = stats.damage() > 20 || stats.pellets() > 1 ? 1.2F : 2.0F;
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.5F, pitch);
    }

    private void trace(ServerPlayer player, Map<LivingEntity, Float> hits) {
        ServerLevel level = player.serverLevel();
        double spread = player.isShiftKeyDown() ? stats.spread() * 0.5D : stats.spread();
        if (stats.pellets() == 1 && player.isSprinting()) spread *= 2.0D;
        Vec3 direction = player.getLookAngle().add(
                player.getRandom().nextGaussian() * spread,
                player.getRandom().nextGaussian() * spread,
                player.getRandom().nextGaussian() * spread).normalize();
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(direction.scale(stats.range()));
        HitResult block = level.clip(new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();

        LivingEntity nearest = null;
        Vec3 point = null;
        for (Entity entity : level.getEntities(player, new AABB(start, end).inflate(1.0D),
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator())) {
            Optional<Vec3> hit = entity.getBoundingBox().inflate(0.1D).clip(start, end);
            if (hit.isPresent() && (point == null || start.distanceToSqr(hit.get()) < start.distanceToSqr(point))) {
                nearest = (LivingEntity) entity;
                point = hit.get();
            }
        }
        Vec3 impact = point != null ? point : end;
        level.sendParticles(ParticleTypes.SMOKE, impact.x, impact.y, impact.z, 2, 0.02D, 0.02D, 0.02D, 0.0D);
        if (nearest != null) {
            boolean head = point.y > nearest.getEyeY() - 0.25D;
            hits.merge(nearest, head ? stats.damage() * 1.5F : stats.damage(), Float::sum);
        }
    }

    public void reload(ServerPlayer player, ItemStack stack) {
        if (reloading(stack) || loaded(stack) >= stats.magazine()) return;
        if (!player.isCreative() && player.getInventory().countItem(ammo.get()) == 0) {
            player.displayClientMessage(Component.translatable("frontline.no_ammo"), true);
            return;
        }
        stack.getOrCreateTag().putLong("ReloadEnd", player.level().getGameTime() + stats.reloadTicks());
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.PLAYERS, 0.8F, 1.6F);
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
        int need = stats.magazine() - loaded(stack);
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
        tooltip.add(Component.literal(loaded(stack) + " / " + stats.magazine()));
        tooltip.add(Component.translatable("frontline.hint"));
    }
}
