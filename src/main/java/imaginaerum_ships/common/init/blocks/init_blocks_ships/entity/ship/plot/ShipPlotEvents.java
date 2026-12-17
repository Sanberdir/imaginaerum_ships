package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Переносит свободные сущности, созданные ванильными блоками в координатах plot,
 * в реальные мировые координаты корабля.
 *
 * HangingEntity намеренно остаются в plot: их поддерживающие блоки, attachment-позиция,
 * survives() и bounding box должны продолжать работать в локальной системе корабля.
 * Их сетевое представление и рендеринг обслуживает ShipPlotHangingServerRegistry.
 */
@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public final class ShipPlotEvents {

    private ShipPlotEvents() {}

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        Level level = event.getLevel();
        if (level.isClientSide()) return;

        Entity entity = event.getEntity();
        if (entity instanceof ShipEntity) return;

        // Рамки, картины и другие прикреплённые сущности остаются в координатах plot.
        if (entity instanceof HangingEntity) return;

        ShipPlot plot = ShipPlotManager.findPlot(level, entity.getX(), entity.getZ());
        if (plot == null) return;

        ShipEntity ship = plot.getShip();
        if (ship.isRemoved()) return;

        Vec3 world = ship.plotToWorld(entity.position());

        double r = Math.toRadians(ship.getShipYaw());
        double c = Math.cos(r);
        double s = Math.sin(r);

        Vec3 motion = entity.getDeltaMovement();
        Vec3 shipMotion = ship.getDeltaMovement();

        entity.setPos(world.x, world.y, world.z);
        entity.setDeltaMovement(
                motion.x * c - motion.z * s + shipMotion.x,
                motion.y + shipMotion.y,
                motion.x * s + motion.z * c + shipMotion.z
        );
        entity.setYRot(entity.getYRot() + ship.getShipYaw());
    }
}
