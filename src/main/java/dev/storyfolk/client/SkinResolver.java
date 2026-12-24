package dev.storyfolk.client;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.authlib.properties.Property;
import dev.storyfolk.entity.NpcEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.resources.ResourceLocation;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Скін: нік гравця або шлях до текстури з ресурспаку (namespace:path.png). */
public final class SkinResolver {
    private static final ResourceLocation DEFAULT = new ResourceLocation("textures/entity/player/wide/steve.png");
    private static final String[] RANDOM = {"steve", "alex", "ari", "efe", "kai", "makena", "noor", "sunny", "zuri"};
    private static final Map<String, ResourceLocation> CACHE = new HashMap<>();

    private SkinResolver() {
    }

    public static ResourceLocation resolve(NpcEntity npc) {
        String skin = npc.skin();
        if (skin.contains(":")) {
            ResourceLocation path = ResourceLocation.tryParse(skin);
            return path == null ? DEFAULT : path;
        }
        String texture = npc.skinTexture();
        if (skin.isEmpty()) {
            // без заданого скіна кожен NPC виглядає по-своєму
            String look = RANDOM[Math.floorMod(npc.getUUID().hashCode(), RANDOM.length)];
            String arms = npc.slim() ? "slim" : "wide";
            return new ResourceLocation("textures/entity/player/" + arms + "/" + look + ".png");
        }
        if (texture.isEmpty()) return DEFAULT;
        return CACHE.computeIfAbsent(texture, SkinResolver::download);
    }

    private static ResourceLocation download(String texture) {
        GameProfile profile = new GameProfile(
                UUID.nameUUIDFromBytes(texture.getBytes(StandardCharsets.UTF_8)), "storyfolk");
        profile.getProperties().put("textures", new Property("textures", texture));
        SkinManager skins = Minecraft.getInstance().getSkinManager();
        MinecraftProfileTexture skin = skins.getInsecureSkinInformation(profile)
                .get(MinecraftProfileTexture.Type.SKIN);
        return skin == null ? DEFAULT : skins.registerTexture(skin, MinecraftProfileTexture.Type.SKIN);
    }
}
