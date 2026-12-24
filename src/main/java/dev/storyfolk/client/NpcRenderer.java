package dev.storyfolk.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.storyfolk.entity.NpcEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public class NpcRenderer extends HumanoidMobRenderer<NpcEntity, PlayerModel<NpcEntity>> {
    private final PlayerModel<NpcEntity> wideModel;
    private final PlayerModel<NpcEntity> slimModel;

    public NpcRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        wideModel = model;
        slimModel = new Model(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));
    }

    @Override
    public void render(NpcEntity npc, float yaw, float partialTicks, PoseStack pose,
                       MultiBufferSource buffer, int light) {
        model = npc.slim() ? slimModel : wideModel;
        model.rightArmPose = armPose(npc, InteractionHand.MAIN_HAND);
        model.leftArmPose = armPose(npc, InteractionHand.OFF_HAND);
        model.crouching = npc.isCrouching();
        pose.pushPose();
        // сидячи тулуб опускається на висоту ніг
        if ("SIT".equals(npc.animation())) pose.translate(0.0D, -0.6D * npc.getScale(), 0.0D);
        super.render(npc, yaw, partialTicks, pose, buffer, light);
        pose.popPose();
    }

    private static HumanoidModel.ArmPose armPose(NpcEntity npc, InteractionHand hand) {
        ItemStack stack = npc.getItemInHand(hand);
        if (stack.isEmpty()) return HumanoidModel.ArmPose.EMPTY;
        HumanoidModel.ArmPose custom = IClientItemExtensions.of(stack).getArmPose(npc, hand, stack);
        if (custom != null) return custom;
        if (stack.getItem() instanceof BowItem && npc.isAggressive()) return HumanoidModel.ArmPose.BOW_AND_ARROW;
        return HumanoidModel.ArmPose.ITEM;
    }

    @Override
    protected void scale(NpcEntity npc, PoseStack pose, float partialTicks) {
        // 0.9375 - так само масштабується модель гравця
        float scale = npc.getScale() * 0.9375F;
        pose.scale(scale, scale, scale);
    }

    @Override
    public ResourceLocation getTextureLocation(NpcEntity npc) {
        return SkinResolver.resolve(npc);
    }

    /** Знизу вгору: звання, ім'я, репліка. */
    @Override
    protected void renderNameTag(NpcEntity npc, Component name, PoseStack pose,
                                 MultiBufferSource buffer, int light) {
        pose.pushPose();
        pose.translate(0.0D, 0.08D * npc.getScale(), 0.0D);
        if (!npc.isCustomNameVisible()) {
            if (!npc.speech().isEmpty()) {
                super.renderNameTag(npc, Component.literal(npc.speech()).withStyle(ChatFormatting.YELLOW),
                        pose, buffer, light);
            }
            pose.popPose();
            return;
        }
        if (!npc.title().isEmpty()) {
            super.renderNameTag(npc, Component.literal(npc.title()).withStyle(ChatFormatting.AQUA),
                    pose, buffer, light);
            pose.translate(0.0D, 0.27D, 0.0D);
        }
        super.renderNameTag(npc, name, pose, buffer, light);
        if (!npc.speech().isEmpty()) {
            pose.translate(0.0D, 0.27D, 0.0D);
            super.renderNameTag(npc, Component.literal(npc.speech()).withStyle(ChatFormatting.YELLOW),
                    pose, buffer, light);
        }
        pose.popPose();
    }

    private static final class Model extends PlayerModel<NpcEntity> {
        private Model(ModelPart root, boolean slim) {
            super(root, slim);
        }

        @Override
        public void setupAnim(NpcEntity npc, float limbSwing, float limbAmount, float age, float headYaw,
                              float headPitch) {
            if ("SIT".equals(npc.animation())) riding = true;
            super.setupAnim(npc, limbSwing, limbAmount, age, headYaw, headPitch);
        }
    }
}
