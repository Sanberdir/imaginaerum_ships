package imaginaerum_ships;

import imaginaerum_ships.common.init.blocks.InitBlocksShips.InitBlocksShips;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.InitBlockEntitiesShips;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.InitEntitiesShips;
import imaginaerum_ships.common.init.entity.EntityShips;
import imaginaerum_ships.common.init.item.InitItemsShips;
import imaginaerum_ships.common.init.tab_menu.TabShips;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;

// The value here should match an entry in the META-INF/neoforge.mods.toml file
@Mod(ImaginaerumShips.MOD_ID)
public class ImaginaerumShips {
    // Define mod id in a common place for everything to reference
    public static final String MOD_ID = "imaginaerum_ships";

    public ImaginaerumShips(IEventBus modEventBus, ModContainer modContainer) {
        // Register the commonSetup method for modloading
        modEventBus.addListener(this::commonSetup);
        InitBlocksShips.BLOCKS.register(modEventBus);
        InitItemsShips.ITEMS.register(modEventBus);
        TabShips.CREATIVE_MODE_TAB.register(modEventBus);
        EntityShips.ENTITIES.register(modEventBus);
        InitBlockEntitiesShips.BLOCK_ENTITIES.register(modEventBus);
        InitEntitiesShips.ENTITIES.register(modEventBus);
        NeoForge.EVENT_BUS.register(this);
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {

    }


    // You can use SubscribeEvent and let the Event Bus discover methods to call
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {

    }

    // You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
    @EventBusSubscriber(modid = MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents {
        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {

        }
    }
}
