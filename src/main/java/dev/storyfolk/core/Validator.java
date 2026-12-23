package dev.storyfolk.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Знаходить помилки в JSON-файлах, щоб показати їх адміну. */
public final class Validator {
    private static final Set<String> CONDITIONS = Set.of("flag", "quest", "item", "reputation", "level", "time");
    private static final Set<String> ACTIONS = Set.of("give_item", "take_item", "start_quest", "finish_quest",
            "set_flag", "clear_flag", "reputation", "xp", "message", "command", "open_shop", "follow", "stay", "wander");
    private static final Set<String> OBJECTIVES = Set.of("kill", "collect", "talk", "visit");

    private Validator() {
    }

    public static List<String> checkDialogue(Dialogue d) {
        List<String> errors = new ArrayList<>();
        if (d.nodes == null || d.nodes.isEmpty()) {
            errors.add("немає жодного вузла в \"nodes\"");
            return errors;
        }
        if (d.start == null || !d.nodes.containsKey(d.start)) errors.add("вузол start \"" + d.start + "\" не існує");
        if (d.entries == null) {
            errors.add("\"entries\" не може бути null");
        } else {
            for (Dialogue.Entry e : d.entries) {
                if (e == null) {
                    errors.add("порожній запис в entries (зайва кома?)");
                    continue;
                }
                if (e.node == null || !d.nodes.containsKey(e.node)) errors.add("entries: вузол \"" + e.node + "\" не існує");
                conditions(e.conditions, errors);
            }
        }
        for (Map.Entry<String, Dialogue.Node> entry : d.nodes.entrySet()) {
            Dialogue.Node node = entry.getValue();
            String where = "вузол " + entry.getKey();
            if (node == null || node.text == null || node.options == null) {
                errors.add(where + ": немає text або options");
                continue;
            }
            actions(node.actions, errors);
            for (Dialogue.Option o : node.options) {
                if (o == null || o.text == null) {
                    errors.add(where + ": порожній варіант відповіді (зайва кома?)");
                    continue;
                }
                if (o.next != null && !o.next.isEmpty() && !d.nodes.containsKey(o.next)) {
                    errors.add(where + ": next \"" + o.next + "\" не існує");
                }
                conditions(o.conditions, errors);
                actions(o.actions, errors);
            }
        }
        return errors;
    }

    public static List<String> checkQuest(Quest q) {
        List<String> errors = new ArrayList<>();
        if (q.title == null || q.description == null) errors.add("title і description не можуть бути null");
        if (q.objectives == null || q.objectives.isEmpty()) {
            errors.add("немає цілей (objectives)");
        } else {
            for (Quest.Objective o : q.objectives) {
                if (o == null || o.type == null || !OBJECTIVES.contains(o.type)) {
                    errors.add("невідомий тип цілі: " + (o == null ? "null" : o.type));
                } else if (o.target == null || o.target.isEmpty()) {
                    errors.add("ціль без target");
                }
            }
        }
        conditions(q.requires, errors);
        actions(q.rewards, errors);
        return errors;
    }

    public static List<String> checkShop(Shop s) {
        List<String> errors = new ArrayList<>();
        if (s.title == null) errors.add("title не може бути null");
        if (s.trades == null) {
            errors.add("немає списку trades");
            return errors;
        }
        for (Shop.Trade t : s.trades) {
            if (t == null || t.item == null || t.priceItem == null) {
                errors.add("товар без item або priceItem");
                continue;
            }
            if (t.count < 1 || t.price < 1) errors.add(t.item + ": count і price мають бути більші за 0");
            conditions(t.conditions, errors);
        }
        return errors;
    }

    private static void conditions(List<Condition> list, List<String> errors) {
        if (list == null) return;
        for (Condition c : list) {
            if (c == null || c.type == null || !CONDITIONS.contains(c.type)) {
                errors.add("невідома умова: " + (c == null ? "null" : c.type));
            }
        }
    }

    private static void actions(List<Action> list, List<String> errors) {
        if (list == null) return;
        for (Action a : list) {
            if (a == null || a.type == null || !ACTIONS.contains(a.type)) {
                errors.add("невідома дія: " + (a == null ? "null" : a.type));
            }
        }
    }
}
