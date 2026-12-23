package dev.storyfolk.client.screen;

import dev.storyfolk.core.Views;
import dev.storyfolk.network.Network;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class DialogueScreen extends Screen {
    private final Views.Talk talk;
    private List<FormattedCharSequence> lines = List.of();
    private int left;
    private int panelWidth;
    private int panelTop;
    private int buttonsTop;

    public DialogueScreen(Views.Talk talk) {
        super(Component.literal(talk.name));
        this.talk = talk;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(320, width - 20);
        left = (width - panelWidth) / 2;
        buttonsTop = height - 8 - Math.max(1, talk.choices.size()) * 22;
        lines = font.split(Component.literal(talk.text), panelWidth - 16);
        panelTop = Math.max(2, buttonsTop - lines.size() * 10 - 36);
        if (talk.choices.isEmpty()) {
            addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                    .bounds(left, buttonsTop, panelWidth, 20).build());
        }
        for (int i = 0; i < talk.choices.size(); i++) {
            Views.Choice choice = talk.choices.get(i);
            addRenderableWidget(Button.builder(Component.literal((i + 1) + ". " + choice.text), b -> pick(choice.index))
                    .bounds(left, buttonsTop + i * 22, panelWidth, 20).build());
        }
    }

    private void pick(int index) {
        Views.Pick pick = new Views.Pick();
        pick.index = index;
        Network.toServer("choose", pick);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        int number = keyCode - GLFW.GLFW_KEY_1;
        if (number >= 0 && number < Math.min(9, talk.choices.size())) {
            pick(talk.choices.get(number).index);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(left, panelTop, left + panelWidth, buttonsTop - 4, 0xD0101010);
        graphics.drawString(font, talk.name, left + 8, panelTop + 6, 0xFFD700);
        graphics.drawString(font, talk.title, left + 14 + font.width(talk.name), panelTop + 6, 0x909090);
        int y = panelTop + 22;
        for (FormattedCharSequence line : lines) {
            if (y > buttonsTop - 14) break;
            graphics.drawString(font, line, left + 8, y, 0xFFFFFF);
            y += 10;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        Network.toServer("close", new Views.Pick());
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
