package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopeCollisionManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/** Поиск корабля под сущностью и проверка опоры на его коллизионных поверхностях. */
public final class ShipCollisionSupport {

    private static final double EPS = 1.0E-7;
    private static final double STEP_SUPPORT_ABOVE = 0.05;
    private static final double SUPPORT_ABOVE = 0.20;
    private static final double SUPPORT_BELOW = 0.08;

    private ShipCollisionSupport() {}

    public static void updateGroundSupport(Entity entity, net.minecraft.world.phys.Vec3 movement) {
        if (entity.noPhysics || entity.isSpectator() || entity.isPassenger()) {
            return;
        }

        // Не устанавливаем onGround во время прыжка.
        if (movement.y > EPS) return;
        if (RopeCollisionManager.hasSupport(
                entity.level(),
                entity.getBoundingBox(),
                STEP_SUPPORT_ABOVE
        )) {
            entity.setOnGround(true);
            entity.resetFallDistance();
            return;
        }
        ShipEntity ship = findSupportShip(entity);
        if (ship == null) return;

        AABB localBox = ShipCollisionGeometry.worldToLocalAabb(
                ship,
                entity.getBoundingBox()
        );

        if (!hasSupport(ship, localBox, STEP_SUPPORT_ABOVE)) return;

        entity.setOnGround(true);
        entity.resetFallDistance();
    }
    public static boolean isOnClimbableShip(Entity entity) {
        if (entity.noPhysics || entity.isSpectator()) {
            return false;
        }

        AABB search = entity.getBoundingBox().inflate(0.5);

        for (ShipEntity ship : ShipRegistry.intersecting(entity.level(), search)) {
            if (ship.isRemoved()) continue;

            net.minecraft.world.phys.Vec3 localPos =
                    ship.worldToLocal(entity.position());

            net.minecraft.core.BlockPos localBlockPos =
                    net.minecraft.core.BlockPos.containing(localPos);

            if (ship.getShipBlockState(localBlockPos)
                    .is(net.minecraft.tags.BlockTags.CLIMBABLE)) {
                return true;
            }
        }

        return false;
    }
    public static ShipEntity getTrackingShip(Entity entity) {
        ShipCollisionState.TrackingState state = ShipCollisionState.get(entity);
        return ShipCollisionState.getShip(entity, state);
    }

    public static ShipEntity findSupportShip(Entity entity) {
        AABB worldBox = entity.getBoundingBox();

        // Сначала проверяем предыдущий корабль.
        ShipCollisionState.TrackingState previous = ShipCollisionState.get(entity);
        ShipEntity previousShip = ShipCollisionState.getShip(entity, previous);

        if (previousShip != null && isSupported(previousShip, worldBox)) {
            return previousShip;
        }

        AABB search = worldBox.inflate(
                0.25,
                SUPPORT_ABOVE + SUPPORT_BELOW,
                0.25
        );

        for (ShipEntity ship : ShipRegistry.intersecting(entity.level(), search)) {
            if (ship.isRemoved()) continue;

            if (!ship.getWorldShipBounds()
                    .inflate(0.5)
                    .intersects(worldBox.inflate(0.2))) {
                continue;
            }

            if (isSupported(ship, worldBox)) {
                return ship;
            }
        }

        return null;
    }

    public static boolean isSupported(ShipEntity ship, AABB worldBox) {
        AABB localBox = ShipCollisionGeometry.worldToLocalAabb(ship, worldBox);
        return hasSupport(ship, localBox, SUPPORT_ABOVE);
    }

    public static boolean hasSupport(ShipEntity ship, AABB localBox, double tolerance) {
        for (AABB block : ship.getCollisionBoxes()) {
            boolean overlapX =
                    localBox.maxX > block.minX + EPS &&
                    localBox.minX < block.maxX - EPS;

            boolean overlapZ =
                    localBox.maxZ > block.minZ + EPS &&
                    localBox.minZ < block.maxZ - EPS;

            if (!overlapX || !overlapZ) continue;

            double difference = localBox.minY - block.maxY;

            if (difference >= -SUPPORT_BELOW && difference <= tolerance) {
                return true;
            }
        }

        return false;
    }
}
