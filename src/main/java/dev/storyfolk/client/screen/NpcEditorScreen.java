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
    private static final String[] LABELS = {"name", "title", "skin", "health", "damage", "speed", "radius", "barks"};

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

        box(0, 78, profile.name, 48, v -> profile.name = v);
        box(1, 78, profile.title, 48, v -> profile.title = v);
        box(2, 78, profile.skin, 128, v -> profile.skin = v);
        number(3, profile.health, v -> profile.health = v);
        number(4, profile.damage, v -> profile.damage = v);
        number(5, profile.speed, v -> profile.speed = v);
        number(6, profile.wanderRadius, v -> profile.wanderRadius = (int) v);
        box(7, 238, profile.barks, 600, v -> profile.barks = v);

        cycle(0, "behavior", NpcProfile.BEHAVIORS, () -> profile.behavior, v -> profile.behavior = v);
        cycle(1, "dialogue", withNone(data.dialogues), () -> profile.dialogue, v -> profile.dialogue = v);
        cycle(2, "shop", withNone(data.shops), () -> profile.shop, v -> profile.shop = v);
        cycle(3, "faction", withNone(data.factions), () -> profile.faction, v -> profile.faction = v);
        toggle(left + 156, row(4), 154, "invulnerable",
                () -> profile.invulnerable, () -> profile.invulnerable = !profile.invulnerable);
        toggle(left + 156, row(5), 154, "monsters",
                () -> profile.fightsMonsters, () -> profile.fightsMonsters = !profile.fightsMonsters);
        toggle(left + 156, row(6), 154, "retaliates",
                () -> profile.retaliates, () -> profile.retaliates = !profile.retaliates);

        small(0, "scale", profile.scale, v -> profile.scale = v);
        small(1, "respawn", profile.respawnSeconds, v -> profile.respawnSeconds = (int) v);
        toggle(left, row(8), 90, "slim", () -> profile.slim, () -> profile.slim = !profile.slim);
        button(left + 93, row(8), 124, Component.translatable("storyfolk.editor.equipment"),
                b -> send(true, false, false));
        button(left + 220, row(8), 90, Component.translatable("storyfolk.editor.clear_patrol"),
                b -> send(false, false, true));

        button(left, row(10), 310, Component.translatable("storyfolk.editor.dialogue_edit"), b -> editDialogue());

        button(left, row(9), 154, Component.translatable("storyfolk.editor.save"), b -> {
            send(false, false, false);
            onClose();
        });
        button(left + 156, row(9), 76, Component.translatable("storyfolk.editor.delete"), b -> {
            if (!confirmDelete) {
                confirmDelete = true;
                b.setMessage(Component.translatable("storyfolk.editor.confirm"));
            } else {
                send(false, true, false);
                onClose();
            }
        });
        button(left + 234, row(9), 76, Component.translatable("gui.cancel"), b -> onClose());
    }

    /** Два короткі поля поряд з "Радіус" не вміщуються, тому вони вузькі під кнопками. */
    private void small(int column, String key, double value, DoubleConsumer setter) {
        int x = left + 156 + column * 78;
        String text = value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
        EditBox box = new EditBox(font, x + 46, row(11), 28, 16,
                Component.translatable("storyfolk.editor." + key));
        box.setMaxLength(5);
        box.setValue(text);
        box.setResponder(typed -> {
            try {
                setter.accept(Double.parseDouble(typed.replace(',', '.')));
            } catch (NumberFormatException ignored) {
                // чекаємо, доки гравець допише число
            }
        });
        boxes.add(box);
        addRenderableWidget(box);
    }

    private void editDialogue() {
        Views.DialogueFile file = new Views.DialogueFile();
        file.id = profile.dialogue.isEmpty() ? "dialogue_" + data.entityId : profile.dialogue;
        profile.dialogue = file.id;
        send(false, false, false);
        Network.toServer("dlg_open", file);
    }

    private int row(int index) {
        return top + 14 + index * 19;
    }

    private void box(int row, int boxWidth, String value, int max, Consumer<String> setter) {
        EditBox box = new EditBox(font, left + 72, row(row) + 1, boxWidth, 16,
                Component.translatable("storyfolk.editor." + LABELS[row]));
        box.setMaxLength(max);
        box.setValue(value);
        box.setResponder(setter);
        boxes.add(box);
        addRenderableWidget(box);
    }

    private void number(int row, double value, DoubleConsumer setter) {
        String text = value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
        box(row, 78, text, 8, typed -> {
            try {
                setter.accept(Double.parseDouble(typed.replace(',', '.')));
            } catch (NumberFormatException ignored) {
                // поки гравець друкує, залишаємо старе значення
            }
        });
    }

    private void button(int x, int y, int buttonWidth, Component text, Button.OnPress action) {
        addRenderableWidget(Button.builder(text, action).bounds(x, y, buttonWidth, 18).build());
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
        graphics.drawCenteredString(font, title, width / 2, top + 4, 0xFFFFFF);
        for (int i = 0; i < LABELS.length; i++) {
            graphics.drawString(font, Component.translatable("storyfolk.editor." + LABELS[i]),
                    left, row(i) + 6, 0xC0C0C0);
        }
        graphics.drawString(font, Component.translatable("storyfolk.editor.scale"), left + 156, row(11) + 5, 0xC0C0C0);
        graphics.drawString(font, Component.translatable("storyfolk.editor.respawn"), left + 234, row(11) + 5, 0xC0C0C0);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
