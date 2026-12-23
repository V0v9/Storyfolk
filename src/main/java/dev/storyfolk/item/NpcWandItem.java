package dev.storyfolk.item;

import dev.storyfolk.core.NpcProfile;
import dev.storyfolk.entity.NpcEntity;
import dev.storyfolk.server.StoryService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

public class NpcWandItem extends Item {
    private static final String[] MODES = {"edit", "patrol", "home", "work"};

    public NpcWandItem(Properties properties) {
        super(properties);
    }

    public static boolean canEdit(Player player) {
        return player.hasPermissions(2) || player.isCreative();
    }

    private static int mode(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : Math.floorMod(tag.getInt("Mode"), MODES.length);
    }

    private static Component modeName(int mode) {
        return Component.translatable("storyfolk.wand.mode." + MODES[mode]);
    }

    private static void tell(ServerPlayer player, Component message) {
        player.displayClientMessage(message, true);
    }

    /** Shift + ПКМ перемикає режим. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        if (player instanceof ServerPlayer serverPlayer) {
            int next = (mode(stack) + 1) % MODES.length;
            stack.getOrCreateTag().putInt("Mode", next);
            tell(serverPlayer, Component.translatable("storyfolk.wand.mode", modeName(next)));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || player.isShiftKeyDown()) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
        if (!canEdit(serverPlayer)) {
            tell(serverPlayer, Component.translatable("storyfolk.no_permission"));
            return InteractionResult.FAIL;
        }
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        ItemStack stack = context.getItemInHand();
        int mode = mode(stack);
        if (mode == 0) {
            NpcEntity npc = NpcEntity.spawn(serverPlayer.serverLevel(), pos,
                    serverPlayer.getYRot() + 180.0F, new NpcProfile());
            if (npc != null) StoryService.openEditor(serverPlayer, npc);
        } else {
            mark(serverPlayer, stack, pos, mode);
        }
        return InteractionResult.SUCCESS;
    }

    public void useOnNpc(ServerPlayer player, ItemStack stack, NpcEntity npc) {
        if (!canEdit(player)) {
            tell(player, Component.translatable("storyfolk.no_permission"));
            return;
        }
        if (mode(stack) == 0) {
            StoryService.openEditor(player, npc);
        } else {
            stack.getOrCreateTag().putUUID("Selected", npc.getUUID());
            tell(player, Component.translatable("storyfolk.wand.selected", npc.profile().name));
        }
    }

    private void mark(ServerPlayer player, ItemStack stack, BlockPos pos, int mode) {
        CompoundTag tag = stack.getOrCreateTag();
        if (!tag.hasUUID("Selected")
                || !(player.serverLevel().getEntity(tag.getUUID("Selected")) instanceof NpcEntity npc)) {
            tell(player, Component.translatable("storyfolk.wand.select_first"));
            return;
        }
        NpcProfile profile = npc.profile();
        int[] point = {pos.getX(), pos.getY(), pos.getZ()};
        switch (MODES[mode]) {
            case "patrol" -> {
                if (profile.patrol.size() >= NpcProfile.MAX_PATROL) {
                    tell(player, Component.translatable("storyfolk.wand.patrol_full"));
                    return;
                }
                profile.patrol.add(point);
                tell(player, Component.translatable("storyfolk.wand.patrol_added", profile.patrol.size()));
            }
            case "home" -> {
                profile.home = point;
                tell(player, Component.translatable("storyfolk.wand.home_set"));
            }
            case "work" -> {
                profile.work = point;
                tell(player, Component.translatable("storyfolk.wand.work_set"));
            }
            default -> {
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("storyfolk.wand.mode", modeName(mode(stack))).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("storyfolk.wand.hint").withStyle(ChatFormatting.GRAY));
    }
}
