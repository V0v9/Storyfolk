package dev.frontline;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Відскакує від стін і вибухає за запалом. Блоки не руйнує. */
public class GrenadeEntity extends ThrowableItemProjectile {
    private int fuse = 60;

    public GrenadeEntity(EntityType<? extends GrenadeEntity> type, Level level) {
        super(type, level);
    }

    public GrenadeEntity(Level level, LivingEntity owner) {
        super(Frontline.GRENADE.get(), owner, level);
    }

    @Override
    protected Item getDefaultItem() {
        return Frontline.GRENADE_ITEM.get();
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && --fuse <= 0) {
            level().explode(this, getX(), getY(), getZ(), 3.5F, Level.ExplosionInteraction.NONE);
            discard();
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        Vec3 motion = getDeltaMovement();
        Direction.Axis axis = hit.getDirection().getAxis();
        double x = axis == Direction.Axis.X ? -motion.x : motion.x;
        double y = axis == Direction.Axis.Y ? -motion.y : motion.y;
        double z = axis == Direction.Axis.Z ? -motion.z : motion.z;
        Vec3 next = new Vec3(x, y, z).scale(0.45D);
        setDeltaMovement(next.lengthSqr() < 0.01D ? Vec3.ZERO : next);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        setDeltaMovement(getDeltaMovement().scale(-0.2D));
    }
}
