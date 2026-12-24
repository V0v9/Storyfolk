package dev.storyfolk.entity;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;

import java.util.EnumSet;

/** Стрільба з лука, якщо NPC тримає його в руці. */
public class NpcBowGoal extends Goal {
    private final NpcEntity npc;
    private int cooldown;

    public NpcBowGoal(NpcEntity npc) {
        this.npc = npc;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return npc.hasBow() && !"FLEE".equals(npc.profile().onAttack) && npc.getTarget() != null && npc.getTarget().isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        npc.setAggressive(true);
    }

    @Override
    public void stop() {
        npc.setAggressive(false);
    }

    @Override
    public void tick() {
        LivingEntity target = npc.getTarget();
        if (target == null) return;
        npc.getLookControl().setLookAt(target, 30.0F, 30.0F);
        boolean visible = npc.getSensing().hasLineOfSight(target);
        if (visible && npc.distanceToSqr(target) < 225.0D) npc.getNavigation().stop();
        else npc.getNavigation().moveTo(target, 1.0D);
        if (--cooldown > 0 || !visible) return;
        cooldown = npc.profile().rangedDelay;
        Arrow arrow = new Arrow(npc.level(), npc);
        double dx = target.getX() - npc.getX();
        double dz = target.getZ() - npc.getZ();
        double dy = target.getY(0.33D) - arrow.getY() + Math.sqrt(dx * dx + dz * dz) * 0.2D;
        arrow.shoot(dx, dy, dz, 1.6F, (float) npc.profile().rangedSpread);
        arrow.setBaseDamage(Math.max(1.0D, npc.profile().damage / 2.0D));
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        npc.playSound(SoundEvents.ARROW_SHOOT, 1.0F, 1.0F);
        npc.level().addFreshEntity(arrow);
    }
}
