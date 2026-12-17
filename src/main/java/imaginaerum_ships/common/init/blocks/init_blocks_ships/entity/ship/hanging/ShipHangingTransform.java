package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Единые преобразования координат для рендера и выбора HangingEntity.
 * Формулы идентичны ShipEntity.localToWorld/worldToLocal и учитывают
 * интерполированную позу корабля, чтобы изображение и picking совпадали.
 */
public final class ShipHangingTransform {

    private ShipHangingTransform() {}

    public static float interpolatedYaw(ShipEntity ship, float partialTick) {
        return Mth.lerp(partialTick, ship.getShipYawO(), ship.getShipYaw());
    }

    public static Vec3 plotToWorld(ShipEntity ship, Vec3 plotPosition, float partialTick) {
        ShipPlot plot = ship.getPlot();
        if (plot == null) return ship.position();

        Vec3 local = plot.toLocal(plotPosition);
        Vec3 shipPosition = ship.getPosition(partialTick);
        Vec3 pivot = ship.getPivot();
        double radians = Math.toRadians(interpolatedYaw(ship, partialTick));
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);

        double dx = local.x - pivot.x;
        double dz = local.z - pivot.z;

        return shipPosition.add(
                dx * cos - dz * sin,
                local.y - pivot.y,
                dx * sin + dz * cos
        );
    }

    public static Vec3 worldToPlot(ShipEntity ship, Vec3 worldPosition, float partialTick) {
        ShipPlot plot = ship.getPlot();
        if (plot == null) return Vec3.ZERO;

        Vec3 shipPosition = ship.getPosition(partialTick);
        Vec3 pivot = ship.getPivot();
        double radians = Math.toRadians(interpolatedYaw(ship, partialTick));
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);

        double dx = worldPosition.x - shipPosition.x;
        double dz = worldPosition.z - shipPosition.z;

        Vec3 local = new Vec3(
                dx * cos + dz * sin + pivot.x,
                worldPosition.y - shipPosition.y + pivot.y,
                -dx * sin + dz * cos + pivot.z
        );

        return plot.toPlot(local);
    }
}
