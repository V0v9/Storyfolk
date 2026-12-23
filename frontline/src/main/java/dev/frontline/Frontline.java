package dev.frontline;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

@Mod(Frontline.MODID)
public class Frontline {
    public static final String MODID = "frontline";

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    private static final List<RegistryObject<? extends Item>> ALL = new ArrayList<>();

    public static final RegistryObject<Item> RIFLE_AMMO = ammo("rifle_ammo");
    public static final RegistryObject<Item> PISTOL_AMMO = ammo("pistol_ammo");
    public static final RegistryObject<Item> SHELL = ammo("shotgun_shell");
    public static final RegistryObject<Item> SNIPER_AMMO = ammo("sniper_ammo");

    static {
        // шкода, затримка (тіки), магазин, перезарядка, дальність, розкид, дріб, авто, віддача, зум
        gun("m4a1", new GunItem.Stats(5, 2, 30, 45, 80, 0.020, 1, true, 0.9F, 0.7F), RIFLE_AMMO);
        gun("ak47", new GunItem.Stats(7, 3, 30, 50, 75, 0.028, 1, true, 1.5F, 0.7F), RIFLE_AMMO);
        gun("mp5", new GunItem.Stats(4, 2, 30, 40, 45, 0.035, 1, true, 0.6F, 0.8F), PISTOL_AMMO);
        gun("m1911", new GunItem.Stats(6, 5, 7, 30, 40, 0.020, 1, false, 1.4F, 0.85F), PISTOL_AMMO);
        gun("m870", new GunItem.Stats(3, 18, 6, 60, 24, 0.090, 8, false, 4.0F, 0.85F), SHELL);
        gun("awm", new GunItem.Stats(26, 30, 5, 70, 160, 0.001, 1, false, 5.0F, 0.2F), SNIPER_AMMO);
    }

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.frontline"))
                    .icon(() -> new ItemStack(RIFLE_AMMO.get()))
                    .displayItems((parameters, output) -> ALL.forEach(item -> output.accept(item.get())))
                    .build());

    public enum Command { FIRE, RELOAD }

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(MODID, "main"), () -> "1", "1"::equals, "1"::equals);

    private static RegistryObject<Item> ammo(String name) {
        RegistryObject<Item> item = ITEMS.register(name, () -> new Item(new Item.Properties()));
        ALL.add(item);
        return item;
    }

    private static void gun(String name, GunItem.Stats stats, Supplier<Item> ammo) {
        ALL.add(ITEMS.register(name, () -> new GunItem(new Item.Properties().stacksTo(1), stats, ammo)));
    }

    public Frontline() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        TABS.register(bus);
        CHANNEL.registerMessage(0, Command.class, (command, buf) -> buf.writeEnum(command),
                (FriendlyByteBuf buf) -> buf.readEnum(Command.class), Frontline::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    private static void handle(Command command, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null || !player.isAlive() || player.isSpectator()) return;
            ItemStack stack = player.getMainHandItem();
            if (stack.getItem() instanceof GunItem gun) {
                if (command == Command.FIRE) gun.fire(player, stack);
                else gun.reload(player, stack);
            }
        });
        context.setPacketHandled(true);
    }
}
