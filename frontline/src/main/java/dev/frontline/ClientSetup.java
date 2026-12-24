package dev.frontline;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = Frontline.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    public static final KeyMapping RELOAD = key("reload", GLFW.GLFW_KEY_R);
    public static final KeyMapping MODE = key("mode", GLFW.GLFW_KEY_B);
    public static final KeyMapping ATTACH = key("attach", GLFW.GLFW_KEY_V);

    private ClientSetup() {
    }

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.frontline." + name, code, "key.categories.frontline");
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(RELOAD);
        event.register(MODE);
        event.register(ATTACH);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Frontline.GRENADE.get(), ThrownItemRenderer::new);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ForgeRegistries.ITEMS.getValues().stream()
                .filter(item -> item instanceof GunItem)
                .forEach(item -> {
                    ItemProperties.register(item, new ResourceLocation(Frontline.MODID, "suppressed"),
                            (stack, level, entity, seed) -> GunItem.has(stack, "Suppressor") ? 1.0F : 0.0F);
                    ItemProperties.register(item, new ResourceLocation(Frontline.MODID, "nomag"),
                            (stack, level, entity, seed) -> {
                                if (entity == null || entity != Minecraft.getInstance().player
                                        || entity.getMainHandItem() != stack) return 0.0F;
                                float progress = ClientInput.reloadProgress((GunItem) stack.getItem(), 0.0F);
                                return progress > ClientHands.MAG_OUT && progress < ClientHands.MAG_IN ? 1.0F : 0.0F;
                            });
                    ItemProperties.register(item, new ResourceLocation(Frontline.MODID, "firing"),
                            (stack, level, entity, seed) -> ClientInput.flashTicks > 0 && entity != null
                                    && entity == Minecraft.getInstance().player
                                    && entity.getMainHandItem() == stack ? 1.0F : 0.0F);
                }));
    }

    @SubscribeEvent
    public static void overlays(RegisterGuiOverlaysEvent event) {
        event.registerBelowAll("scope", (gui, graphics, partialTick, width, height) -> {
            if (ClientInput.scoped(partialTick)) scope(graphics, width, height);
        });
        event.registerAboveAll("ammo", (gui, graphics, partialTick, width, height) -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player == null || minecraft.options.hideGui) return;
            if (ClientInput.hitTicks > 0) marker(graphics, width / 2, height / 2,
                    ClientInput.headshot ? 0xFFFF3030 : 0xFFFFFFFF);
            ItemStack stack = minecraft.player.getMainHandItem();
            if (!(stack.getItem() instanceof GunItem gun)) return;
            String text = GunItem.reloading(stack) ? "..." : GunItem.loaded(stack) + " / " + gun.magazine(stack);
            graphics.drawString(minecraft.font, text,
                    width - minecraft.font.width(text) - 12, height - 30, 0xFFFFFF);
            if (gun.stats.auto()) {
                String mode = gun.automatic(stack) ? "AUTO" : "SEMI";
                graphics.drawString(minecraft.font, mode,
                        width - minecraft.font.width(mode) - 12, height - 18, 0xA0A0A0);
            }
        });
    }

    private static void marker(GuiGraphics graphics, int x, int y, int color) {
        for (int i = 3; i < 7; i++) {
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sy = -1; sy <= 1; sy += 2) {
                    graphics.fill(x + sx * i, y + sy * i, x + sx * i + 1, y + sy * i + 1, color);
                }
            }
        }
    }

    private static void scope(GuiGraphics graphics, int width, int height) {
        int cx = width / 2;
        int cy = height / 2;
        int radius = height * 45 / 100;
        for (int y = 0; y < height; y++) {
            int dy = y - cy;
            int half = Math.abs(dy) >= radius ? 0 : (int) Math.sqrt(radius * radius - dy * dy);
            graphics.fill(0, y, cx - half, y + 1, 0xFF000000);
            graphics.fill(cx + half, y, width, y + 1, 0xFF000000);
        }
        graphics.fill(cx - radius, cy, cx + radius, cy + 1, 0xFF101010);
        graphics.fill(cx, cy - radius, cx + 1, cy + radius, 0xFF101010);
        graphics.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFF2020);
    }
}
