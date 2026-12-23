package dev.storyfolk.client;

import dev.storyfolk.core.Views;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.overlay.ForgeGui;

public final class QuestHud {
    private QuestHud() {
    }

    public static void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int width, int height) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || minecraft.screen != null) return;
        int y = 6;
        int shown = 0;
        for (Views.Entry entry : ClientPackets.journal.quests) {
            if (entry.done) continue;
            if (shown++ >= 3) break;
            y = line(graphics, minecraft, Component.literal(entry.title), width, y, 0xFFD700);
            if (entry.ready) {
                y = line(graphics, minecraft, Component.translatable("storyfolk.quest.ready"), width, y, 0x55FF55);
            } else {
                for (String text : entry.lines) {
                    y = line(graphics, minecraft, Component.literal(text), width, y, 0xFFFFFF);
                }
            }
            y += 4;
        }
    }

    private static int line(GuiGraphics graphics, Minecraft minecraft, Component text, int width, int y, int color) {
        graphics.drawString(minecraft.font, text, width - minecraft.font.width(text) - 6, y, color);
        return y + 10;
    }
}
