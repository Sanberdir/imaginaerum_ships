package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Геометрические преобразования между мировыми и локальными координатами корабля. */
public final class ShipCollisionGeometry {

    private ShipCollisionGeometry() {}

    /**
     * Переводит AABB в локальную систему корабля.
     * Поскольку поворот происходит вокруг вертикальной оси, достаточно
     * преобразовать четыре горизонтальных угла; высота остаётся прежней.
     */
    public static AABB worldToLocalAabb(ShipEntity ship, AABB world) {
        Vec3[] corners = {
                ship.worldToLocalPhysics(new Vec3(world.minX, world.minY, world.minZ)),
                ship.worldToLocalPhysics(new Vec3(world.maxX, world.minY, world.minZ)),
                ship.worldToLocalPhysics(new Vec3(world.maxX, world.minY, world.maxZ)),
                ship.worldToLocalPhysics(new Vec3(world.minX, world.minY, world.maxZ))
        };

        double minX = Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;

        for (Vec3 corner : corners) {
            minX = Math.min(minX, corner.x);
            maxX = Math.max(maxX, corner.x);
            minZ = Math.min(minZ, corner.z);
            maxZ = Math.max(maxZ, corner.z);
        }

        double minY = corners[0].y;

        return new AABB(
                minX, minY, minZ,
                maxX, minY + world.getYsize(), maxZ
        );
    }

    public static Vec3 worldVectorToLocal(ShipEntity ship, Vec3 world) {
        double radians = Math.toRadians(ship.getShipPhysicsYaw());
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);

        return new Vec3(
                world.x * cos + world.z * sin,
                world.y,
                -world.x * sin + world.z * cos
        );
    }

    public static Vec3 localVectorToWorld(ShipEntity ship, Vec3 local) {
        double radians = Math.toRadians(ship.getShipPhysicsYaw());
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);

        return new Vec3(
                local.x * cos - local.z * sin,
                local.y,
                local.x * sin + local.z * cos
        );
    }
}
