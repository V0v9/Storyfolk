package dev.frontline;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = Frontline.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    public static final KeyMapping RELOAD = new KeyMapping("key.frontline.reload",
            GLFW.GLFW_KEY_R, "key.categories.frontline");

    private ClientSetup() {
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(RELOAD);
    }

    @SubscribeEvent
    public static void overlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("ammo", (gui, graphics, partialTick, width, height) -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player == null || minecraft.options.hideGui) return;
            ItemStack stack = minecraft.player.getMainHandItem();
            if (!(stack.getItem() instanceof GunItem gun)) return;
            String text = GunItem.reloading(stack) ? "..." : GunItem.loaded(stack) + " / " + gun.stats.magazine();
            graphics.drawString(minecraft.font, text,
                    width - minecraft.font.width(text) - 12, height - 24, 0xFFFFFF);
        });
    }
}
