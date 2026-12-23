package dev.storyfolk.client;

import dev.storyfolk.Json;
import dev.storyfolk.client.screen.DialogueEditorScreen;
import dev.storyfolk.client.screen.DialogueScreen;
import dev.storyfolk.client.screen.NpcEditorScreen;
import dev.storyfolk.client.screen.ShopScreen;
import dev.storyfolk.core.Views;
import net.minecraft.client.Minecraft;

public final class ClientPackets {
    public static Views.Journal journal = new Views.Journal();

    private ClientPackets() {
    }

    public static void reset() {
        journal = new Views.Journal();
    }

    public static void handle(String op, String json) {
        Minecraft minecraft = Minecraft.getInstance();
        switch (op) {
            case "editor" -> minecraft.setScreen(new NpcEditorScreen(Json.GSON.fromJson(json, Views.Editor.class)));
            case "dlg" -> minecraft.setScreen(new DialogueEditorScreen(
                    Json.GSON.fromJson(json, Views.DialogueFile.class)));
            case "talk" -> minecraft.setScreen(new DialogueScreen(Json.GSON.fromJson(json, Views.Talk.class)));
            case "shop" -> {
                Views.Store store = Json.GSON.fromJson(json, Views.Store.class);
                if (minecraft.screen instanceof ShopScreen shop) shop.update(store);
                else minecraft.setScreen(new ShopScreen(store));
            }
            case "journal" -> journal = Json.GSON.fromJson(json, Views.Journal.class);
            case "close" -> {
                if (minecraft.screen instanceof DialogueScreen || minecraft.screen instanceof ShopScreen) {
                    minecraft.setScreen(null);
                }
            }
            default -> {
            }
        }
    }
}
