package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Регистрация отдельных payload-ов подсистемы hanging-сущностей. */
@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class ShipHangingPayloadRegistration {

    private ShipHangingPayloadRegistration() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");

        registrar.playToClient(
                ShipHangingSyncPayload.TYPE,
                ShipHangingSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> handleClientSync(payload))
        );

        registrar.playToServer(
                ShipHangingInteractPayload.TYPE,
                ShipHangingInteractPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        ShipPlotHangingServerRegistry.handleInteraction(player, payload);
                    }
                })
        );
    }

    /**
     * Не даём dedicated server загрузить класс с net.minecraft.client.
     * Клиентский registry вызывается по имени только на физическом клиенте.
     */
    private static void handleClientSync(ShipHangingSyncPayload payload) {
        if (FMLEnvironment.dist != Dist.CLIENT) return;

        try {
            Class<?> registry = Class.forName(
                    "imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging.ShipHangingClientRegistry"
            );
            registry.getMethod("accept", ShipHangingSyncPayload.class).invoke(null, payload);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Failed to apply ship hanging sync", exception);
        }
    }
}
