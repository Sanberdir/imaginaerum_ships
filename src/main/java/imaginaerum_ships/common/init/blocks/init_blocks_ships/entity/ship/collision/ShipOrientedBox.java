package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Ориентированный bounding box с вращением вокруг оси Y.
 *
 * В отличие от Minecraft AABB, этот бокс сохраняет ориентацию корабля.
 */
public final class ShipOrientedBox {

    private static final double EPS = 1.0E-7;

    private final Vec3 center;

    private final double halfX;
    private final double halfY;
    private final double halfZ;

    private final double cos;
    private final double sin;

    private final Vec3 axisX;
    private final Vec3 axisZ;

    private ShipOrientedBox(
            Vec3 center,
            double halfX,
            double halfY,
            double halfZ,
            float yaw
    ) {
        this.center = center;

        this.halfX = halfX;
        this.halfY = halfY;
        this.halfZ = halfZ;

        double radians = Math.toRadians(yaw);

        this.cos = Math.cos(radians);
        this.sin = Math.sin(radians);

        // Локальные оси корабля, преобразованные в мировые.
        this.axisX = new Vec3(cos, 0.0, sin);
        this.axisZ = new Vec3(-sin, 0.0, cos);
    }

    /**
     * Создаёт вращающийся бокс из локального AABB корабля.
     */
    public static ShipOrientedBox fromLocalAabb(
            ShipEntity ship,
            AABB localBounds
    ) {
        Vec3 localCenter = new Vec3(
                (localBounds.minX + localBounds.maxX) * 0.5,
                (localBounds.minY + localBounds.maxY) * 0.5,
                (localBounds.minZ + localBounds.maxZ) * 0.5
        );

        Vec3 worldCenter = ship.localToWorldPhysics(localCenter);

        return new ShipOrientedBox(
                worldCenter,
                localBounds.getXsize() * 0.5,
                localBounds.getYsize() * 0.5,
                localBounds.getZsize() * 0.5,
                ship.getShipPhysicsYaw()
        );
    }

    /**
     * Возвращает обычный мировой AABB, полностью охватывающий OBB.
     * Используется для broad-phase поиска.
     */
    public AABB getEnclosingAabb() {
        double extentX =
                Math.abs(cos) * halfX
                        + Math.abs(sin) * halfZ;

        double extentZ =
                Math.abs(sin) * halfX
                        + Math.abs(cos) * halfZ;

        return new AABB(
                center.x - extentX,
                center.y - halfY,
                center.z - extentZ,
                center.x + extentX,
                center.y + halfY,
                center.z + extentZ
        );
    }

    /**
     * Проверяет пересечение OBB с мировым AABB.
     *
     * SAT: проверяются мировые X/Z/Y и локальные X/Z оси корабля.
     *
     * Возвращает минимальный вектор вытеснения.
     * null означает отсутствие пересечения.
     */
    public Vec3 getMinimumTranslation(AABB worldBox) {
        Vec3 boxCenter = new Vec3(
                (worldBox.minX + worldBox.maxX) * 0.5,
                (worldBox.minY + worldBox.maxY) * 0.5,
                (worldBox.minZ + worldBox.maxZ) * 0.5
        );

        Vec3 delta = boxCenter.subtract(center);

        double boxHalfX = worldBox.getXsize() * 0.5;
        double boxHalfY = worldBox.getYsize() * 0.5;
        double boxHalfZ = worldBox.getZsize() * 0.5;

        Vec3[] axes = {
                new Vec3(1.0, 0.0, 0.0),
                new Vec3(0.0, 1.0, 0.0),
                new Vec3(0.0, 0.0, 1.0),
                axisX,
                axisZ
        };

        double smallestOverlap = Double.MAX_VALUE;
        Vec3 bestAxis = null;
        double bestSign = 1.0;

        for (Vec3 axis : axes) {

            double distance = delta.dot(axis);

            // Радиус проекции вращающегося бокса.
            double obbRadius =
                    halfX * Math.abs(axis.dot(axisX))
                            + halfY * Math.abs(axis.y)
                            + halfZ * Math.abs(axis.dot(axisZ));

            // Радиус проекции обычного мирового AABB.
            double aabbRadius =
                    boxHalfX * Math.abs(axis.x)
                            + boxHalfY * Math.abs(axis.y)
                            + boxHalfZ * Math.abs(axis.z);

            double overlap =
                    obbRadius + aabbRadius - Math.abs(distance);

            // Есть разделяющая ось — столкновения нет.
            if (overlap <= EPS) {
                return null;
            }

            if (overlap < smallestOverlap) {
                smallestOverlap = overlap;
                bestAxis = axis;
                bestSign = distance >= 0.0 ? 1.0 : -1.0;
            }
        }

        if (bestAxis == null) {
            return null;
        }

        return bestAxis.scale(
                bestSign * (smallestOverlap + EPS)
        );
    }

    public Vec3 getCenter() {
        return center;
    }

    public double getHalfX() {
        return halfX;
    }

    public double getHalfY() {
        return halfY;
    }

    public double getHalfZ() {
        return halfZ;
    }

    public float getYaw() {
        return (float) Math.toDegrees(Math.atan2(sin, cos));
    }
}