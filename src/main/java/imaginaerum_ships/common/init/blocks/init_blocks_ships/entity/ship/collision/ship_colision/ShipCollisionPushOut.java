package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ShipOrientedBox;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Выталкивание сущностей из корпуса и точные проверки пересечения с кораблём. */
public final class ShipCollisionPushOut {

    private static final double CONTACT = 1.0E-5;
    private static final int PUSH_ITERATIONS = 4;

    private ShipCollisionPushOut() {}

    public static void pushOutOfShips(Entity entity) {
        if (entity instanceof ItemEntity) {
            return;
        }

        if (entity.noPhysics || entity.isSpectator() || entity.isPassenger()) {
            return;
        }

        AABB worldBox = entity.getBoundingBox();
        List<ShipEntity> ships = ShipRegistry.intersecting(
                entity.level(),
                worldBox.inflate(0.5)
        );

        for (ShipEntity ship : ships) {
            if (ship.isRemoved()) continue;

            if (!ship.getWorldShipBounds()
                    .inflate(0.5)
                    .intersects(entity.getBoundingBox())) {
                continue;
            }

            for (int i = 0; i < PUSH_ITERATIONS; i++) {
                Vec3 worldPush = findOrientedPush(ship, entity.getBoundingBox());
                if (worldPush == null) break;

                entity.setPos(
                        entity.getX() + worldPush.x,
                        entity.getY() + worldPush.y,
                        entity.getZ() + worldPush.z
                );
            }
        }
    }

    private static Vec3 findOrientedPush(ShipEntity ship, AABB entityBox) {
        Vec3 bestPush = null;
        double bestDistance = Double.MAX_VALUE;

        for (AABB localCollisionBox : ship.getCollisionBoxes()) {
            ShipOrientedBox orientedBox =
                    ShipOrientedBox.fromLocalAabb(ship, localCollisionBox);

            Vec3 push = orientedBox.getMinimumTranslation(entityBox);
            if (push == null) continue;

            double distance = push.lengthSqr();
            if (distance < bestDistance) {
                bestDistance = distance;
                bestPush = push;
            }
        }

        return bestPush;
    }

    public static boolean intersectsShipCollision(Entity entity, AABB worldBox) {
        if (entity == null || entity.isRemoved()) return false;

        AABB searchBounds = worldBox.inflate(1.05);
        List<ShipEntity> ships = ShipRegistry.intersecting(
                entity.level(),
                searchBounds
        );

        double shrinkX = Math.min(0.05, worldBox.getXsize() * 0.1);
        double shrinkZ = Math.min(0.05, worldBox.getZsize() * 0.1);

        AABB testBox = new AABB(
                worldBox.minX + shrinkX,
                worldBox.minY,
                worldBox.minZ + shrinkZ,
                worldBox.maxX - shrinkX,
                worldBox.maxY + CONTACT * 4.0,
                worldBox.maxZ - shrinkZ
        );

        for (ShipEntity ship : ships) {
            if (ship.isRemoved()) continue;

            if (!ship.getWorldShipBounds()
                    .inflate(1.05)
                    .intersects(searchBounds)) {
                continue;
            }

            for (AABB localBox : ship.getCollisionBoxes()) {
                ShipOrientedBox orientedBox =
                        ShipOrientedBox.fromLocalAabb(ship, localBox);

                if (orientedBox.getMinimumTranslation(testBox) != null) {
                    return true;
                }
            }
        }

        return false;
    }
}
