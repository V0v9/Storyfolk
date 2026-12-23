package dev.frontline;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.EnumSet;

/** NPC зі StoryFolk, які тримають зброю, стріляють із неї. Залежності між модами немає. */
@Mod.EventBusSubscriber(modid = Frontline.MODID)
public final class MobGunner {
    private MobGunner() {
    }

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof PathfinderMob mob)) return;
        if ("storyfolk:npc".equals(String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(mob.getType())))) {
            mob.goalSelector.addGoal(1, new Shoot(mob));
        }
    }

    private static final class Shoot extends Goal {
        private final PathfinderMob mob;
        private int cooldown;
        private int burst;

        private Shoot(PathfinderMob mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return mob.getMainHandItem().getItem() instanceof GunItem
                    && mob.getTarget() != null && mob.getTarget().isAlive();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            mob.setAggressive(true);
            cooldown = 15;
        }

        @Override
        public void stop() {
            mob.setAggressive(false);
        }

        @Override
        public void tick() {
            LivingEntity target = mob.getTarget();
            ItemStack stack = mob.getMainHandItem();
            if (target == null || !(stack.getItem() instanceof GunItem gun)) return;
            mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            boolean visible = mob.getSensing().hasLineOfSight(target);
            if (visible && mob.distanceToSqr(target) < 400.0D) mob.getNavigation().stop();
            else mob.getNavigation().moveTo(target, 1.1D);
            if (--cooldown > 0 || !visible) return;
            // цілимося точно в тулуб і стріляємо чергами
            double dx = target.getX() - mob.getX();
            double dy = target.getY(0.6D) - mob.getEyeY();
            double dz = target.getZ() - mob.getZ();
            mob.setYRot((float) (Math.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F);
            mob.setYHeadRot(mob.getYRot());
            mob.setXRot((float) -(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180.0D / Math.PI));
            gun.shoot(mob, stack, gun.stats.spread() + 0.025D);
            burst++;
            boolean auto = gun.stats.auto();
            cooldown = auto && burst % 4 != 0 ? gun.stats.delay() : Math.max(25, gun.stats.delay());
        }
    }
}
