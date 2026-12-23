package dev.storyfolk.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Dialogue {
    public String start = "start";
    public List<Entry> entries = new ArrayList<>();
    public Map<String, Node> nodes = new LinkedHashMap<>();

    /** Перший запис, умови якого виконані, визначає початкову репліку. */
    public static class Entry {
        public List<Condition> conditions = new ArrayList<>();
        public String node;
    }

    public static class Node {
        public String text = "";
        public List<Action> actions = new ArrayList<>();
        public List<Option> options = new ArrayList<>();
    }

    public static class Option {
        public String text = "...";
        public List<Condition> conditions = new ArrayList<>();
        public List<Action> actions = new ArrayList<>();
        public String next;
    }
}
