package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.render;

import imaginaerum_ships.ImaginaerumShips;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.InitEntitiesShips;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        bus = EventBusSubscriber.Bus.MOD,
        value = Dist.CLIENT
)
public final class ShipRenderRegistration {

    private ShipRenderRegistration() {}

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(
                InitEntitiesShips.SHIP.get(),
                ShipRenderer::new
        );
        event.registerEntityRenderer(InitEntitiesShips.SHIP_PART.get(), NoopRenderer::new);
    }
}