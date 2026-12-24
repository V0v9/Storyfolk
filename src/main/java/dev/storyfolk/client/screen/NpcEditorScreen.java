package dev.storyfolk.client.screen;

import dev.storyfolk.core.NpcProfile;
import dev.storyfolk.core.Views;
import dev.storyfolk.network.Network;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

public class NpcEditorScreen extends Screen {
    private static final String[] LABELS = {"name", "title", "skin", "health", "damage", "speed", "radius",
            "scale", "respawn", "barks"};

    private final Views.Editor data;
    private final NpcProfile profile;
    private final List<EditBox> boxes = new ArrayList<>();
    private boolean confirmDelete;
    private int left;
    private int top;

    public NpcEditorScreen(Views.Editor data) {
        super(Component.translatable("storyfolk.editor"));
        this.data = data;
        this.profile = data.profile;
    }

    @Override
    protected void init() {
        left = width / 2 - 155;
        top = Math.max(0, height / 2 - 120);
        boxes.clear();
        confirmDelete = false;

        // ліва колонка: поля
        box(0, profile.name, 48, v -> profile.name = v);
        box(1, profile.title, 48, v -> profile.title = v);
        box(2, profile.skin, 128, v -> profile.skin = v);
        number(3, profile.health, v -> profile.health = v);
        number(4, profile.damage, v -> profile.damage = v);
        number(5, profile.speed, v -> profile.speed = v);
        number(6, profile.wanderRadius, v -> profile.wanderRadius = (int) v);
        number(7, profile.scale, v -> profile.scale = v);
        number(8, profile.respawnSeconds, v -> profile.respawnSeconds = (int) v);
        box(9, profile.barks, 600, v -> profile.barks = v);

        // права колонка: перемикачі
        cycle(0, "behavior", NpcProfile.BEHAVIORS, () -> profile.behavior, v -> profile.behavior = v);
        cycle(1, "dialogue", withNone(data.dialogues), () -> profile.dialogue, v -> profile.dialogue = v);
        button(left + 156, row(2), 154, Component.translatable("storyfolk.editor.dialogue_edit"), b -> editDialogue());
        cycle(3, "shop", withNone(data.shops), () -> profile.shop, v -> profile.shop = v);
        cycle(4, "faction", withNone(data.factions), () -> profile.faction, v -> profile.faction = v);
        toggle(left + 156, row(5), 154, "invulnerable",
                () -> profile.invulnerable, () -> profile.invulnerable = !profile.invulnerable);
        toggle(left + 156, row(6), 154, "monsters",
                () -> profile.fightsMonsters, () -> profile.fightsMonsters = !profile.fightsMonsters);
        toggle(left + 156, row(7), 154, "retaliates",
                () -> profile.retaliates, () -> profile.retaliates = !profile.retaliates);
        toggle(left + 156, row(8), 154, "slim", () -> profile.slim, () -> profile.slim = !profile.slim);

        button(left, row(10), 154, Component.translatable("storyfolk.editor.equipment"),
                b -> send(true, false, false));
        button(left + 156, row(10), 154, Component.translatable("storyfolk.editor.clear_patrol"),
                b -> send(false, false, true));

        button(left, row(11), 154, Component.translatable("storyfolk.editor.save"), b -> {
            send(false, false, false);
            onClose();
        });
        button(left + 156, row(11), 76, Component.translatable("storyfolk.editor.delete"), b -> {
            if (!confirmDelete) {
                confirmDelete = true;
                b.setMessage(Component.translatable("storyfolk.editor.confirm"));
            } else {
                send(false, true, false);
                onClose();
            }
        });
        button(left + 234, row(11), 76, Component.translatable("gui.cancel"), b -> onClose());
    }

    private void editDialogue() {
        Views.DialogueFile file = new Views.DialogueFile();
        file.id = profile.dialogue.isEmpty() ? "dialogue_" + data.entityId : profile.dialogue;
        profile.dialogue = file.id;
        send(false, false, false);
        Network.toServer("dlg_open", file);
    }

    private int row(int index) {
        return top + 15 + index * 18;
    }

    private void box(int row, String value, int max, Consumer<String> setter) {
        int boxWidth = row == 9 ? 238 : 78;
        EditBox box = new EditBox(font, left + 72, row(row) + 1, boxWidth, 15,
                Component.translatable("storyfolk.editor." + LABELS[row]));
        box.setMaxLength(max);
        box.setValue(value);
        box.moveCursorToStart();
        box.setResponder(setter);
        boxes.add(box);
        addRenderableWidget(box);
    }

    private void number(int row, double value, DoubleConsumer setter) {
        String text = value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
        box(row, text, 8, typed -> {
            try {
                setter.accept(Double.parseDouble(typed.replace(',', '.')));
            } catch (NumberFormatException ignored) {
                // поки гравець друкує, залишаємо старе значення
            }
        });
    }

    private void button(int x, int y, int buttonWidth, Component text, Button.OnPress action) {
        addRenderableWidget(Button.builder(text, action).bounds(x, y, buttonWidth, 17).build());
    }

    private static List<String> withNone(List<String> values) {
        List<String> result = new ArrayList<>();
        result.add("");
        result.addAll(values);
        return result;
    }

    private static Component cycleText(String key, String value) {
        Component shown;
        if ("behavior".equals(key)) shown = Component.translatable("storyfolk.behavior." + value);
        else shown = Component.literal(value.isEmpty() ? "-" : value);
        return Component.translatable("storyfolk.editor." + key, shown);
    }

    private void cycle(int row, String key, List<String> values, Supplier<String> get, Consumer<String> set) {
        button(left + 156, row(row), 154, cycleText(key, get.get()), b -> {
            set.accept(values.get((values.indexOf(get.get()) + 1) % values.size()));
            b.setMessage(cycleText(key, get.get()));
        });
    }

    private static Component toggleText(String key, boolean value) {
        return Component.translatable("storyfolk.editor." + key,
                Component.translatable(value ? "options.on" : "options.off"));
    }

    private void toggle(int x, int y, int buttonWidth, String key, BooleanSupplier get, Runnable flip) {
        button(x, y, buttonWidth, toggleText(key, get.getAsBoolean()), b -> {
            flip.run();
            b.setMessage(toggleText(key, get.getAsBoolean()));
        });
    }

    private void send(boolean copyEquipment, boolean delete, boolean clearPatrol) {
        Views.Save save = new Views.Save();
        save.entityId = data.entityId;
        save.profile = profile;
        save.copyEquipment = copyEquipment;
        save.delete = delete;
        save.clearPatrol = clearPatrol;
        Network.toServer("save", save);
    }

    @Override
    public void tick() {
        boxes.forEach(EditBox::tick);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.fill(left - 6, top, left + 316, row(12) + 2, 0xF0151515);
        graphics.drawCenteredString(font, title, width / 2, top + 4, 0xFFD700);
        for (int i = 0; i < LABELS.length; i++) {
            graphics.drawString(font, Component.translatable("storyfolk.editor." + LABELS[i]),
                    left, row(i) + 5, 0xC0C0C0);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
