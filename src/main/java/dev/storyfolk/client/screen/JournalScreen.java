package dev.storyfolk.client.screen;

import dev.storyfolk.client.ClientPackets;
import dev.storyfolk.core.Views;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

public class JournalScreen extends Screen {
    private record Line(FormattedCharSequence text, int color) {
    }

    private int scroll;

    public JournalScreen() {
        super(Component.translatable("storyfolk.journal"));
    }

    private List<Line> lines(int textWidth) {
        List<Line> lines = new ArrayList<>();
        Views.Journal journal = ClientPackets.journal;
        if (journal.quests.isEmpty()) {
            add(lines, Component.translatable("storyfolk.journal.empty"), textWidth, 0x909090);
        }
        for (Views.Entry entry : journal.quests) {
            add(lines, Component.literal(entry.title), textWidth, entry.done ? 0x808080 : 0xFFD700);
            if (entry.done) {
                add(lines, Component.translatable("storyfolk.quest.done"), textWidth, 0x808080);
            } else {
                add(lines, Component.literal(entry.description), textWidth, 0xC0C0C0);
                for (String text : entry.lines) add(lines, Component.literal("- " + text), textWidth, 0xFFFFFF);
                if (entry.ready) add(lines, Component.translatable("storyfolk.quest.ready"), textWidth, 0x55FF55);
            }
            add(lines, Component.literal(" "), textWidth, 0);
        }
        if (!journal.reputation.isEmpty()) {
            add(lines, Component.translatable("storyfolk.journal.reputation"), textWidth, 0x55FFFF);
            for (String text : journal.reputation) add(lines, Component.literal(text), textWidth, 0xFFFFFF);
        }
        return lines;
    }

    private void add(List<Line> lines, Component text, int textWidth, int color) {
        for (FormattedCharSequence part : font.split(text, textWidth)) lines.add(new Line(part, color));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        int panelWidth = Math.min(300, width - 20);
        int left = (width - panelWidth) / 2;
        graphics.fill(left, 20, left + panelWidth, height - 10, 0xF4101010);
        graphics.drawCenteredString(font, title, width / 2, 8, 0xFFFFFF);
        List<Line> lines = lines(panelWidth - 16);
        int visible = Math.max(1, (height - 42) / 10);
        scroll = Math.max(0, Math.min(scroll, lines.size() - visible));
        for (int i = scroll; i < Math.min(lines.size(), scroll + visible); i++) {
            graphics.drawString(font, lines.get(i).text(), left + 8, 26 + (i - scroll) * 10, lines.get(i).color());
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        scroll -= (int) Math.signum(delta) * 3;
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
