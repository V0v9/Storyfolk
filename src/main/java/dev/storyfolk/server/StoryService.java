package dev.storyfolk.server;

import dev.storyfolk.Json;
import dev.storyfolk.StoryFolk;
import dev.storyfolk.core.Action;
import dev.storyfolk.core.Dialogue;
import dev.storyfolk.core.Faction;
import dev.storyfolk.core.GameContext;
import dev.storyfolk.core.NpcProfile;
import dev.storyfolk.core.PlayerState;
import dev.storyfolk.core.Quest;
import dev.storyfolk.core.Rules;
import dev.storyfolk.core.Shop;
import dev.storyfolk.core.Views;
import dev.storyfolk.entity.NpcEntity;
import dev.storyfolk.menu.NpcInventoryMenu;
import dev.storyfolk.item.NpcWandItem;
import dev.storyfolk.network.Network;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Уся ігрова логіка на сервері. Клієнту тут не довіряємо: кожна дія перевіряється. */
public final class StoryService {
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, String> SENT_JOURNALS = new HashMap<>();

    private static final class Session {
        private final int npcId;
        private String dialogue;
        private String node;
        private String shop;

        private Session(int npcId) {
            this.npcId = npcId;
        }
    }

    private StoryService() {
    }

    // ---------- стан гравця ----------

    public static PlayerState state(ServerPlayer player) {
        return StoryData.get(player.server).player(player.getUUID());
    }

    private static void changed(ServerPlayer player) {
        StoryData.get(player.server).setDirty();
    }

    private static Rules rules(ServerPlayer player) {
        return new Rules(ContentManager.quests(), ContentManager.factions(), state(player), context(player));
    }

    private static GameContext context(ServerPlayer player) {
        return new GameContext() {
            @Override
            public int countItem(String itemId) {
                Item item = item(itemId);
                return item == null ? 0 : player.getInventory().countItem(item);
            }

            @Override
            public int level() {
                return player.experienceLevel;
            }

            @Override
            public boolean isDay() {
                return player.level().getDayTime() % 24000L < 13000L;
            }

            @Override
            public long nowSeconds() {
                return player.level().getGameTime() / 20L;
            }
        };
    }

    public static boolean isHostile(ServerPlayer player, String faction) {
        return !faction.isEmpty() && state(player).isHostile(faction, ContentManager.factions());
    }

    // ---------- пакети від клієнта ----------

    public static void handle(ServerPlayer player, String op, String json) {
        try {
            switch (op) {
                case "save" -> save(player, Json.GSON.fromJson(json, Views.Save.class));
                case "choose" -> choose(player, Json.GSON.fromJson(json, Views.Pick.class).index);
                case "buy" -> buy(player, Json.GSON.fromJson(json, Views.Pick.class).index);
                case "close" -> end(player);
                case "dlg_open" -> openDialogueEditor(player, Json.GSON.fromJson(json, Views.DialogueFile.class));
                case "dlg_save" -> saveDialogue(player, Json.GSON.fromJson(json, Views.DialogueFile.class));
                default -> StoryFolk.LOGGER.warn("Невідомий пакет {}", op);
            }
        } catch (RuntimeException e) {
            StoryFolk.LOGGER.warn("Помилка пакета {} від {}", op, player.getGameProfile().getName(), e);
        }
    }

    // ---------- редактор ----------

    public static void openEditor(ServerPlayer player, NpcEntity npc) {
        Views.Editor view = new Views.Editor();
        view.entityId = npc.getId();
        view.profile = npc.profile();
        view.dialogues = new ArrayList<>(ContentManager.dialogues().keySet());
        view.shops = new ArrayList<>(ContentManager.shops().keySet());
        view.factions = new ArrayList<>(ContentManager.factions().keySet());
        Network.toPlayer(player, "editor", view);
    }

    private static void save(ServerPlayer player, Views.Save request) {
        if (request == null || !NpcWandItem.canEdit(player)) return;
        NpcEntity npc = npcFor(player, request.entityId, 16.0D);
        if (npc == null) return;
        if (request.delete) {
            npc.discard();
            return;
        }
        if (request.profile != null) {
            NpcProfile next = request.profile.sanitize();
            NpcProfile old = npc.profile();
            // точки задає паличка, а не редактор
            next.home = old.home;
            next.work = old.work;
            next.patrol = old.patrol;
            // інвентар змінюється лише через свій екран
            next.equipment = old.equipment;
            next.drops = old.drops;
            next.dropChances = old.dropChances;
            if (request.clearPatrol) next.patrol.clear();
            next.followPlayer = "FOLLOW".equals(next.behavior) ? player.getUUID().toString() : "";
            npc.setProfile(next);
        }
        if (request.copyEquipment) npc.copyEquipment(player);
        if (request.openInventory) NpcInventoryMenu.open(player, npc);
    }

    private static NpcEntity npcFor(ServerPlayer player, int id, double range) {
        if (player.serverLevel().getEntity(id) instanceof NpcEntity npc && npc.isAlive()
                && player.distanceToSqr(npc) <= range * range) {
            return npc;
        }
        return null;
    }

    // Діалог може містити команди з повними правами, тому тут потрібен оператор, а не лише творчий режим.
    private static boolean mayWrite(ServerPlayer player) {
        if (player.hasPermissions(2)) return true;
        player.sendSystemMessage(Component.translatable("storyfolk.dialogue.no_permission"));
        return false;
    }

    private static void openDialogueEditor(ServerPlayer player, Views.DialogueFile request) {
        if (request == null || !mayWrite(player) || !ContentManager.validId(request.id)) return;
        request.dialogue = ContentManager.dialogues().get(request.id);
        Network.toPlayer(player, "dlg", request);
    }

    private static void saveDialogue(ServerPlayer player, Views.DialogueFile request) {
        if (request == null || !mayWrite(player)) return;
        List<String> problems = ContentManager.saveDialogue(request.id, request.dialogue);
        if (problems.isEmpty()) {
            player.sendSystemMessage(Component.translatable("storyfolk.dialogue.saved", request.id));
        } else {
            problems.forEach(problem -> player.sendSystemMessage(Component.literal(problem)));
        }
    }

    // ---------- діалоги ----------

    public static void interact(ServerPlayer player, NpcEntity npc) {
        NpcProfile profile = npc.profile();
        if (isHostile(player, profile.faction)) {
            player.displayClientMessage(Component.translatable("storyfolk.hostile"), true);
            return;
        }
        record(player, "talk", profile.dialogue);
        Session session = new Session(npc.getId());
        SESSIONS.put(player.getUUID(), session);
        Dialogue dialogue = ContentManager.dialogues().get(profile.dialogue);
        if (dialogue != null) {
            npc.startTalking(player);
            session.dialogue = profile.dialogue;
            enter(player, npc, session, entryNode(player, dialogue));
        } else if (ContentManager.shops().containsKey(profile.shop)) {
            npc.startTalking(player);
            openShop(player, session, profile.shop);
        } else {
            npc.sayRandom();
        }
    }

    private static String entryNode(ServerPlayer player, Dialogue dialogue) {
        Rules rules = rules(player);
        for (Dialogue.Entry entry : dialogue.entries) {
            if (rules.test(entry.conditions)) return entry.node;
        }
        return dialogue.start;
    }

    private static void enter(ServerPlayer player, NpcEntity npc, Session session, String nodeId) {
        Dialogue dialogue = ContentManager.dialogues().get(session.dialogue);
        Dialogue.Node node = dialogue == null ? null : dialogue.nodes.get(nodeId);
        if (node == null) {
            close(player);
            return;
        }
        session.node = nodeId;
        String shop = run(player, npc, node.actions);
        if (shop != null) {
            openShop(player, session, shop);
            return;
        }
        Rules rules = rules(player);
        Views.Talk talk = new Views.Talk();
        talk.name = npc.profile().name;
        talk.title = npc.profile().title;
        talk.text = fill(node.text, player, npc);
        for (int i = 0; i < node.options.size(); i++) {
            Dialogue.Option option = node.options.get(i);
            if (!rules.test(option.conditions)) continue;
            Views.Choice choice = new Views.Choice();
            choice.index = i;
            choice.text = fill(option.text, player, npc);
            talk.choices.add(choice);
        }
        Network.toPlayer(player, "talk", talk);
    }

    private static void choose(ServerPlayer player, int index) {
        Session session = SESSIONS.get(player.getUUID());
        NpcEntity npc = session == null ? null : npcFor(player, session.npcId, 8.0D);
        if (npc == null || session.dialogue == null || session.shop != null) return;
        Dialogue dialogue = ContentManager.dialogues().get(session.dialogue);
        Dialogue.Node node = dialogue == null ? null : dialogue.nodes.get(session.node);
        if (node == null || index < 0 || index >= node.options.size()) return;
        Dialogue.Option option = node.options.get(index);
        if (!rules(player).test(option.conditions)) return;
        String shop = run(player, npc, option.actions);
        if (shop != null) openShop(player, session, shop);
        else if (option.next != null && !option.next.isEmpty()) enter(player, npc, session, option.next);
        else close(player);
    }

    private static void end(ServerPlayer player) {
        Session session = SESSIONS.remove(player.getUUID());
        if (session != null && player.serverLevel().getEntity(session.npcId) instanceof NpcEntity npc) {
            npc.stopTalking();
        }
    }

    private static void close(ServerPlayer player) {
        end(player);
        Network.toPlayer(player, "close", new Views.Pick());
    }

    private static String fill(String text, ServerPlayer player, NpcEntity npc) {
        if (text == null) return "";
        return text.replace("{player}", player.getGameProfile().getName())
                .replace("{npc}", npc.profile().name);
    }

    // ---------- дії ----------

    /** Виконує дії по черзі. Повертає id магазину, якщо його треба відкрити. */
    private static String run(ServerPlayer player, NpcEntity npc, List<Action> actions) {
        String shop = null;
        if (actions == null) return null;
        changed(player);
        for (Action action : actions) {
            if (action == null || action.type == null) continue;
            switch (action.type) {
                case "give_item" -> give(player, action.id, action.amount);
                case "take_item" -> {
                    // якщо предметів бракує, решта дій не виконується
                    if (!take(player, action.id, action.amount)) return null;
                }
                case "start_quest" -> startQuest(player, action.id);
                case "finish_quest" -> finishQuest(player, npc, action.id);
                case "set_flag" -> state(player).flags.add(action.id);
                case "clear_flag" -> state(player).flags.remove(action.id);
                case "reputation" -> state(player).addReputation(action.id, action.amount, ContentManager.factions());
                case "xp" -> player.giveExperiencePoints(action.amount);
                case "message" -> player.sendSystemMessage(Component.literal(fill(action.value, player, npc)));
                case "command" -> command(player, action.value);
                case "open_shop" -> shop = action.id;
                case "follow" -> {
                    npc.profile().behavior = "FOLLOW";
                    npc.profile().followPlayer = player.getUUID().toString();
                }
                case "stay" -> npc.profile().behavior = "STAY";
                case "wander" -> npc.profile().behavior = "WANDER";
                default -> StoryFolk.LOGGER.warn("Невідома дія {}", action.type);
            }
        }
        return shop;
    }

    private static void command(ServerPlayer player, String command) {
        if (command == null || command.isBlank()) return;
        MinecraftServer server = player.server;
        server.getCommands().performPrefixedCommand(
                player.createCommandSourceStack().withPermission(4).withSuppressedOutput(),
                command.replace("{player}", player.getGameProfile().getName()));
    }

    private static Item item(String id) {
        ResourceLocation key = id == null ? null : ResourceLocation.tryParse(id);
        Item item = key == null ? null : ForgeRegistries.ITEMS.getValue(key);
        return item == Items.AIR ? null : item;
    }

    private static void give(ServerPlayer player, String id, int amount) {
        Item item = item(id);
        if (item == null) return;
        int left = Math.min(amount, 2304);
        while (left > 0) {
            ItemStack stack = new ItemStack(item);
            int count = Math.min(left, stack.getMaxStackSize());
            stack.setCount(count);
            left -= count;
            player.getInventory().add(stack);
            if (!stack.isEmpty()) player.drop(stack, false);
        }
    }

    private static boolean take(ServerPlayer player, String id, int amount) {
        Item item = item(id);
        Inventory inventory = player.getInventory();
        if (item == null || amount < 0 || inventory.countItem(item) < amount) return false;
        int left = amount;
        for (int i = 0; i < inventory.getContainerSize() && left > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(item)) {
                int count = Math.min(left, stack.getCount());
                stack.shrink(count);
                left -= count;
            }
        }
        inventory.setChanged();
        return true;
    }

    // ---------- квести ----------

    private static void startQuest(ServerPlayer player, String id) {
        if (rules(player).start(id)) {
            player.sendSystemMessage(Component.translatable("storyfolk.quest.started",
                    ContentManager.quests().get(id).title));
        }
    }

    private static void finishQuest(ServerPlayer player, NpcEntity npc, String id) {
        Rules rules = rules(player);
        if (rules.status(id) != Rules.Status.READY) return;
        Quest quest = ContentManager.quests().get(id);
        Map<String, Integer> items = rules.itemsToTake(quest);
        rules.complete(id);
        items.forEach((item, count) -> take(player, item, count));
        run(player, npc, quest.rewards);
        player.sendSystemMessage(Component.translatable("storyfolk.quest.completed", quest.title));
    }

    public static void record(ServerPlayer player, String type, String target) {
        List<String> lines = rules(player).record(type, target);
        if (lines.isEmpty()) return;
        changed(player);
        player.displayClientMessage(Component.literal(String.join(", ", lines)), true);
    }

    public static void killedNpc(ServerPlayer player, NpcEntity npc) {
        String id = npc.profile().faction;
        Faction faction = id.isEmpty() ? null : ContentManager.factions().get(id);
        if (faction == null) return;
        state(player).addReputation(id, -faction.killPenalty, ContentManager.factions());
        changed(player);
    }

    /** Раз на секунду: цілі "visit" та оновлення журналу. */
    public static void tick(ServerPlayer player) {
        checkVisits(player);
        Views.Journal journal = journal(player);
        String json = Json.GSON.toJson(journal);
        if (!json.equals(SENT_JOURNALS.put(player.getUUID(), json))) {
            Network.toPlayer(player, "journal", journal);
        }
    }

    public static void forget(UUID player) {
        SESSIONS.remove(player);
        SENT_JOURNALS.remove(player);
    }

    private static void checkVisits(ServerPlayer player) {
        List<String> reached = new ArrayList<>();
        state(player).quests.forEach((id, progress) -> {
            Quest quest = ContentManager.quests().get(id);
            if (quest == null || !progress.active) return;
            for (int i = 0; i < quest.objectives.size(); i++) {
                Quest.Objective o = quest.objectives.get(i);
                int done = i < progress.counts.length ? progress.counts[i] : 0;
                if ("visit".equals(o.type) && done < Rules.required(o)
                        && player.distanceToSqr(o.x + 0.5D, o.y, o.z + 0.5D) <= (double) o.radius * o.radius) {
                    reached.add(o.target);
                }
            }
        });
        reached.forEach(target -> record(player, "visit", target));
    }

    private static Views.Journal journal(ServerPlayer player) {
        Views.Journal view = new Views.Journal();
        Rules rules = rules(player);
        PlayerState state = state(player);
        state.quests.forEach((id, progress) -> {
            Quest quest = ContentManager.quests().get(id);
            if (quest == null || (!progress.active && !progress.done)) return;
            Views.Entry entry = new Views.Entry();
            entry.title = quest.title;
            entry.description = quest.description;
            entry.done = !progress.active;
            entry.ready = rules.status(id) == Rules.Status.READY;
            if (progress.active) {
                for (int i = 0; i < quest.objectives.size(); i++) {
                    Quest.Objective o = quest.objectives.get(i);
                    entry.lines.add(Rules.label(o) + ": " + rules.current(quest, progress, i)
                            + "/" + Rules.required(o));
                }
            }
            view.quests.add(entry);
        });
        view.quests.sort(Comparator.comparing((Views.Entry e) -> e.done));
        ContentManager.factions().forEach((id, faction) -> view.reputation.add(
                (faction.name.isEmpty() ? id : faction.name) + ": "
                        + state.reputation(id, ContentManager.factions())));
        return view;
    }

    // ---------- магазин ----------

    private static void openShop(ServerPlayer player, Session session, String shopId) {
        Shop shop = ContentManager.shops().get(shopId);
        if (shop == null) {
            close(player);
            return;
        }
        session.shop = shopId;
        PlayerState state = state(player);
        resetDay(player, state);
        Rules rules = rules(player);
        int reputation = state.reputation(shop.faction, ContentManager.factions());
        Views.Store view = new Views.Store();
        view.title = shop.title;
        for (int i = 0; i < shop.trades.size(); i++) {
            Shop.Trade trade = shop.trades.get(i);
            if (!rules.test(trade.conditions)) continue;
            Views.Offer offer = new Views.Offer();
            offer.index = i;
            offer.item = trade.item;
            offer.count = trade.count;
            offer.priceItem = trade.priceItem;
            offer.price = shop.priceFor(trade, reputation);
            if (trade.dailyLimit > 0) {
                offer.left = Math.max(0, trade.dailyLimit - state.bought.getOrDefault(shopId + "#" + i, 0));
            }
            view.offers.add(offer);
        }
        Network.toPlayer(player, "shop", view);
    }

    private static void buy(ServerPlayer player, int index) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || session.shop == null || npcFor(player, session.npcId, 8.0D) == null) return;
        Shop shop = ContentManager.shops().get(session.shop);
        if (shop == null || index < 0 || index >= shop.trades.size()) return;
        Shop.Trade trade = shop.trades.get(index);
        if (!rules(player).test(trade.conditions) || item(trade.item) == null) return;
        PlayerState state = state(player);
        resetDay(player, state);
        String key = session.shop + "#" + index;
        int bought = state.bought.getOrDefault(key, 0);
        if (trade.dailyLimit > 0 && bought >= trade.dailyLimit) return;
        int price = shop.priceFor(trade, state.reputation(shop.faction, ContentManager.factions()));
        if (!take(player, trade.priceItem, price)) {
            player.displayClientMessage(Component.translatable("storyfolk.shop.no_money"), true);
            return;
        }
        give(player, trade.item, trade.count);
        state.bought.put(key, bought + 1);
        changed(player);
        openShop(player, session, session.shop);
    }

    private static void resetDay(ServerPlayer player, PlayerState state) {
        long day = player.level().getDayTime() / 24000L;
        if (state.shopDay != day) {
            state.shopDay = day;
            state.bought.clear();
            changed(player);
        }
    }
}
