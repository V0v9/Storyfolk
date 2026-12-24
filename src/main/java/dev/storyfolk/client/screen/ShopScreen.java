package dev.storyfolk.client.screen;

import dev.storyfolk.core.Views;
import dev.storyfolk.network.Network;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

public class ShopScreen extends Screen {
    private static final int PER_PAGE = 6;

    private Views.Store store;
    private int page;
    private int left;
    private int top;

    public ShopScreen(Views.Store store) {
        super(Component.literal(store.title));
        this.store = store;
    }

    public void update(Views.Store next) {
        store = next;
        rebuildWidgets();
    }

    private int pages() {
        return Math.max(1, (store.offers.size() + PER_PAGE - 1) / PER_PAGE);
    }

    @Override
    protected void init() {
        left = width / 2 - 150;
        top = Math.max(4, height / 2 - 100);
        page = Math.min(page, pages() - 1);
        for (int row = 0; row < PER_PAGE; row++) {
            int i = page * PER_PAGE + row;
            if (i >= store.offers.size()) break;
            Views.Offer offer = store.offers.get(i);
            Button buy = Button.builder(Component.translatable("storyfolk.shop.buy"), b -> {
                Views.Pick pick = new Views.Pick();
                pick.index = offer.index;
                Network.toServer("buy", pick);
            }).bounds(left + 236, top + 18 + row * 24, 64, 20).build();
            buy.active = offer.left != 0;
            addRenderableWidget(buy);
        }
        if (pages() > 1) {
            addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(-1))
                    .bounds(left, top + 166, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1))
                    .bounds(left + 280, top + 166, 20, 20).build());
        }
    }

    private void turn(int delta) {
        page = Math.floorMod(page + delta, pages());
        rebuildWidgets();
    }

    private static ItemStack stack(String id, int count) {
        ResourceLocation key = id == null ? null : ResourceLocation.tryParse(id);
        Item item = key == null ? null : ForgeRegistries.ITEMS.getValue(key);
        return item == null ? ItemStack.EMPTY : new ItemStack(item, count);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.fill(left - 8, top - 4, left + 308, top + 192, 0xF0151515);
        graphics.drawCenteredString(font, title, width / 2, top + 4, 0xFFD700);
        ItemStack hovered = ItemStack.EMPTY;
        for (int row = 0; row < PER_PAGE; row++) {
            int i = page * PER_PAGE + row;
            if (i >= store.offers.size()) break;
            Views.Offer offer = store.offers.get(i);
            int y = top + 20 + row * 24;
            graphics.fill(left - 3, y - 3, left + 303, y + 19, 0x30FFFFFF);
            ItemStack goods = stack(offer.item, offer.count);
            ItemStack price = stack(offer.priceItem, offer.price);
            graphics.renderItem(goods, left, y);
            graphics.drawString(font, offer.count + " x " + goods.getHoverName().getString(),
                    left + 22, y + 4, 0xFFFFFF);
            graphics.drawString(font, offer.price + " x", left + 176, y + 4, 0x55FF55);
            graphics.renderItem(price, left + 196, y);
            if (offer.left >= 0) {
                graphics.drawString(font, "(" + offer.left + ")", left + 216, y + 4, 0x909090);
            }
            if (mouseY >= y && mouseY < y + 16) {
                if (mouseX >= left && mouseX < left + 16) hovered = goods;
                if (mouseX >= left + 196 && mouseX < left + 212) hovered = price;
            }
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        if (!hovered.isEmpty()) graphics.renderTooltip(font, hovered, mouseX, mouseY);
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
