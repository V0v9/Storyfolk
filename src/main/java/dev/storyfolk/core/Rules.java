package dev.storyfolk.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Перевірка умов і перебіг квестів. */
public final class Rules {
    public enum Status { NONE, ACTIVE, READY, DONE }

    private final Map<String, Quest> quests;
    private final Map<String, Faction> factions;
    private final PlayerState state;
    private final GameContext game;

    public Rules(Map<String, Quest> quests, Map<String, Faction> factions, PlayerState state, GameContext game) {
        this.quests = quests;
        this.factions = factions;
        this.state = state;
        this.game = game;
    }

    public boolean test(List<Condition> conditions) {
        if (conditions == null) return true;
        for (Condition condition : conditions) {
            if (!test(condition)) return false;
        }
        return true;
    }

    private boolean test(Condition c) {
        if (c == null || c.type == null) return false;
        boolean result;
        switch (c.type) {
            case "flag" -> result = state.flags.contains(c.id);
            case "quest" -> result = status(c.id).name().equalsIgnoreCase(c.value);
            case "item" -> result = game.countItem(c.id) >= c.amount;
            case "reputation" -> result = state.reputation(c.id, factions) >= c.amount;
            case "level" -> result = game.level() >= c.amount;
            case "time" -> result = game.isDay() == "day".equalsIgnoreCase(c.value);
            default -> {
                return false; // невідома умова нічого не відкриває, навіть із "not"
            }
        }
        return c.not != result;
    }

    public Status status(String id) {
        if (id == null) return Status.NONE;
        Quest quest = quests.get(id);
        PlayerState.QuestProgress progress = state.quests.get(id);
        if (quest == null || progress == null) return Status.NONE;
        if (progress.active) return isComplete(quest, progress) ? Status.READY : Status.ACTIVE;
        if (progress.done && (!quest.repeatable || game.nowSeconds() - progress.completedAt < quest.cooldownSeconds)) {
            return Status.DONE;
        }
        return Status.NONE;
    }

    public int current(Quest quest, PlayerState.QuestProgress progress, int index) {
        Quest.Objective o = quest.objectives.get(index);
        int have;
        if ("collect".equals(o.type)) {
            have = game.countItem(o.target);
        } else {
            have = index < progress.counts.length ? progress.counts[index] : 0;
        }
        return Math.min(have, required(o));
    }

    public static int required(Quest.Objective o) {
        return Math.max(1, o.count);
    }

    public static String label(Quest.Objective o) {
        return o.text != null && !o.text.isEmpty() ? o.text : o.type + " " + o.target;
    }

    /** Скільки яких предметів забрати під час здачі квесту. */
    public Map<String, Integer> itemsToTake(Quest quest) {
        Map<String, Integer> needed = new LinkedHashMap<>();
        for (Quest.Objective o : quest.objectives) {
            if ("collect".equals(o.type)) needed.merge(o.target, required(o), Integer::sum);
        }
        return needed;
    }

    private boolean isComplete(Quest quest, PlayerState.QuestProgress progress) {
        for (int i = 0; i < quest.objectives.size(); i++) {
            Quest.Objective o = quest.objectives.get(i);
            if (!"collect".equals(o.type) && current(quest, progress, i) < required(o)) return false;
        }
        for (Map.Entry<String, Integer> e : itemsToTake(quest).entrySet()) {
            if (game.countItem(e.getKey()) < e.getValue()) return false;
        }
        return true;
    }

    public boolean start(String id) {
        if (id == null) return false;
        Quest quest = quests.get(id);
        if (quest == null || status(id) != Status.NONE || !test(quest.requires)) return false;
        PlayerState.QuestProgress progress = new PlayerState.QuestProgress();
        progress.active = true;
        progress.counts = new int[quest.objectives.size()];
        state.quests.put(id, progress);
        return true;
    }

    /** Позначає квест зданим. Предмети й нагороди видає той, хто викликає. */
    public boolean complete(String id) {
        if (status(id) != Status.READY) return false;
        PlayerState.QuestProgress progress = state.quests.get(id);
        progress.active = false;
        progress.done = true;
        progress.completedAt = game.nowSeconds();
        return true;
    }

    /** Подія "kill", "talk" чи "visit". Повертає рядки прогресу, що змінилися. */
    public List<String> record(String type, String target) {
        List<String> changed = new ArrayList<>();
        Map<String, PlayerState.QuestProgress> snapshot = new HashMap<>(state.quests);
        for (Map.Entry<String, PlayerState.QuestProgress> e : snapshot.entrySet()) {
            Quest quest = quests.get(e.getKey());
            PlayerState.QuestProgress progress = e.getValue();
            if (quest == null || !progress.active) continue;
            if (progress.counts.length != quest.objectives.size()) {
                progress.counts = Arrays.copyOf(progress.counts, quest.objectives.size());
            }
            for (int i = 0; i < quest.objectives.size(); i++) {
                Quest.Objective o = quest.objectives.get(i);
                if (type.equals(o.type) && target.equals(o.target) && progress.counts[i] < required(o)) {
                    progress.counts[i]++;
                    changed.add(label(o) + " " + progress.counts[i] + "/" + required(o));
                }
            }
        }
        return changed;
    }
}
