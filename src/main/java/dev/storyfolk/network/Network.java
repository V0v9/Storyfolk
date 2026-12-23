package dev.storyfolk.network;

import dev.storyfolk.Json;
import dev.storyfolk.StoryFolk;
import dev.storyfolk.client.ClientPackets;
import dev.storyfolk.server.StoryService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

/** Один тип пакета: назва операції та JSON. */
public final class Network {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(StoryFolk.MODID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    public record Packet(String op, String json) {
    }

    private Network() {
    }

    public static void register() {
        CHANNEL.registerMessage(0, Packet.class, Network::encode, Network::decode, Network::handle);
    }

    private static void encode(Packet packet, FriendlyByteBuf buf) {
        buf.writeUtf(packet.op(), 32);
        buf.writeByteArray(packet.json().getBytes(StandardCharsets.UTF_8));
    }

    private static Packet decode(FriendlyByteBuf buf) {
        String op = buf.readUtf(32);
        return new Packet(op, new String(buf.readByteArray(1 << 20), StandardCharsets.UTF_8));
    }

    private static void handle(Packet packet, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer sender = context.getSender();
            if (sender != null) {
                StoryService.handle(sender, packet.op(), packet.json());
            } else {
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPackets.handle(packet.op(), packet.json()));
            }
        });
        context.setPacketHandled(true);
    }

    public static void toPlayer(ServerPlayer player, String op, Object payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Packet(op, Json.GSON.toJson(payload)));
    }

    public static void toServer(String op, Object payload) {
        CHANNEL.sendToServer(new Packet(op, Json.GSON.toJson(payload)));
    }
}
