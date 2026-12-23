package dev.storyfolk.entity;

import dev.storyfolk.core.NpcProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.UUID;

/** Повсякденна поведінка: прогулянка, слідування, патруль, розклад. */
public class NpcRoutineGoal extends Goal {
    private final NpcEntity npc;
    private int delay;
    private int patrolIndex;
    private int patrolSteps;

    public NpcRoutineGoal(NpcEntity npc) {
        this.npc = npc;
        setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return npc.getTarget() == null && !npc.isTalking();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        npc.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (--delay > 0) return;
        delay = 10;
        NpcProfile profile = npc.profile();
        switch (profile.behavior) {
            case "FOLLOW" -> follow(profile.followPlayer);
            case "PATROL" -> patrol(profile);
            case "SCHEDULE" -> schedule(profile);
            case "WANDER" -> wander(profile.home, profile.wanderRadius);
            default -> npc.getNavigation().stop();
        }
    }

    private void follow(String uuid) {
        if (uuid.isEmpty()) return;
        Player player;
        try {
            player = npc.level().getPlayerByUUID(UUID.fromString(uuid));
        } catch (IllegalArgumentException e) {
            return;
        }
        if (player == null) return;
        double distance = npc.distanceToSqr(player);
        if (distance > 32.0D * 32.0D && player.onGround()) {
            npc.teleportTo(player.getX(), player.getY(), player.getZ());
        } else if (distance > 9.0D) {
            npc.getNavigation().moveTo(player, 1.2D);
        } else {
            npc.getNavigation().stop();
        }
    }

    private void patrol(NpcProfile profile) {
        if (profile.patrol.isEmpty()) return;
        patrolIndex %= profile.patrol.size();
        int[] point = profile.patrol.get(patrolIndex);
        if (distanceTo(point) < 4.0D || ++patrolSteps > 60) {
            patrolIndex++;
            patrolSteps = 0;
            return;
        }
        moveTo(point);
    }

    private void schedule(NpcProfile profile) {
        boolean day = npc.level().getDayTime() % 24000L < 12000L;
        if (day) {
            if (npc.isSleeping()) npc.stopSleeping();
            wander(profile.work != null ? profile.work : profile.home, 4);
        } else if (profile.home != null) {
            if (npc.isSleeping()) return;
            BlockPos bed = new BlockPos(profile.home[0], profile.home[1], profile.home[2]);
            // точка дому може бути на ліжку або одразу над ним
            if (!(npc.level().getBlockState(bed).getBlock() instanceof BedBlock)) bed = bed.below();
            boolean hasBed = npc.level().getBlockState(bed).getBlock() instanceof BedBlock;
            if (distanceTo(profile.home) > 4.0D) moveTo(profile.home);
            else {
                npc.getNavigation().stop();
                if (hasBed) npc.startSleeping(bed);
            }
        }
    }

    private void wander(int[] anchor, int radius) {
        double limit = (double) radius * radius;
        if (anchor != null && distanceTo(anchor) > limit) {
            moveTo(anchor);
            return;
        }
        if (!npc.getNavigation().isDone() || npc.getRandom().nextInt(8) != 0) return;
        Vec3 target = DefaultRandomPos.getPos(npc, Math.max(2, Math.min(radius, 10)), 4);
        if (target == null) return;
        if (anchor != null && target.distanceToSqr(anchor[0] + 0.5D, anchor[1], anchor[2] + 0.5D) > limit) return;
        npc.getNavigation().moveTo(target.x, target.y, target.z, 0.8D);
    }

    private double distanceTo(int[] point) {
        return npc.distanceToSqr(point[0] + 0.5D, point[1], point[2] + 0.5D);
    }

    private void moveTo(int[] point) {
        npc.getNavigation().moveTo(point[0] + 0.5D, point[1], point[2] + 0.5D, 1.0D);
    }
}
