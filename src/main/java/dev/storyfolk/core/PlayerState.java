package dev.storyfolk.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Прогрес одного гравця. */
public class PlayerState {
    public Set<String> flags = new HashSet<>();
    public Map<String, Integer> reputation = new HashMap<>();
    public Map<String, QuestProgress> quests = new LinkedHashMap<>();
    public Map<String, Integer> bought = new HashMap<>();
    public long shopDay = -1;

    public static class QuestProgress {
        public boolean active;
        public boolean done;
        public long completedAt;
        public int[] counts = new int[0];
    }

    public int reputation(String faction, Map<String, Faction> factions) {
        if (faction == null || faction.isEmpty()) return 0;
        Integer value = reputation.get(faction);
        if (value != null) return value;
        Faction f = factions.get(faction);
        return f == null ? 0 : f.start;
    }

    public void addReputation(String faction, int delta, Map<String, Faction> factions) {
        if (faction == null || faction.isEmpty()) return;
        int next = reputation(faction, factions) + delta;
        reputation.put(faction, Math.max(-1000, Math.min(1000, next)));
    }

    public boolean isHostile(String faction, Map<String, Faction> factions) {
        if (faction == null || faction.isEmpty()) return false;
        Faction f = factions.get(faction);
        return f != null && reputation(faction, factions) < f.hostileBelow;
    }
}
