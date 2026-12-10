package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * «Выбрасывание» сущностей из plot'а в мир.
 *
 * Ванильные дропы (Block.popResource), опыт и т.п. создаются в координатах блока,
 * то есть в plot'е на краю мира. Здесь такие сущности переносятся в реальное место
 * рядом с кораблём, с поворотом скорости и учётом скорости самого корабля.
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