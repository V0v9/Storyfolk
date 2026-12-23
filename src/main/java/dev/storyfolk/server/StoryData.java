package dev.storyfolk.server;

import dev.storyfolk.Json;
import dev.storyfolk.StoryFolk;
import dev.storyfolk.core.PlayerState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import dev.storyfolk.core.NpcProfile;
import dev.storyfolk.entity.NpcEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Прогрес гравців, зберігається разом зі світом. */
public class StoryData extends SavedData {
    private final Map<UUID, PlayerState> players = new HashMap<>();
    private final List<CompoundTag> respawns = new ArrayList<>();

    public void scheduleRespawn(ServerLevel level, NpcProfile profile) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Dimension", level.dimension().location().toString());
        tag.putLong("Time", level.getServer().overworld().getGameTime() + profile.respawnSeconds * 20L);
        tag.putByteArray("Profile", Json.GSON.toJson(profile).getBytes(StandardCharsets.UTF_8));
        respawns.add(tag);
        setDirty();
    }

    /** Відроджує NPC, чий час настав і чиє місце зараз завантажене. */
    public void tickRespawns(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        Iterator<CompoundTag> iterator = respawns.iterator();
        while (iterator.hasNext()) {
            CompoundTag tag = iterator.next();
            if (tag.getLong("Time") > now) continue;
            ResourceLocation id = ResourceLocation.tryParse(tag.getString("Dimension"));
            ServerLevel level = id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
            NpcProfile profile = Json.GSON.fromJson(
                    new String(tag.getByteArray("Profile"), StandardCharsets.UTF_8), NpcProfile.class);
            if (level == null || profile == null || profile.sanitize().home == null) {
                iterator.remove();
                setDirty();
                continue;
            }
            BlockPos pos = new BlockPos(profile.home[0], profile.home[1], profile.home[2]);
            if (!level.isLoaded(pos)) continue;
            NpcEntity npc = NpcEntity.spawn(level, pos, 0.0F, profile);
            if (npc != null) {
                iterator.remove();
                setDirty();
            }
        }
    }

    public static StoryData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(StoryData::load, StoryData::new, "storyfolk_players");
    }

    private static StoryData load(CompoundTag tag) {
        StoryData data = new StoryData();
        ListTag list = tag.getList("Respawns", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) data.respawns.add(list.getCompound(i));
        for (String key : tag.getAllKeys()) {
            if ("Respawns".equals(key)) continue;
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
        ListTag list = new ListTag();
        list.addAll(respawns);
        tag.put("Respawns", list);
        return tag;
    }
}
