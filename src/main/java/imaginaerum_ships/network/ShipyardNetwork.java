package imaginaerum_ships.network;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ShipyardAssembler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** RegisterPayloadHandlersEvent — событие шины мода (MOD bus). */
@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class ShipyardNetwork {
    private static final double MAX_USE_DISTANCE_SQ = 8.0 * 8.0;

    private ShipyardNetwork() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(
                AssembleShipyardPayload.TYPE,
                AssembleShipyardPayload.STREAM_CODEC,
                ShipyardNetwork::handleAssemble);
    }

    // По умолчанию обработчик вызывается в главном потоке сервера -> можно трогать мир напрямую.
    private static void handleAssemble(AssembleShipyardPayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;

        ServerLevel level = player.serverLevel();
        BlockPos pos = payload.pos();

        // Никогда не доверяем клиенту: проверяем дистанцию и загруженность чанка
        if (player.distanceToSqr(Vec3.atCenterOf(pos)) > MAX_USE_DISTANCE_SQ) return;
        if (!level.isLoaded(pos)) return;

        ShipyardAssembler.Result result = ShipyardAssembler.assemble(level, pos);
        player.displayClientMessage(result.message(), true); // true = над хотбаром
    }
}