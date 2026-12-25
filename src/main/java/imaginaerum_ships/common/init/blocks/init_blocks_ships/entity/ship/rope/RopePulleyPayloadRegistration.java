package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;

import net.minecraft.server.level.ServerPlayer;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.network.handling.IPayloadContext;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        bus = EventBusSubscriber.Bus.MOD
)
public final class RopePulleyPayloadRegistration {

    private RopePulleyPayloadRegistration() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {

        PayloadRegistrar registrar = event.registrar("1");

        registrar.playToClient(
                RopePulleySyncPayload.TYPE,
                RopePulleySyncPayload.STREAM_CODEC,
                RopePulleyPayloadRegistration::handleSync
        );

        registrar.playToServer(
                RopePulleyPlacePayload.TYPE,
                RopePulleyPlacePayload.STREAM_CODEC,
                RopePulleyPayloadRegistration::handlePlace
        );
    }

    private static void handleSync(
            RopePulleySyncPayload payload,
            IPayloadContext context
    ) {
        context.enqueueWork(() ->
                ClientRopePulleys.set(payload.attachments())
        );
    }

    private static void handlePlace(
            RopePulleyPlacePayload payload,
            IPayloadContext context
    ) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                RopePulleyPlacement.tryPlaceFromPacket(player);
            }
        });
    }
}