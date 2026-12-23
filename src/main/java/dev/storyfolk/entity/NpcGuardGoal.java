package dev.storyfolk.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;
import java.util.UUID;

/** Супутник нападає на тих, хто б'є гравця, і на тих, кого б'є гравець. */
public class NpcGuardGoal extends Goal {
    private final NpcEntity npc;
    private LivingEntity found;

    public NpcGuardGoal(NpcEntity npc) {
        this.npc = npc;
        setFlags(EnumSet.of(Goal.Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        String uuid = npc.profile().followPlayer;
        if (!"FOLLOW".equals(npc.profile().behavior) || uuid.isEmpty()) return false;
        Player owner;
        try {
            owner = npc.level().getPlayerByUUID(UUID.fromString(uuid));
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (owner == null) return false;
        found = owner.getLastHurtByMob();
        if (!valid(owner, found)) found = owner.getLastHurtMob();
        return valid(owner, found);
    }

    private boolean valid(Player owner, LivingEntity target) {
        return target != null && target.isAlive() && target != npc && target != owner
                && target.distanceToSqr(npc) < 576.0D && target.canBeSeenAsEnemy();
    }

    @Override
    public void start() {
        npc.setTarget(found);
    }

    @Override
    public boolean canContinueToUse() {
        return false;
    }
}
