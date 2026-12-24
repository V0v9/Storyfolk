package dev.storyfolk.client.screen;

import dev.storyfolk.Json;
import dev.storyfolk.core.Action;
import dev.storyfolk.core.Dialogue;
import dev.storyfolk.core.Views;
import dev.storyfolk.network.Network;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Редактор діалогу: репліки, відповіді, переходи та по одній дії на відповідь. */
public class DialogueEditorScreen extends Screen {
    private static final int OPTIONS = 4;

    private final Views.DialogueFile file;
    private final List<EditBox> boxes = new ArrayList<>();
    private String nodeId;
    private String newNode = "";
    private boolean tooBig;

    public DialogueEditorScreen(Views.DialogueFile file) {
        super(Component.translatable("storyfolk.dialogue.editor"));
        this.file = file;
        if (file.dialogue == null) {
            file.dialogue = new Dialogue();
            file.dialogue.nodes.put("start", new Dialogue.Node());
        }
        this.nodeId = file.dialogue.start;
    }

    @Override
    protected void init() {
        boxes.clear();
        int left = width / 2 - 155;
        Dialogue.Node node = file.dialogue.nodes.get(nodeId);

        button(left, 18, 150, Component.translatable("storyfolk.dialogue.node", nodeId), b -> nextNode());
        box(left + 154, 19, 90, newNode, 24, v -> newNode = v);
        button(left + 248, 18, 62, Component.translatable("storyfolk.dialogue.add"), b -> addNode());

        box(left, 52, 310, node.text, 400, v -> node.text = v);

        for (int i = 0; i < OPTIONS; i++) {
            int index = i;
            int y = 88 + i * 26;
            Dialogue.Option option = i < node.options.size() ? node.options.get(i) : null;
            box(left, y, 114, option == null ? "" : option.text, 80, v -> option(node, index).text = v);
            box(left + 118, y, 46, option == null || option.next == null ? "" : option.next, 24,
                    v -> option(node, index).next = v.isBlank() ? null : v.strip());
            box(left + 168, y, 142, option == null ? "" : action(option), 60,
                    v -> setAction(option(node, index), v));
        }

        button(left, 196, 150, Component.translatable("storyfolk.editor.save"), b -> save());
        button(left + 160, 196, 150, Component.translatable("gui.cancel"), b -> onClose());
    }

    private static Dialogue.Option option(Dialogue.Node node, int index) {
        while (node.options.size() <= index) node.options.add(new Dialogue.Option());
        return node.options.get(index);
    }

    private static String action(Dialogue.Option option) {
        if (option.actions == null || option.actions.isEmpty()) return "";
        Action a = option.actions.get(0);
        return a.id == null ? a.type : a.type + " " + a.id;
    }

    private static void setAction(Dialogue.Option option, String text) {
        if (option.actions == null) option.actions = new ArrayList<>();
        String[] parts = text.strip().split(" ", 2);
        if (parts[0].isEmpty()) {
            if (!option.actions.isEmpty()) option.actions.remove(0);
            return;
        }
        Action a = option.actions.isEmpty() ? new Action() : option.actions.get(0);
        a.type = parts[0];
        a.id = parts.length > 1 ? parts[1] : null;
        if (option.actions.isEmpty()) option.actions.add(a);
    }

    private void nextNode() {
        List<String> ids = new ArrayList<>(file.dialogue.nodes.keySet());
        nodeId = ids.get((ids.indexOf(nodeId) + 1) % ids.size());
        rebuildWidgets();
    }

    private void addNode() {
        String id = newNode.strip();
        if (id.isEmpty()) return;
        file.dialogue.nodes.putIfAbsent(id, new Dialogue.Node());
        nodeId = id;
        newNode = "";
        rebuildWidgets();
    }

    private void save() {
        // відповідь із порожнім текстом вважається видаленою
        file.dialogue.nodes.values().forEach(n -> n.options.removeIf(o -> o.text.isBlank()));
        if (Json.GSON.toJson(file).getBytes(StandardCharsets.UTF_8).length > 32000) {
            tooBig = true;
            return;
        }
        Network.toServer("dlg_save", file);
        onClose();
    }

    private void box(int x, int y, int boxWidth, String value, int max, Consumer<String> setter) {
        EditBox box = new EditBox(font, x, y, boxWidth, 18, Component.empty());
        box.setMaxLength(Math.max(max, value.length()));
        box.setValue(value);
        box.moveCursorToStart();
        box.setResponder(setter);
        boxes.add(box);
        addRenderableWidget(box);
    }

    private void button(int x, int y, int buttonWidth, Component text, Button.OnPress press) {
        addRenderableWidget(Button.builder(text, press).bounds(x, y, buttonWidth, 20).build());
    }

    @Override
    public void tick() {
        boxes.forEach(EditBox::tick);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        int left = width / 2 - 155;
        graphics.fill(left - 6, 1, left + 316, 234, 0xF0151515);
        graphics.drawCenteredString(font, Component.translatable("storyfolk.dialogue.editor").append(": " + file.id),
                width / 2, 5, 0xFFFFFF);
        graphics.drawString(font, Component.translatable("storyfolk.dialogue.text"), left, 41, 0xC0C0C0);
        graphics.drawString(font, Component.translatable("storyfolk.dialogue.columns"), left, 76, 0xC0C0C0);
        if (tooBig) graphics.drawString(font, Component.translatable("storyfolk.dialogue.too_big"), left, 222, 0xFF5555);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
