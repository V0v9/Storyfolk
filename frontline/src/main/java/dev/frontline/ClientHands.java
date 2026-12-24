package dev.frontline;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Map;

/** Зброя від першої особи: руки, прицілювання, віддача, біг і перезарядка. */
@Mod.EventBusSubscriber(modid = Frontline.MODID, value = Dist.CLIENT)
public final class ClientHands {
    /**
     * Точки в координатах моделі (мають збігатися з tools/make_models.py):
     * translation з display-блоку, правий і лівий хват, висота лінії прицілу.
     */
    private record Hold(Vector3f translation, Vector3f grip, Vector3f support, float sight) {
    }

    private static final Map<String, Hold> HOLDS = Map.of(
            "m4a1", hold(-3, 3, -2, new Vector3f(8, 5.6F, 12), new Vector3f(8, 7.6F, -1), 12.0F),
            "ak47", hold(-3, 3, -2, new Vector3f(8, 5.6F, 12), new Vector3f(8, 7.4F, -1), 11.9F),
            "mp5", hold(-3, 3, -2.5F, new Vector3f(8, 5.6F, 10), new Vector3f(8, 7.2F, -2.5F), 12.1F),
            "m1911", hold(-3, 3, -4.5F, new Vector3f(8, 5.6F, 11), new Vector3f(7.4F, 4.6F, 10.6F), 11.9F),
            "m870", hold(-3, 3, -2, new Vector3f(8, 6.6F, 12), new Vector3f(8, 7.2F, -4), 11.3F),
            "awm", hold(-3, 3, -1.5F, new Vector3f(8, 5.6F, 12), new Vector3f(8, 7.2F, -4), 12.5F));

    private static final float MODEL_SCALE = 0.7F;

    private ClientHands() {
    }

    private static Hold hold(float x, float y, float z, Vector3f grip, Vector3f support, float sight) {
        return new Hold(new Vector3f(x, y, z), grip, support, sight);
    }

    /** Точка моделі в просторі камери (без анімацій, лише те, що додає сама гра). */
    private static Vector3f place(Hold hold, Vector3f point, float side) {
        return new Vector3f(
                0.56F * side + (hold.translation().x * side + MODEL_SCALE * (point.x - 8)) / 16.0F,
                -0.52F + (hold.translation().y + MODEL_SCALE * (point.y - 8)) / 16.0F,
                -0.72F + (hold.translation().z + MODEL_SCALE * (point.z - 8)) / 16.0F);
    }

    @SubscribeEvent
    public static void render(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !(player.getMainHandItem().getItem() instanceof GunItem gun)) return;
        float partial = event.getPartialTick();
        // друга рука зайнята зброєю, а в оптиці не видно нічого
        if (ClientInput.scoped(partial) || event.getHand() != InteractionHand.MAIN_HAND) {
            event.setCanceled(true);
            return;
        }
        var key = ForgeRegistries.ITEMS.getKey(gun);
        Hold hold = key == null ? null : HOLDS.get(key.getPath());
        if (hold == null) return;

        float side = player.getMainArm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        float aim = ClientInput.aim(partial);
        float hip = 1.0F - aim;
        float kick = ClientInput.kick(partial);
        float sprint = ClientInput.sprint(partial);
        float reload = ClientInput.reloadProgress(gun, partial);
        float tilt = reload <= 0.0F ? 0.0F : Math.min(1.0F, 1.6F * (float) Math.sin(reload * Math.PI));

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        // прицілювання: лінія прицілу рівно по центру екрана
        pose.translate(-(0.56F * side + hold.translation().x * side / 16.0F) * aim,
                (0.52F - (hold.translation().y + MODEL_SCALE * (hold.sight() - 8)) / 16.0F) * aim,
                -0.12F * aim);
        pose.translate(0.0F, -0.6F * event.getEquipProgress() + 0.06F * tilt, kick * (0.09F - 0.04F * aim));
        // повороти навколо самої зброї, а не навколо ока
        float px = 0.45F * side;
        float py = -0.45F;
        float pz = -0.75F;
        pose.translate(px * hip, py * hip, pz);
        pose.mulPose(Axis.YP.rotationDegrees((5.0F * hip + 40.0F * sprint) * side));
        pose.mulPose(Axis.XP.rotationDegrees(kick * (4.0F - 2.5F * aim) - 14.0F * sprint + 8.0F * tilt));
        pose.mulPose(Axis.ZP.rotationDegrees((18.0F * tilt + 8.0F * sprint) * side));
        pose.translate(-px * hip, -py * hip, -pz);

        MultiBufferSource buffer = event.getMultiBufferSource();
        int light = event.getPackedLight();
        EntityRenderer<? super LocalPlayer> renderer = mc.getEntityRenderDispatcher().getRenderer(player);
        if (renderer instanceof PlayerRenderer playerRenderer && !player.isInvisible()) {
            Vector3f right = place(hold, hold.grip(), side);
            arm(playerRenderer, pose, buffer, light, player, side > 0, right,
                    new Vector3f(0.28F * side, -0.55F, 0.79F));
            Vector3f left = place(hold, hold.support(), side);
            // під час перезарядки ліва рука йде за магазином
            if (reload > 0.0F) {
                float away = Math.max(0.0F, (float) Math.sin(Math.min(1.0F, reload * 1.35F) * Math.PI * 2.0F - 0.6F));
                left.add(0.0F, -0.35F * away, 0.18F * away);
            }
            arm(playerRenderer, pose, buffer, light, player, side < 0, left,
                    new Vector3f(-0.62F * side, -0.5F, 0.6F));
        }

        // саму зброю гра малює після події з тією ж позою, тому малюємо її тут і скасовуємо стандартну
        pose.translate(0.56F * side, -0.52F, -0.72F);
        mc.getEntityRenderDispatcher().getItemInHandRenderer().renderItem(player, player.getMainHandItem(),
                side > 0 ? net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                        : net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                side < 0, pose, buffer, light);
        pose.popPose();
        event.setCanceled(true);
    }

    /** Малює руку гравця так, щоб кисть була в точці hand, а передпліччя тягнулося в бік toShoulder. */
    private static void arm(PlayerRenderer renderer, PoseStack pose, MultiBufferSource buffer, int light,
                            LocalPlayer player, boolean rightArm, Vector3f hand, Vector3f toShoulder) {
        pose.pushPose();
        pose.translate(hand.x, hand.y, hand.z);
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0.0F, -1.0F, 0.0F), toShoulder.normalize()));
        pose.scale(0.62F, 0.85F, 0.62F);
        // у моделі кисть правої руки біля (-6, 10, 0), лівої біля (6, 10, 0)
        pose.translate((rightArm ? 6.0F : -6.0F) / 16.0F, -10.5F / 16.0F, 0.0F);
        if (rightArm) renderer.renderRightHand(pose, buffer, light, player);
        else renderer.renderLeftHand(pose, buffer, light, player);
        pose.popPose();
    }
}
