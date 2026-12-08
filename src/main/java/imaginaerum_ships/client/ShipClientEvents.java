package imaginaerum_ships.client;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship.collision.ShipCollision;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID, value = Dist.CLIENT)
public final class ShipClientEvents {

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof LocalPlayer player) {
            ShipCollision.process(player);
        }
    }
}