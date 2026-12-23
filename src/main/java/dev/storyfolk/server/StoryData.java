package dev.storyfolk.server;

import dev.storyfolk.Json;
import dev.storyfolk.StoryFolk;
import dev.storyfolk.core.PlayerState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Прогрес гравців, зберігається разом зі світом. */
public class StoryData extends SavedData {
    private final Map<UUID, PlayerState> players = new HashMap<>();

    public static StoryData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(StoryData::load, StoryData::new, "storyfolk_players");
    }

    private static StoryData load(CompoundTag tag) {
        StoryData data = new StoryData();
        for (String key : tag.getAllKeys()) {
            try {
                String json = new String(tag.getByteArray(key), StandardCharsets.UTF_8);
                PlayerState state = Json.GSON.fromJson(json, PlayerState.class);
                if (state != null) data.players.put(UUID.fromString(key), state);
            } catch (RuntimeException e) {
                StoryFolk.LOGGER.error("Пошкоджений запис гравця {}", key, e);
            }
        }
        return data;
    }

    public PlayerState player(UUID id) {
        return players.computeIfAbsent(id, key -> new PlayerState());
    }

    public void reset(UUID id) {
        players.remove(id);
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        players.forEach((id, state) ->
                tag.putByteArray(id.toString(), Json.GSON.toJson(state).getBytes(StandardCharsets.UTF_8)));
        return tag;
    }
}
