package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.place;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.interaction.ShipInteractionHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Оставлен для совместимости с регистрацией пакета. Вся логика — в ShipInteractionHandler.
 *
 * ВАЖНО: ShipPlacePayload.pos() теперь везде означает КЛИКНУТЫЙ блок корабля (а не целевую
 * клетку), face — грань, hit — точка клика в локальных координатах корабля.
 */
public final class ShipPlaceHandler {

    private ShipPlaceHandler() {}

    public static void handle(ShipPlacePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ShipInteractionHandler.handlePlace(payload, ctx));
    }
}
