package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopeCollisionManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Разрешение перемещения сущностей относительно коллизионных боксов кораблей. */
public final class ShipCollisionMovement {

    private static final double EPS = 1.0E-7;
    private static final double CONTACT = 1.0E-5;

    private ShipCollisionMovement() {}

    public static Vec3 collide(Entity entity, Vec3 movement) {
        if (entity instanceof ShipEntity || entity.isRemoved()) return movement;
        if (movement.lengthSqr() < EPS) return movement;

        AABB originalBox = entity.getBoundingBox();
        AABB swept = originalBox.expandTowards(movement).inflate(0.05);

// -----------------------------------------------------
// ROPE COLLISION
// -----------------------------------------------------

        List<AABB> ropeObstacles =
                RopeCollisionManager.getCollisionBoxes(
                        entity.level(),
                        swept.inflate(0.15)
                );

        Vec3 result = movement;

        if (!ropeObstacles.isEmpty()) {
            result = clipMotionWithStep(
                    entity,
                    originalBox,
                    result,
                    ropeObstacles
            );
        }

        List<ShipEntity> ships = ShipRegistry.intersecting(
                entity.level(),
                swept.inflate(0.5)
        );
        if (ships.isEmpty()) return result;

        for (ShipEntity ship : ships) {
            if (ship.isRemoved()) continue;

            AABB currentSweep = originalBox.expandTowards(result).inflate(0.05);
            if (!ship.getWorldShipBounds().inflate(0.5).intersects(currentSweep)) {
                continue;
            }

            result = clipAgainstShip(entity, ship, originalBox, result);
        }

        return result;
    }

    private static Vec3 clipMotionWithStep(
            Entity entity,
            AABB originalBox,
            Vec3 motion,
            List<AABB> obstacles
    ) {
        Vec3 clipped = clipMotion(
                originalBox,
                motion,
                obstacles
        );

        boolean collidedX =
                Math.abs(clipped.x - motion.x) > EPS;

        boolean collidedZ =
                Math.abs(clipped.z - motion.z) > EPS;

        boolean horizontalCollision = collidedX || collidedZ;

        boolean hitGround =
                motion.y < -EPS
                        && Math.abs(clipped.y - motion.y) > EPS;

        double maxUpStep = Math.max(0.0F, entity.maxUpStep());

        boolean canStep =
                maxUpStep > EPS
                        && (entity.onGround() || hitGround)
                        && horizontalCollision;

        if (!canStep) {
            return clipped;
        }

        double baseYOffset = hitGround ? clipped.y : 0.0;

        AABB stepBase = originalBox.move(
                0.0,
                baseYOffset,
                0.0
        );

        double flatDistanceSqr =
                clipped.x * clipped.x
                        + clipped.z * clipped.z;

        TreeSet<Double> stepHeights = new TreeSet<>();

        double minimumStepHeight =
                Math.max(0.0, clipped.y);

        for (AABB obstacle : obstacles) {

            double height = obstacle.maxY - stepBase.minY;

            if (height <= minimumStepHeight + EPS) continue;
            if (height > maxUpStep + CONTACT) continue;

            stepHeights.add(
                    Math.min(height, maxUpStep)
            );
        }

        for (double stepHeight : stepHeights) {

            Vec3 attempt = clipMotion(
                    stepBase,
                    new Vec3(
                            motion.x,
                            stepHeight,
                            motion.z
                    ),
                    obstacles
            );

            double attemptDistanceSqr =
                    attempt.x * attempt.x
                            + attempt.z * attempt.z;

            if (attemptDistanceSqr <= flatDistanceSqr + EPS) {
                continue;
            }

            AABB steppedBox = stepBase.move(attempt);

            double remainingY =
                    motion.y - (baseYOffset + attempt.y);

            double resolvedDown = remainingY;

            for (AABB obstacle : obstacles) {
                resolvedDown = clipY(
                        steppedBox,
                        obstacle,
                        resolvedDown
                );
            }

            return new Vec3(
                    attempt.x,
                    baseYOffset + attempt.y + resolvedDown,
                    attempt.z
            );
        }

        return clipped;
    }

    private static Vec3 clipAgainstShip(
            Entity entity,
            ShipEntity ship,
            AABB worldBox,
            Vec3 worldMotion
    ) {
        AABB localBox = ShipCollisionGeometry.worldToLocalAabb(ship, worldBox);
        Vec3 localMotion = ShipCollisionGeometry.worldVectorToLocal(ship, worldMotion);

        double maxUpStep = Math.max(0.0F, entity.maxUpStep());

        AABB localSweep = localBox.expandTowards(localMotion).inflate(
                0.02,
                Math.max(0.02, maxUpStep + 0.02),
                0.02
        );

        List<AABB> obstacles = new ArrayList<>();
        for (AABB block : ship.getCollisionBoxes()) {
            if (localSweep.intersects(block)) obstacles.add(block);
        }
        if (obstacles.isEmpty()) return worldMotion;

        // 1. Обычное перемещение без подъёма.
        Vec3 clipped = clipMotion(localBox, localMotion, obstacles);

        boolean collidedX = Math.abs(clipped.x - localMotion.x) > EPS;
        boolean collidedZ = Math.abs(clipped.z - localMotion.z) > EPS;
        boolean horizontalCollision = collidedX || collidedZ;

        boolean hitGround = localMotion.y < -EPS
                && Math.abs(clipped.y - localMotion.y) > EPS;

        // 2. Проверяем, разрешён ли автоматический подъём.
        boolean canStep = maxUpStep > EPS
                && (entity.onGround() || hitGround)
                && horizontalCollision;

        if (!canStep) {
            if (!collidedX && !collidedZ
                    && Math.abs(clipped.y - localMotion.y) <= EPS) {
                return worldMotion;
            }
            return ShipCollisionGeometry.localVectorToWorld(ship, clipped);
        }

        double baseYOffset = hitGround ? clipped.y : 0.0;
        AABB stepBase = localBox.move(0.0, baseYOffset, 0.0);
        double flatDistanceSqr = clipped.x * clipped.x + clipped.z * clipped.z;

        // 3. Возможные высоты подъёма.
        TreeSet<Double> stepHeights = new TreeSet<>();
        double minimumStepHeight = Math.max(0.0, clipped.y);

        for (AABB obstacle : obstacles) {
            double height = obstacle.maxY - stepBase.minY;
            if (height <= minimumStepHeight + EPS) continue;
            if (height > maxUpStep + CONTACT) continue;
            stepHeights.add(Math.min(height, maxUpStep));
        }

        // 4. Пробуем подняться на каждую поверхность от меньшей высоты к большей.
        for (double stepHeight : stepHeights) {
            Vec3 attempt = clipMotion(
                    stepBase,
                    new Vec3(localMotion.x, stepHeight, localMotion.z),
                    obstacles
            );

            double attemptDistanceSqr = attempt.x * attempt.x + attempt.z * attempt.z;
            if (attemptDistanceSqr <= flatDistanceSqr + EPS) continue;

            // 5. После подъёма разрешаем оставшееся вертикальное движение вниз.
            AABB steppedBox = stepBase.move(attempt);
            double remainingY = localMotion.y - (baseYOffset + attempt.y);
            double resolvedDown = remainingY;

            for (AABB obstacle : obstacles) {
                resolvedDown = clipY(steppedBox, obstacle, resolvedDown);
            }

            Vec3 stepped = new Vec3(
                    attempt.x,
                    baseYOffset + attempt.y + resolvedDown,
                    attempt.z
            );

            return ShipCollisionGeometry.localVectorToWorld(ship, stepped);
        }

        if (!collidedX && !collidedZ
                && Math.abs(clipped.y - localMotion.y) <= EPS) {
            return worldMotion;
        }

        return ShipCollisionGeometry.localVectorToWorld(ship, clipped);
    }

    /** Разрешает движение AABB в порядке Y -> X -> Z. */
    private static Vec3 clipMotion(AABB box, Vec3 motion, List<AABB> obstacles) {
        double dy = motion.y;
        for (AABB obstacle : obstacles) dy = clipY(box, obstacle, dy);

        AABB moved = box.move(0.0, dy, 0.0);

        double dx = motion.x;
        for (AABB obstacle : obstacles) dx = clipX(moved, obstacle, dx);

        moved = moved.move(dx, 0.0, 0.0);

        double dz = motion.z;
        for (AABB obstacle : obstacles) dz = clipZ(moved, obstacle, dz);

        return new Vec3(dx, dy, dz);
    }

    private static double clipX(AABB box, AABB obstacle, double value) {
        if (obstacle.maxY <= box.minY + CONTACT
                || obstacle.minY >= box.maxY - CONTACT
                || obstacle.maxZ <= box.minZ + CONTACT
                || obstacle.minZ >= box.maxZ - CONTACT) {
            return value;
        }

        if (value > 0.0 && box.maxX <= obstacle.minX + CONTACT) {
            return Math.min(value, Math.max(0.0, obstacle.minX - box.maxX));
        }
        if (value < 0.0 && box.minX >= obstacle.maxX - CONTACT) {
            return Math.max(value, Math.min(0.0, obstacle.maxX - box.minX));
        }
        return value;
    }

    private static double clipY(AABB box, AABB obstacle, double value) {
        if (obstacle.maxX <= box.minX + CONTACT
                || obstacle.minX >= box.maxX - CONTACT
                || obstacle.maxZ <= box.minZ + CONTACT
                || obstacle.minZ >= box.maxZ - CONTACT) {
            return value;
        }

        if (value > 0.0 && box.maxY <= obstacle.minY + CONTACT) {
            return Math.min(value, Math.max(0.0, obstacle.minY - box.maxY));
        }
        if (value < 0.0 && box.minY >= obstacle.maxY - CONTACT) {
            return Math.max(value, Math.min(0.0, obstacle.maxY - box.minY));
        }
        return value;
    }

    private static double clipZ(AABB box, AABB obstacle, double value) {
        if (obstacle.maxY <= box.minY + CONTACT
                || obstacle.minY >= box.maxY - CONTACT
                || obstacle.maxX <= box.minX + CONTACT
                || obstacle.minX >= box.maxX - CONTACT) {
            return value;
        }

        if (value > 0.0 && box.maxZ <= obstacle.minZ + CONTACT) {
            return Math.min(value, Math.max(0.0, obstacle.minZ - box.maxZ));
        }
        if (value < 0.0 && box.minZ >= obstacle.maxZ - CONTACT) {
            return Math.max(value, Math.min(0.0, obstacle.maxZ - box.minZ));
        }
        return value;
    }
}
