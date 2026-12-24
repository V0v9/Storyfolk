package dev.storyfolk.core;

import java.util.ArrayList;
import java.util.List;

/** Дані, що передаються між сервером і клієнтом. */
public final class Views {
    private Views() {
    }

    public static class Editor {
        public int entityId;
        public NpcProfile profile;
        public List<String> dialogues = new ArrayList<>();
        public List<String> shops = new ArrayList<>();
        public List<String> factions = new ArrayList<>();
    }

    public static class Save {
        public int entityId;
        public NpcProfile profile;
        public boolean copyEquipment;
        public boolean openInventory;
        public boolean clearPatrol;
        public boolean delete;
    }

    public static class DialogueFile {
        public String id = "";
        public Dialogue dialogue;
    }

    public static class Talk {
        public String name = "";
        public String title = "";
        public String text = "";
        public List<Choice> choices = new ArrayList<>();
    }

    public static class Choice {
        public int index;
        public String text = "";
    }

    public static class Pick {
        public int index;
    }

    public static class Store {
        public String title = "";
        public List<Offer> offers = new ArrayList<>();
    }

    public static class Offer {
        public int index;
        public String item;
        public int count;
        public String priceItem;
        public int price;
        public int left = -1;
    }

    public static class Journal {
        public List<Entry> quests = new ArrayList<>();
        public List<String> reputation = new ArrayList<>();
    }

    public static class Entry {
        public String title = "";
        public String description = "";
        public boolean ready;
        public boolean done;
        public List<String> lines = new ArrayList<>();
    }
}
