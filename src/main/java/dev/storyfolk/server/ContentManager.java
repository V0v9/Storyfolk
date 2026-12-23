package dev.storyfolk.server;

import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import dev.storyfolk.Json;
import dev.storyfolk.StoryFolk;
import dev.storyfolk.core.Dialogue;
import dev.storyfolk.core.Faction;
import dev.storyfolk.core.NpcProfile;
import dev.storyfolk.core.Quest;
import dev.storyfolk.core.Shop;
import dev.storyfolk.core.Validator;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

/** Читає діалоги, квести, магазини та фракції з config/storyfolk. */
public final class ContentManager {
    private static final String[] EXAMPLES = {
            "factions.json", "dialogues/elder.json", "dialogues/trader.json",
            "quests/zombie_hunt.json", "quests/baker_order.json", "shops/market.json"
    };

    private static Map<String, Dialogue> dialogues = new LinkedHashMap<>();
    private static Map<String, Quest> quests = new LinkedHashMap<>();
    private static Map<String, Shop> shops = new LinkedHashMap<>();
    private static Map<String, Faction> factions = new LinkedHashMap<>();

    private ContentManager() {
    }

    public static Map<String, Dialogue> dialogues() {
        return dialogues;
    }

    public static Map<String, Quest> quests() {
        return quests;
    }

    public static Map<String, Shop> shops() {
        return shops;
    }

    public static Map<String, Faction> factions() {
        return factions;
    }

    private static Path root() {
        return FMLPaths.CONFIGDIR.get().resolve(StoryFolk.MODID);
    }

    /** Перечитує всі файли. Повертає список помилок. */
    public static List<String> reload() {
        List<String> errors = new ArrayList<>();
        try {
            installExamples();
        } catch (IOException e) {
            errors.add("приклади: " + e.getMessage());
        }
        dialogues = loadFolder("dialogues", Dialogue.class, Validator::checkDialogue, errors);
        quests = loadFolder("quests", Quest.class, Validator::checkQuest, errors);
        shops = loadFolder("shops", Shop.class, Validator::checkShop, errors);
        factions = loadFactions(errors);
        return errors;
    }

    private static void installExamples() throws IOException {
        if (Files.exists(root())) return;
        for (String name : EXAMPLES) {
            Path target = root().resolve(name);
            Files.createDirectories(target.getParent());
            try (InputStream in = ContentManager.class.getResourceAsStream("/storyfolk_examples/" + name)) {
                if (in != null) Files.copy(in, target);
            }
        }
    }

    private static <T> Map<String, T> loadFolder(String folder, Class<T> type,
                                                 Function<T, List<String>> check, List<String> errors) {
        Map<String, T> result = new LinkedHashMap<>();
        Path dir = root().resolve(folder);
        if (!Files.isDirectory(dir)) return result;
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                String id = file.getFileName().toString().replaceFirst("\\.json$", "");
                try {
                    T value = Json.GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), type);
                    List<String> problems = value == null ? List.of("файл порожній") : check.apply(value);
                    if (problems.isEmpty()) result.put(id, value);
                    else problems.forEach(p -> errors.add(folder + "/" + id + ": " + p));
                } catch (IOException | JsonParseException e) {
                    errors.add(folder + "/" + id + ": " + e.getMessage());
                }
            }
        } catch (IOException e) {
            errors.add(folder + ": " + e.getMessage());
        }
        return result;
    }

    private static Map<String, Faction> loadFactions(List<String> errors) {
        Path file = root().resolve("factions.json");
        Map<String, Faction> result = new LinkedHashMap<>();
        if (!Files.exists(file)) return result;
        try {
            Map<String, Faction> read = Json.GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8),
                    new TypeToken<Map<String, Faction>>() {
                    }.getType());
            if (read != null) {
                read.forEach((id, faction) -> {
                    if (faction != null && faction.name != null) result.put(id, faction);
                    else errors.add("factions.json: помилка у фракції " + id);
                });
            }
        } catch (IOException | JsonParseException e) {
            errors.add("factions.json: " + e.getMessage());
        }
        return result;
    }

    public static boolean validId(String id) {
        return id != null && id.matches("[a-z0-9_\\-]{1,40}");
    }

    /** Записує діалог з ігрового редактора. Повертає список помилок. */
    public static List<String> saveDialogue(String id, Dialogue dialogue) {
        if (!validId(id)) return List.of("id: лише a-z, 0-9, _ та -");
        if (dialogue == null) return List.of("порожній діалог");
        List<String> problems = Validator.checkDialogue(dialogue);
        if (!problems.isEmpty()) return problems;
        try {
            Path file = root().resolve("dialogues").resolve(id + ".json");
            Files.createDirectories(file.getParent());
            Files.writeString(file, Json.GSON.toJson(dialogue), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return List.of(String.valueOf(e.getMessage()));
        }
        dialogues.put(id, dialogue);
        return List.of();
    }

    private static Path template(String name) {
        if (!name.matches("[A-Za-z0-9_\\-]{1,40}")) return null;
        return root().resolve("templates").resolve(name + ".json");
    }

    public static boolean saveTemplate(String name, NpcProfile profile) {
        Path file = template(name);
        if (file == null) return false;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, Json.GSON.toJson(profile), StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            StoryFolk.LOGGER.error("Не вдалося зберегти шаблон {}", name, e);
            return false;
        }
    }

    public static NpcProfile loadTemplate(String name) {
        Path file = template(name);
        if (file == null || !Files.exists(file)) return null;
        try {
            NpcProfile profile = Json.GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), NpcProfile.class);
            return profile == null ? null : profile.sanitize();
        } catch (IOException | JsonParseException e) {
            StoryFolk.LOGGER.error("Не вдалося прочитати шаблон {}", name, e);
            return null;
        }
    }

    public static List<String> templates() {
        Path dir = root().resolve("templates");
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }
}
