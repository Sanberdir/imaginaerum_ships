package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;

import net.minecraft.world.entity.player.Player;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        value = Dist.CLIENT
)
public final class RopeShearsClientHandler {

    private RopeShearsClientHandler() {}

    @SubscribeEvent
    public static void onLeftClickEmpty(PlayerInteractEvent.LeftClickEmpty event) {
        Player player = event.getEntity();

        if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty())
            return;

        PacketDistributor.sendToServer(RemoveSuspendedPulleyPayload.INSTANCE);
    }
}