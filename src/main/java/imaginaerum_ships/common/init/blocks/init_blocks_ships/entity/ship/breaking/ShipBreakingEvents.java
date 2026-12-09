package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public final class ShipBreakingEvents {

    private ShipBreakingEvents() {}

    // LOW — выполняется после ShipCollisionEvents (у которого по умолчанию NORMAL),
    // чтобы серверная позиция игрока уже была скорректирована carry-логикой.
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ShipBreaking.tick(player);
        }
    }
}