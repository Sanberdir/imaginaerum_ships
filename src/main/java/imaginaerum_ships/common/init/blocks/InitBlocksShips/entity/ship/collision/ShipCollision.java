
package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship.collision;

import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship.ShipEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class ShipCollision {

    private static final double EPS = 1.0E-7;

    private static final double SEARCH_RADIUS = 32.0;

    private static final double SUPPORT_ABOVE = 0.20;
    private static final double SUPPORT_BELOW = 0.08;

    private static final double EDGE_STEP = 0.05;

    private static final class TrackingState {
        int shipId;

        // Точка ног сущности в локальной системе корабля.
        Vec3 localPosition;

        // Мировая позиция этой точки при последнем обновлении.
        Vec3 worldAnchor;

        float shipYaw;

        int lastCarryTick = Integer.MIN_VALUE;
    }

    private static final Map<Entity, TrackingState> CLIENT =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final Map<Entity, TrackingState> SERVER =
            Collections.synchronizedMap(new WeakHashMap<>());

    private ShipCollision() {}

    private static Map<Entity, TrackingState> states(Entity entity) {
        return entity.level().isClientSide ? CLIENT : SERVER;
    }

    private static TrackingState getState(Entity entity) {
        Map<Entity, TrackingState> map = states(entity);

        synchronized (map) {
            return map.get(entity);
        }
    }

    private static void removeState(Entity entity) {
        Map<Entity, TrackingState> map = states(entity);

        synchronized (map) {
            map.remove(entity);
        }
    }

    private static ShipEntity getShip(Entity entity, TrackingState state) {
        if (state == null) return null;

        Entity parent = entity.level().getEntity(state.shipId);

        if (!(parent instanceof ShipEntity ship) || ship.isRemoved()) {
            return null;
        }

        return ship;
    }

    // ------------------------------------------------------------
    // 1. ПЕРЕНОС СУЩНОСТИ ВМЕСТЕ С КОРАБЛЁМ
    // ------------------------------------------------------------

    /**
     * Вызывается непосредственно перед Entity.move().
     *
     * Позиция пассажира корректируется относительно изменения
     * положения и yaw корабля с прошлого перемещения.
     */
    public static void beforeMove(Entity entity) {
        if (entity instanceof ShipEntity || entity.isRemoved()) return;

        Map<Entity, TrackingState> map = states(entity);
        TrackingState state;

        synchronized (map) {
            state = map.get(entity);

            if (state == null) return;

            // Entity.move может вызываться несколько раз за тик.
            if (state.lastCarryTick == entity.tickCount) return;

            state.lastCarryTick = entity.tickCount;
        }

        ShipEntity ship = getShip(entity, state);

        if (ship == null) {
            removeState(entity);
            return;
        }

        Vec3 newAnchor = ship.localToWorld(state.localPosition);
        Vec3 delta = newAnchor.subtract(state.worldAnchor);

        if (delta.lengthSqr() > EPS) {
            entity.setPos(
                    entity.getX() + delta.x,
                    entity.getY() + delta.y,
                    entity.getZ() + delta.z
            );
        }

        float deltaYaw = Mth.wrapDegrees(
                ship.getShipYaw() - state.shipYaw
        );

        if (Math.abs(deltaYaw) > 1.0E-5F) {
            entity.setYRot(
                    Mth.wrapDegrees(entity.getYRot() + deltaYaw)
            );

            if (entity instanceof LivingEntity living) {
                living.yHeadRot = Mth.wrapDegrees(
                        living.yHeadRot + deltaYaw
                );

                living.yBodyRot = Mth.wrapDegrees(
                        living.yBodyRot + deltaYaw
                );
            }
        }

        synchronized (map) {
            state.worldAnchor = newAnchor;
            state.shipYaw = ship.getShipYaw();
        }
    }

    // ------------------------------------------------------------
    // 2. ОТСЛЕЖИВАНИЕ СУЩНОСТИ НА КОРАБЛЕ
    // ------------------------------------------------------------

    /**
     * Вызывается после Entity.move().
     *
     * Определяет, стоит ли сущность на поверхности корабля.
     * Если да — сохраняет локальную точку и текущий transform.
     */
    public static void afterMove(Entity entity) {
        if (entity instanceof ShipEntity || entity.isRemoved()) return;

        ShipEntity ship = findSupportShip(entity);

        if (ship == null) {
            removeState(entity);
            return;
        }

        TrackingState state = new TrackingState();

        state.shipId = ship.getId();
        state.localPosition = ship.worldToLocal(entity.position());
        state.worldAnchor = entity.position();
        state.shipYaw = ship.getShipYaw();
        state.lastCarryTick = entity.tickCount;

        Map<Entity, TrackingState> map = states(entity);

        synchronized (map) {
            map.put(entity, state);
        }
    }

    /**
     * Возвращает корабль, на котором сейчас находится сущность.
     */
    public static ShipEntity getTrackingShip(Entity entity) {
        TrackingState state = getState(entity);
        return getShip(entity, state);
    }

    private static ShipEntity findSupportShip(Entity entity) {
        AABB worldBox = entity.getBoundingBox();

        // Сначала проверяем предыдущий корабль.
        TrackingState previous = getState(entity);

        ShipEntity previousShip = getShip(entity, previous);

        if (previousShip != null &&
                isSupported(previousShip, worldBox)) {
            return previousShip;
        }

        AABB search = worldBox.inflate(SEARCH_RADIUS);

        for (ShipEntity ship : entity.level().getEntitiesOfClass(
                ShipEntity.class, search
        )) {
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

    private static boolean isSupported(ShipEntity ship, AABB worldBox) {
        AABB localBox = worldToLocalAabb(ship, worldBox);

        return hasSupport(ship, localBox, SUPPORT_ABOVE);
    }

    /**
     * Проверяет, находится ли под ногами сущности верхняя поверхность
     * хотя бы одной коллизионной коробки корабля.
     */
    private static boolean hasSupport(
            ShipEntity ship,
            AABB localBox,
            double tolerance
    ) {
        for (AABB block : ship.getCollisionBoxes()) {

            boolean overlapX =
                    localBox.maxX > block.minX + EPS &&
                            localBox.minX < block.maxX - EPS;

            boolean overlapZ =
                    localBox.maxZ > block.minZ + EPS &&
                            localBox.minZ < block.maxZ - EPS;

            if (!overlapX || !overlapZ) continue;

            double difference = localBox.minY - block.maxY;

            if (difference >= -SUPPORT_BELOW &&
                    difference <= tolerance) {
                return true;
            }
        }

        return false;
    }

    // ------------------------------------------------------------
    // 3. КОЛЛИЗИЯ ВНУТРИ ENTITY.MOVE()
    // ------------------------------------------------------------

    /**
     * Возвращает разрешённое перемещение с учётом кораблей.
     *
     * Результат затем передаётся в оригинальный Entity.collide(),
     * который дополнительно учитывает обычные блоки мира.
     */
    public static Vec3 collide(Entity entity, Vec3 movement) {
        if (entity instanceof ShipEntity || entity.isRemoved()) {
            return movement;
        }

        if (movement.lengthSqr() < EPS) {
            return movement;
        }

        AABB originalBox = entity.getBoundingBox();

        AABB swept = originalBox
                .expandTowards(movement)
                .inflate(0.05);

        List<ShipEntity> ships =
                entity.level().getEntitiesOfClass(
                        ShipEntity.class,
                        swept.inflate(SEARCH_RADIUS)
                );

        if (ships.isEmpty()) return movement;


        Vec3 result = movement;

        for (ShipEntity ship : ships) {
            if (ship.isRemoved()) continue;

            AABB currentSweep = originalBox
                    .expandTowards(result)
                    .inflate(0.05);

            if (!ship.getWorldShipBounds()
                    .inflate(0.5)
                    .intersects(currentSweep)) {
                continue;
            }

            result = clipAgainstShip(
                    entity,
                    ship,
                    originalBox,
                    result
            );
        }

        return result;
    }

    /**
     * Переводит движение в локальную систему корабля,
     * разрешает столкновения с локальными AABB и переводит
     * результат обратно в мировые координаты.
     */
    private static Vec3 clipAgainstShip(
            Entity entity,
            ShipEntity ship,
            AABB worldBox,
            Vec3 worldMotion
    ) {
        AABB localBox = worldToLocalAabb(ship, worldBox);

        Vec3 localMotion = worldVectorToLocal(ship, worldMotion);

        AABB localSweep = localBox
                .expandTowards(localMotion)
                .inflate(
                        0.02,
                        Math.max(0.02, entity.maxUpStep() + 0.02),
                        0.02
                );

        List<AABB> obstacles = new ArrayList<>();

        for (AABB block : ship.getCollisionBoxes()) {
            if (localSweep.intersects(block)) {
                obstacles.add(block);
            }
        }

        if (obstacles.isEmpty()) return worldMotion;

        // Порядок соответствует ванильной коллизии:
        // Y -> X -> Z.

        double dy = localMotion.y;

        for (AABB obstacle : obstacles) {
            dy = clipY(localBox, obstacle, dy);
        }

        AABB moved = localBox.move(0.0, dy, 0.0);

        double dx = localMotion.x;

        for (AABB obstacle : obstacles) {
            dx = clipX(moved, obstacle, dx);
        }

        moved = moved.move(dx, 0.0, 0.0);

        double dz = localMotion.z;

        for (AABB obstacle : obstacles) {
            dz = clipZ(moved, obstacle, dz);
        }

        Vec3 result = new Vec3(dx, dy, dz);

        return localVectorToWorld(ship, result);
    }

    private static double clipX(AABB box, AABB obstacle, double value) {
        if (obstacle.maxY <= box.minY ||
                obstacle.minY >= box.maxY ||
                obstacle.maxZ <= box.minZ ||
                obstacle.minZ >= box.maxZ) {
            return value;
        }

        if (value > 0.0 && box.maxX <= obstacle.minX) {
            return Math.min(value, obstacle.minX - box.maxX);
        }

        if (value < 0.0 && box.minX >= obstacle.maxX) {
            return Math.max(value, obstacle.maxX - box.minX);
        }

        return value;
    }

    private static double clipY(AABB box, AABB obstacle, double value) {
        if (obstacle.maxX <= box.minX ||
                obstacle.minX >= box.maxX ||
                obstacle.maxZ <= box.minZ ||
                obstacle.minZ >= box.maxZ) {
            return value;
        }

        if (value > 0.0 && box.maxY <= obstacle.minY) {
            return Math.min(value, obstacle.minY - box.maxY);
        }

        if (value < 0.0 && box.minY >= obstacle.maxY) {
            return Math.max(value, obstacle.maxY - box.minY);
        }

        return value;
    }

    private static double clipZ(AABB box, AABB obstacle, double value) {
        if (obstacle.maxY <= box.minY ||
                obstacle.minY >= box.maxY ||
                obstacle.maxX <= box.minX ||
                obstacle.minX >= box.maxX) {
            return value;
        }

        if (value > 0.0 && box.maxZ <= obstacle.minZ) {
            return Math.min(value, obstacle.minZ - box.maxZ);
        }

        if (value < 0.0 && box.minZ >= obstacle.maxZ) {
            return Math.max(value, obstacle.maxZ - box.minZ);
        }

        return value;
    }

    // ------------------------------------------------------------
    // 4. SHIFT — УДЕРЖАНИЕ НА КРАЮ ПАЛУБЫ
    // ------------------------------------------------------------

    /**
     * Вызывается из Player.maybeBackOffFromEdge().
     *
     * null означает, что нужно оставить ванильное поведение.
     */
    public static Vec3 maybeBackOffFromEdge(
            Player player,
            Vec3 movement,
            MoverType moverType
    ) {
        if (!player.isShiftKeyDown()) return null;

        if (movement.y > 0.0) return null;

        if (moverType != MoverType.SELF &&
                moverType != MoverType.PLAYER) {
            return null;
        }

        TrackingState state = getState(player);

        ShipEntity ship = getShip(player, state);

        if (ship == null) return null;

        AABB localBox = worldToLocalAabb(
                ship,
                player.getBoundingBox()
        );

        if (!hasSupport(ship, localBox, SUPPORT_ABOVE)) {
            return null;
        }

        Vec3 localMovement = worldVectorToLocal(ship, movement);

        double x = localMovement.x;
        double z = localMovement.z;

        double sx = Math.signum(x) * EDGE_STEP;
        double sz = Math.signum(z) * EDGE_STEP;

        int guard = 0;

        // Сначала уменьшаем движение по X.
        while (Math.abs(x) > EPS &&
                !hasSupport(
                        ship,
                        localBox.move(x, 0.0, 0.0),
                        SUPPORT_ABOVE
                ) && guard++ < 128) {
            x = reduceToZero(x, sx);
        }

        // Затем движение по Z.
        guard = 0;

        while (Math.abs(z) > EPS &&
                !hasSupport(
                        ship,
                        localBox.move(0.0, 0.0, z),
                        SUPPORT_ABOVE
                ) && guard++ < 128) {
            z = reduceToZero(z, sz);
        }

        // И в последнюю очередь диагональное перемещение.
        guard = 0;

        while (Math.abs(x) > EPS &&
                Math.abs(z) > EPS &&
                !hasSupport(
                        ship,
                        localBox.move(x, 0.0, z),
                        SUPPORT_ABOVE
                ) && guard++ < 128) {

            x = reduceToZero(x, sx);
            z = reduceToZero(z, sz);
        }

        return localVectorToWorld(
                ship,
                new Vec3(x, movement.y, z)
        );
    }

    private static double reduceToZero(double value, double step) {
        double result = value - step;

        if (Math.signum(result) != Math.signum(value) ||
                Math.abs(result) < EPS) {
            return 0.0;
        }

        return result;
    }

    // ------------------------------------------------------------
    // 5. ПРЕОБРАЗОВАНИЕ КООРДИНАТ
    // ------------------------------------------------------------

    /**
     * Мировой AABB переводится в локальный AABB корабля.
     *
     * Это консервативное приближение для повёрнутого хитбокса.
     */
    private static AABB worldToLocalAabb(
            ShipEntity ship,
            AABB world
    ) {
        Vec3[] corners = {
                ship.worldToLocal(new Vec3(world.minX, world.minY, world.minZ)),
                ship.worldToLocal(new Vec3(world.maxX, world.minY, world.minZ)),
                ship.worldToLocal(new Vec3(world.maxX, world.minY, world.maxZ)),
                ship.worldToLocal(new Vec3(world.minX, world.minY, world.maxZ))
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

    private static Vec3 worldVectorToLocal(
            ShipEntity ship,
            Vec3 world
    ) {
        double r = Math.toRadians(ship.getShipYaw());

        double c = Math.cos(r);
        double s = Math.sin(r);

        return new Vec3(
                world.x * c + world.z * s,
                world.y,
                -world.x * s + world.z * c
        );
    }

    private static Vec3 localVectorToWorld(
            ShipEntity ship,
            Vec3 local
    ) {
        double r = Math.toRadians(ship.getShipYaw());

        double c = Math.cos(r);
        double s = Math.sin(r);

        return new Vec3(
                local.x * c - local.z * s,
                local.y,
                local.x * s + local.z * c
        );
    }
}
