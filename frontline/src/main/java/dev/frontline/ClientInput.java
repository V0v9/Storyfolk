package dev.frontline;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Frontline.MODID, value = Dist.CLIENT)
public final class ClientInput {
    private static boolean wasDown;
    private static int cooldown;
    private static float aim;
    private static float previousAim;
    private static float kick;
    private static float previousKick;
    private static int reload;
    static int hitTicks;
    static boolean headshot;

    private ClientInput() {
    }

    static void hit(boolean head) {
        hitTicks = 8;
        headshot = head;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) player.playSound(Frontline.SOUND.get("hit").get(), 0.7F, head ? 1.6F : 1.0F);
    }

    static float aim(float partialTick) {
        return previousAim + (aim - previousAim) * partialTick;
    }

    private static GunItem held(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) return null;
        return player.getMainHandItem().getItem() instanceof GunItem gun ? gun : null;
    }

    static boolean scoped(float partialTick) {
        GunItem gun = held(Minecraft.getInstance());
        return gun != null && gun.stats.zoom() < 0.5F && aim(partialTick) > 0.85F;
    }

    /** ЛКМ стріляє, а не ламає блоки й не б'є. */
    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isAttack() && held(Minecraft.getInstance()) != null) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (cooldown > 0) cooldown--;
        if (hitTicks > 0) hitTicks--;
        GunItem gun = held(minecraft);
        ItemStack stack = gun == null ? ItemStack.EMPTY : minecraft.player.getMainHandItem();
        boolean reloading = gun != null && GunItem.reloading(stack);
        reload = reloading ? reload + 1 : 0;
        boolean aiming = gun != null && minecraft.screen == null && !reloading
                && minecraft.options.keyUse.isDown() && !minecraft.player.isSprinting();
        previousAim = aim;
        aim = Math.max(0.0F, Math.min(1.0F, aim + (aiming ? 0.25F : -0.25F)));
        previousKick = kick;
        kick *= 0.6F;
        send(ClientSetup.RELOAD, gun, Frontline.Command.RELOAD);
        send(ClientSetup.MODE, gun, Frontline.Command.MODE);
        send(ClientSetup.ATTACH, gun, Frontline.Command.ATTACH);
        boolean down = minecraft.screen == null && minecraft.options.keyAttack.isDown();
        if (gun != null && down && cooldown == 0 && (gun.automatic(stack) || !wasDown)) {
            LocalPlayer player = minecraft.player;
            Frontline.CHANNEL.sendToServer(aim > 0.7F ? Frontline.Command.FIRE_AIMED : Frontline.Command.FIRE);
            cooldown = gun.stats.delay();
            if (!reloading && GunItem.loaded(stack) > 0) {
                float recoil = gun.stats.recoil() * (GunItem.has(stack, "Grip") ? 0.6F : 1.0F)
                        * (player.isShiftKeyDown() ? 0.75F : 1.0F);
                player.setXRot(player.getXRot() - recoil);
                player.setYRot(player.getYRot() + (player.getRandom().nextFloat() - 0.5F) * recoil);
                kick = Math.min(1.5F, kick + 0.5F + recoil * 0.15F);
            }
        }
        wasDown = down;
    }

    private static void send(net.minecraft.client.KeyMapping key, GunItem gun, Frontline.Command command) {
        while (key.consumeClick()) {
            if (gun != null) Frontline.CHANNEL.sendToServer(command);
        }
    }

    @SubscribeEvent
    public static void zoom(ViewportEvent.ComputeFov event) {
        GunItem gun = held(Minecraft.getInstance());
        if (gun == null) return;
        float progress = aim((float) event.getPartialTick());
        event.setFOV(event.getFOV() * (1.0F - (1.0F - gun.stats.zoom()) * progress));
    }

    /** Приціл по центру, віддача та нахил під час перезарядки. */
    @SubscribeEvent
    public static void hand(RenderHandEvent event) {
        GunItem gun = held(Minecraft.getInstance());
        if (gun == null) return;
        if (scoped(event.getPartialTick())) {
            event.setCanceled(true);
            return;
        }
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        float progress = aim(event.getPartialTick());
        float push = previousKick + (kick - previousKick) * event.getPartialTick();
        PoseStack pose = event.getPoseStack();
        float side = Minecraft.getInstance().player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
        pose.translate(-0.56F * progress * side, gun.stats.aimHeight() * progress, 0.0F);
        pose.translate(0.0F, 0.0F, push * 0.12F);
        float tilt = 0.0F;
        if (reload > 0) {
            float t = Math.min(1.0F, (reload + event.getPartialTick()) / gun.stats.reloadTicks());
            tilt = (float) Math.sin(t * Math.PI);
        }
        pose.translate(0.0F, -0.15F * tilt, 0.0F);
        pose.mulPose(Axis.XP.rotationDegrees(push * 5.0F * (1.0F - progress * 0.6F) - 25.0F * tilt));
        pose.mulPose(Axis.ZP.rotationDegrees(30.0F * tilt * side));
    }

    @SubscribeEvent
    public static void crosshair(RenderGuiOverlayEvent.Pre event) {
        if (event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id()) && aim > 0.5F
                && held(Minecraft.getInstance()) != null) {
            event.setCanceled(true);
        }
    }
}
