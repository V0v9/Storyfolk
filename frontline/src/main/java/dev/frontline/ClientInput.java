package dev.frontline;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Frontline.MODID, value = Dist.CLIENT)
public final class ClientInput {
    private static boolean wasDown;
    private static int cooldown;

    private ClientInput() {
    }

    private static GunItem held(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) return null;
        return player.getMainHandItem().getItem() instanceof GunItem gun ? gun : null;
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
        GunItem gun = held(minecraft);
        boolean down = minecraft.screen == null && minecraft.options.keyAttack.isDown();
        while (ClientSetup.RELOAD.consumeClick()) {
            if (gun != null) Frontline.CHANNEL.sendToServer(Frontline.Command.RELOAD);
        }
        if (gun != null && down && cooldown == 0 && (gun.stats.auto() || !wasDown)) {
            LocalPlayer player = minecraft.player;
            ItemStack stack = player.getMainHandItem();
            Frontline.CHANNEL.sendToServer(Frontline.Command.FIRE);
            cooldown = gun.stats.delay();
            if (!GunItem.reloading(stack) && GunItem.loaded(stack) > 0) {
                player.setXRot(player.getXRot() - gun.stats.recoil());
                player.setYRot(player.getYRot() + (player.getRandom().nextFloat() - 0.5F) * gun.stats.recoil());
            }
        }
        wasDown = down;
    }

    /** ПКМ: прицілювання. */
    @SubscribeEvent
    public static void zoom(ViewportEvent.ComputeFov event) {
        Minecraft minecraft = Minecraft.getInstance();
        GunItem gun = held(minecraft);
        if (gun != null && minecraft.screen == null && minecraft.options.keyUse.isDown()) {
            event.setFOV(event.getFOV() * gun.stats.zoom());
        }
    }
}
