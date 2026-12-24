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

/** Редактор NPC з вкладками: вигляд, характеристики, ШІ, інвентар, додатково, світ. */
public class NpcEditorScreen extends Screen {
    public static final int DISPLAY = 0;
    public static final int STATS = 1;
    public static final int AI = 2;
    public static final int ADVANCED = 4;
    public static final int GLOBAL = 5;
    public static final int RESISTS = 6;
    private static final int INVENTORY = 3;
    private static final String[] TABS = {"display", "stats", "ai", "inventory", "advanced", "global"};

    private record Label(String key, int x, int y) {
    }

    private final Views.Editor data;
    private final NpcProfile profile;
    private final List<EditBox> boxes = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private int tab = DISPLAY;
    private boolean confirmDelete;
    private String template = "";
    private int left;
    private int top;

    public NpcEditorScreen(Views.Editor data) {
        super(Component.translatable("storyfolk.editor"));
        this.data = data;
        this.profile = data.profile;
    }

    public void showTab(int next) {
        tab = next;
        rebuildWidgets();
    }

    @Override
    protected void init() {
        left = width / 2 - 180;
        top = Math.max(0, height / 2 - 118);
        boxes.clear();
        labels.clear();
        confirmDelete = false;

        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            Button button = button(left + i % 4 * 90, top + 3 + i / 4 * 18, 88, text("tab." + TABS[i]), b -> {
                if (index == INVENTORY) openInventory();
                else showTab(index);
            });
            button.active = tab != i && !(i == STATS && tab == RESISTS);
        }
        button(left + 180, top + 21, 88, text("delete"), b -> {
            if (!confirmDelete) {
                confirmDelete = true;
                b.setMessage(text("confirm"));
            } else {
                send(false, true, false, false);
                onClose();
            }
        });
        button(left + 270, top + 21, 88, text("close"), b -> onClose());

        switch (tab) {
            case STATS -> stats();
            case RESISTS -> resists();
            case AI -> ai();
            case ADVANCED -> advanced();
            case GLOBAL -> global();
            default -> display();
        }

        button(left + 90, row(8) + 2, 178, text("save"), b -> {
            send(false, false, false, false);
            onClose();
        });
    }

    private void display() {
        field(0, 0, "name", profile.name, 48, v -> profile.name = v);
        field(0, 1, "title", profile.title, 48, v -> profile.title = v);
        field(0, 2, "skin", profile.skin, 128, v -> profile.skin = v);
        number(0, 3, "scale", profile.scale, v -> profile.scale = v);
        toggle(1, 0, "slim", () -> profile.slim, () -> profile.slim = !profile.slim);
        toggle(1, 1, "show_name", () -> profile.showName, () -> profile.showName = !profile.showName);
        toggle(1, 2, "glowing", () -> profile.glowing, () -> profile.glowing = !profile.glowing);
        toggle(1, 3, "invisible", () -> profile.invisible, () -> profile.invisible = !profile.invisible);
    }

    private void stats() {
        number(0, 0, "health", profile.health, v -> profile.health = v);
        number(0, 1, "regen", profile.regen, v -> profile.regen = v);
        number(0, 2, "combat_regen", profile.combatRegen, v -> profile.combatRegen = v);
        number(0, 3, "aggro", profile.aggroRange, v -> profile.aggroRange = v);
        number(0, 4, "respawn", profile.respawnSeconds, v -> profile.respawnSeconds = (int) v);
        number(0, 5, "xp", profile.xp, v -> profile.xp = (int) v);
        number(1, 0, "damage", profile.damage, v -> profile.damage = v);
        number(1, 1, "melee_delay", profile.meleeDelay, v -> profile.meleeDelay = (int) v);
        number(1, 2, "melee_reach", profile.meleeReach, v -> profile.meleeReach = v);
        number(1, 3, "knockback", profile.knockback, v -> profile.knockback = v);
        number(1, 4, "ranged_delay", profile.rangedDelay, v -> profile.rangedDelay = (int) v);
        number(1, 5, "ranged_spread", profile.rangedSpread, v -> profile.rangedSpread = v);
        button(left + 90, row(6), 178, text("resists"), b -> showTab(RESISTS));
    }

    private void resists() {
        number(0, 0, "knockback_resist", profile.knockbackResist, v -> profile.knockbackResist = v);
        number(0, 1, "arrow_resist", profile.arrowResist, v -> profile.arrowResist = v);
        number(0, 2, "melee_resist", profile.meleeResist, v -> profile.meleeResist = v);
        number(0, 3, "explosion_resist", profile.explosionResist, v -> profile.explosionResist = v);
        toggle(1, 0, "invulnerable", () -> profile.invulnerable, () -> profile.invulnerable = !profile.invulnerable);
        toggle(1, 1, "fire", () -> profile.fireImmune, () -> profile.fireImmune = !profile.fireImmune);
        toggle(1, 2, "fall", () -> profile.fallImmune, () -> profile.fallImmune = !profile.fallImmune);
        toggle(1, 3, "drown", () -> profile.drownImmune, () -> profile.drownImmune = !profile.drownImmune);
        toggle(1, 4, "potion", () -> profile.potionImmune, () -> profile.potionImmune = !profile.potionImmune);
        button(left + 90, row(6), 178, text("back"), b -> showTab(STATS));
    }

    private void ai() {
        cycle(0, 0, "behavior", "behavior", NpcProfile.BEHAVIORS, () -> profile.behavior, v -> profile.behavior = v);
        cycle(0, 1, "on_attack", "on_attack", NpcProfile.ON_ATTACK,
                () -> profile.onAttack, v -> profile.onAttack = v);
        cycle(0, 2, "animation", "animation", NpcProfile.ANIMATIONS,
                () -> profile.animation, v -> profile.animation = v);
        toggle(0, 3, "monsters", () -> profile.fightsMonsters,
                () -> profile.fightsMonsters = !profile.fightsMonsters);
        number(1, 0, "speed", profile.speed, v -> profile.speed = v);
        number(1, 1, "radius", profile.wanderRadius, v -> profile.wanderRadius = (int) v);
        toggle(1, 2, "doors", () -> profile.openDoors, () -> profile.openDoors = !profile.openDoors);
        toggle(1, 3, "swim", () -> profile.swim, () -> profile.swim = !profile.swim);
        toggle(1, 4, "look", () -> profile.lookAtPlayers, () -> profile.lookAtPlayers = !profile.lookAtPlayers);
        button(left + 90, row(6), 178, text("clear_patrol"), b -> send(false, false, true, false));
    }

    private void advanced() {
        cycle(0, 0, "dialogue", null, withNone(data.dialogues), () -> profile.dialogue, v -> profile.dialogue = v);
        button(left + 182, row(0), 178, text("dialogue_edit"), b -> editDialogue());
        cycle(0, 1, "shop", null, withNone(data.shops), () -> profile.shop, v -> profile.shop = v);
        cycle(1, 1, "faction", null, withNone(data.factions), () -> profile.faction, v -> profile.faction = v);
        cycle(0, 2, "job", "job", NpcProfile.JOBS, () -> profile.job, v -> profile.job = v);
        wide(3, "barks", profile.barks, v -> profile.barks = v);
        wide(4, "interact_lines", profile.interactLines, v -> profile.interactLines = v);
        wide(5, "attack_lines", profile.attackLines, v -> profile.attackLines = v);
        wide(6, "kill_lines", profile.killLines, v -> profile.killLines = v);
        wide(7, "death_lines", profile.deathLines, v -> profile.deathLines = v);
    }

    private void global() {
        button(left + 90, row(1), 178, text("dialogue_edit"), b -> editDialogue());
        field(0, 3, "template_name", template, 32, v -> template = v);
        button(left + 182, row(3), 178, text("template_save"), b -> {
            String name = template.replaceAll("[^a-z0-9_]", "");
            if (name.isEmpty() || minecraft == null || minecraft.player == null) return;
            send(false, false, false, false);
            minecraft.player.connection.sendCommand("storyfolk template save " + name);
        });
        button(left + 90, row(5), 178, text("reload"), b -> {
            if (minecraft != null && minecraft.player != null) {
                minecraft.player.connection.sendCommand("storyfolk reload");
            }
        });
    }

    private void openInventory() {
        // сервер збереже зміни й відкриє екран інвентарю замість цього
        send(false, false, false, true);
    }

    private void editDialogue() {
        Views.DialogueFile file = new Views.DialogueFile();
        file.id = profile.dialogue.isEmpty() ? "dialogue_" + data.entityId : profile.dialogue;
        profile.dialogue = file.id;
        send(false, false, false, false);
        Network.toServer("dlg_open", file);
    }

    private static Component text(String key) {
        return Component.translatable("storyfolk.editor." + key);
    }

    private int row(int index) {
        return top + 42 + index * 19;
    }

    private int column(int index) {
        return left + index * 182;
    }

    private void field(int column, int row, String key, String value, int max, Consumer<String> setter) {
        labels.add(new Label(key, column(column), row(row) + 5));
        edit(column(column) + 80, row(row) + 1, 97, key, value, max, setter);
    }

    private void wide(int row, String key, String value, Consumer<String> setter) {
        labels.add(new Label(key, left, row(row) + 5));
        edit(left + 92, row(row) + 1, 267, key, value, 600, setter);
    }

    private void edit(int x, int y, int boxWidth, String key, String value, int max, Consumer<String> setter) {
        EditBox box = new EditBox(font, x, y, boxWidth, 15, text(key));
        box.setMaxLength(max);
        box.setValue(value);
        box.moveCursorToStart();
        box.setResponder(setter);
        boxes.add(box);
        addRenderableWidget(box);
    }

    private void number(int column, int row, String key, double value, DoubleConsumer setter) {
        String shown = value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
        field(column, row, key, shown, 8, typed -> {
            try {
                setter.accept(Double.parseDouble(typed.replace(',', '.')));
            } catch (NumberFormatException ignored) {
                // поки гравець друкує, залишаємо старе значення
            }
        });
    }

    private Button button(int x, int y, int buttonWidth, Component caption, Button.OnPress action) {
        return addRenderableWidget(Button.builder(caption, action).bounds(x, y, buttonWidth, 17).build());
    }

    private static List<String> withNone(List<String> values) {
        List<String> result = new ArrayList<>();
        result.add("");
        result.addAll(values);
        return result;
    }

    /** prefix != null - значення перекладається як storyfolk.prefix.VALUE. */
    private static Component cycleText(String key, String prefix, String value) {
        Component shown = prefix != null ? Component.translatable("storyfolk." + prefix + "." + value)
                : Component.literal(value.isEmpty() ? "-" : value);
        return Component.translatable("storyfolk.editor." + key, shown);
    }

    private void cycle(int column, int row, String key, String prefix, List<String> values,
                       Supplier<String> get, Consumer<String> set) {
        button(column(column), row(row), 178, cycleText(key, prefix, get.get()), b -> {
            set.accept(values.get((values.indexOf(get.get()) + 1) % values.size()));
            b.setMessage(cycleText(key, prefix, get.get()));
        });
    }

    private static Component toggleText(String key, boolean value) {
        return Component.translatable("storyfolk.editor." + key,
                Component.translatable(value ? "options.on" : "options.off"));
    }

    private void toggle(int column, int row, String key, BooleanSupplier get, Runnable flip) {
        button(column(column), row(row), 178, toggleText(key, get.getAsBoolean()), b -> {
            flip.run();
            b.setMessage(toggleText(key, get.getAsBoolean()));
        });
    }

    private void send(boolean copyEquipment, boolean delete, boolean clearPatrol, boolean openInventory) {
        Views.Save save = new Views.Save();
        save.entityId = data.entityId;
        save.profile = profile;
        save.copyEquipment = copyEquipment;
        save.delete = delete;
        save.clearPatrol = clearPatrol;
        save.openInventory = openInventory;
        Network.toServer("save", save);
    }

    @Override
    public void tick() {
        boxes.forEach(EditBox::tick);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.fill(left - 5, top, left + 365, row(9) + 4, 0xF0151515);
        for (Label label : labels) graphics.drawString(font, text(label.key()), label.x(), label.y(), 0xC0C0C0);
        if (tab == GLOBAL) graphics.drawCenteredString(font, text("hint_global"), width / 2, row(0) + 5, 0x909090);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
