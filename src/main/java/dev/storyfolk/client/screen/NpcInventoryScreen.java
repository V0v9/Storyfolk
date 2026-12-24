package dev.storyfolk.client.screen;

import dev.storyfolk.core.NpcProfile;
import dev.storyfolk.menu.NpcInventoryMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

public class NpcInventoryScreen extends AbstractContainerScreen<NpcInventoryMenu> {
    private final Button[] chances = new Button[NpcProfile.DROP_SLOTS];

    public NpcInventoryScreen(NpcInventoryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 180;
        inventoryLabelY = 88;
    }

    @Override
    protected void init() {
        super.init();
        for (int i = 0; i < chances.length; i++) {
            int index = i;
            chances[i] = addRenderableWidget(Button.builder(Component.empty(), b -> {
                if (minecraft != null && minecraft.gameMode != null) {
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, index);
                }
            }).bounds(leftPos + 7 + i * 18, topPos + 70, 18, 14).build());
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        // числа малюємо меншими, щоб "100" вміщалося в кнопку
        for (int i = 0; i < chances.length; i++) {
            graphics.pose().pushPose();
            graphics.pose().translate(chances[i].getX() + 9.0F, chances[i].getY() + 4.0F, 200.0F);
            graphics.pose().scale(0.7F, 0.7F, 1.0F);
            graphics.drawCenteredString(font, menu.chance(i) + "%", 0, 0, 0xFFFFFF);
            graphics.pose().popPose();
        }
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xF0151515);
        for (Slot slot : menu.slots) {
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF8B8B8B);
            graphics.fill(x, y, x + 16, y + 16, 0xFF3A3A3A);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, Component.translatable("storyfolk.inventory.equipment"), 8, 6, 0xFFD700, false);
        graphics.drawString(font, Component.translatable("storyfolk.inventory.drops"), 8, 40, 0xC0C0C0, false);
        graphics.drawString(font, playerInventoryTitle, 8, inventoryLabelY, 0xC0C0C0, false);
    }
}
