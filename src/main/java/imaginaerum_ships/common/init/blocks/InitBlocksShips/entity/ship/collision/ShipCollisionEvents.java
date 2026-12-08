package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship.collision;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public final class ShipCollisionEvents {

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        Entity e = event.getEntity();

        // Игроки обрабатываются отдельно в onPlayerTick.
        if (e instanceof LocalPlayer || e instanceof ServerPlayer) return;

        if (e instanceof LivingEntity || e instanceof ItemEntity) {
            ShipCollision.process(e);
        }
    }
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        // Клиентский игрок — carry + коллизия.
        if (event.getEntity() instanceof LocalPlayer player) {
            ShipCollision.process(player);
        }
        // Серверный игрок — тоже carry + коллизия, чтобы серверная позиция
        // не отставала от клиентской (это чинит ShipPicker на сервере).
        else if (event.getEntity() instanceof ServerPlayer player) {
            ShipCollision.process(player);
        }
    }
}