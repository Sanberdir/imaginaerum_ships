
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.StripShipBlockPayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipPicker;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.AxeItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        value = Dist.CLIENT
)
public final class ShipStripInputHandler {

    private ShipStripInputHandler() {}

    @SubscribeEvent
    public static void onInteraction(
            InputEvent.InteractionKeyMappingTriggered event
    ) {
        if (!event.isUseItem()) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null || minecraft.level == null) return;

        if (!(minecraft.player.getMainHandItem().getItem() instanceof AxeItem)) {
            return;
        }

        double reach = minecraft.player.blockInteractionRange() + 2.0;

        ShipPicker.Hit hit = ShipPicker.pick(minecraft.player, reach);

        if (hit == null) return;

        ShipEntity ship = hit.ship();

        PacketDistributor.sendToServer(
                new StripShipBlockPayload(ship.getId(), hit.pos())
        );

        event.setCanceled(true);
    }
}
