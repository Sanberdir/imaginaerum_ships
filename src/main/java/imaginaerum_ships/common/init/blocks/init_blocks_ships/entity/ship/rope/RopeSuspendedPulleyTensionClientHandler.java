package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;

import net.minecraft.world.InteractionResult;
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
public final class RopeSuspendedPulleyTensionClientHandler {

    private RopeSuspendedPulleyTensionClientHandler() {}
    private static final int PACKET_INTERVAL = 3;
    private static long lastPacketTick = Long.MIN_VALUE;
    private static boolean trySend(Player player) {
        if (player == null
                || !player.getMainHandItem().isEmpty()
                || !player.getOffhandItem().isEmpty()) {
            return false;
        }

        RopePulleyPlacement.PulleyHit hit =
                RopePulleyPlacement.findNearestSuspendedPulley(
                        player.level(),
                        player
                );

        if (hit == null) return false;

// Не отправляем несколько пакетов от одного клика.
        long currentTick = player.level().getGameTime();

        if (lastPacketTick == Long.MIN_VALUE
                || currentTick - lastPacketTick >= PACKET_INTERVAL) {

            lastPacketTick = currentTick;

            float delta = player.isShiftKeyDown() ? 1.0f : -1.0f;

            PacketDistributor.sendToServer(
                    new AdjustSuspendedPulleySlackPayload(delta)
            );
        }

        return true;
    }

    @SubscribeEvent
    public static void onRightClickBlock(
            PlayerInteractEvent.RightClickBlock event
    ) {
        if (trySend(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent
    public static void onRightClickEmpty(
            PlayerInteractEvent.RightClickEmpty event
    ) {
        trySend(event.getEntity());
    }
}