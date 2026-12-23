package dev.storyfolk;

import com.mojang.logging.LogUtils;
import dev.storyfolk.network.Network;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(StoryFolk.MODID)
public class StoryFolk {
    public static final String MODID = "storyfolk";
    public static final Logger LOGGER = LogUtils.getLogger();

    public StoryFolk() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModRegistry.register(bus);
        bus.addListener(ModRegistry::attributes);
        Network.register();
    }
}
