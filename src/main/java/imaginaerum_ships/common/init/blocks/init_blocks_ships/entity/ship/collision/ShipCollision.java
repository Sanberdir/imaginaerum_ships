package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.*;

public final class ShipCollision {

    private static final double EPS = 1.0E-7;

    /**
     * Допуск «касания». Перекрытие меньше этого значения считается касанием,
     * а не проникновением. Без него float-погрешность после поворота в локальные
     * координаты позволяла сущности «просочиться» сквозь борт/днище.
     */
    private static final double CONTACT = 1.0E-5;
    private static final double STEP_SUPPORT_ABOVE = 0.05;
    private static final double SEARCH_RADIUS = 32.0;

    private static final double SUPPORT_ABOVE = 0.20;
    private static final double SUPPORT_BELOW = 0.08;

    private static final double EDGE_STEP = 0.05;

    private static final int PUSH_ITERATIONS = 4;

    private static final class TrackingState {
        int shipId;
        double animationDistance;
        int animationTick = Integer.MIN_VALUE;
        // Точка ног сущности в локальной системе корабля.
        Vec3 localPosition;

        // Мировая позиция этой точки при последнем обновлении.
        Vec3 worldAnchor;

        float shipYaw;

        int lastCarryTick = Integer.MIN_VALUE;

        // Накопленная дистанция до следующего звука шага (как moveDist/nextStep в ваниле).
        double stepProgress;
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
    // 1. ПЕРЕНОС СУЩНОСТИ ВМЕСТЕ С КОРАБЛЁМ + ВЫТАЛКИВАНИЕ
    // ------------------------------------------------------------

    /**
     * Вызывается непосредственно перед Entity.move().
     *
     * 1) Переносит сущность вместе с кораблём (если она на нём стоит).
     * 2) Выталкивает сущность из корпуса, если корабль «наехал» на неё
     *    (плавучесть, поворот) или она по какой-то причине оказалась внутри.
     */
    public static void beforeMove(Entity entity, Vec3 movement) {
        if (entity instanceof ShipEntity || entity.isRemoved()) return;

        if (!(entity instanceof Player)) {
            carryWithShip(entity);
            pushOutOfShips(entity);
        }

        updateGroundSupport(entity, movement);
    }
    /**
     * Сообщает ванильной системе движения, что сущность
     * стоит на поверхности корабля.
     *
     * Это необходимо для штатного алгоритма step-up,
     * который использует Entity.onGround().
     */
    public static void carryPlayerOnTick(Entity entity) {
        if (!(entity instanceof Player)
                || entity instanceof ShipEntity
                || entity.isRemoved()) {
            return;
        }

        Map<Entity, TrackingState> states =
                entity.level().isClientSide ? CLIENT : SERVER;

        TrackingState state;

        synchronized (states) {
            state = states.get(entity);
        }

        if (state == null) {
            return;
        }

        ShipEntity ship = getShip(entity, state);

        if (ship == null || ship.isRemoved()) {
            synchronized (states) {
                states.remove(entity);
            }
            return;
        }

        Vec3 oldCenter = entity.getBoundingBox().getCenter();

// Где находилась бы прежняя точка привязки после движения корабля
        Vec3 newAnchor = ship.localToWorldPhysics(state.localPosition);

// Перемещение именно корабля
        Vec3 shipDelta = newAnchor.subtract(state.worldAnchor);

// Добавляем движение корабля к текущей позиции игрока.
// Собственное движение игрока при этом не отменяется.
        if (shipDelta.lengthSqr() > EPS) {
            entity.setPos(
                    entity.getX() + shipDelta.x,
                    entity.getY() + shipDelta.y,
                    entity.getZ() + shipDelta.z
            );
        }

        state.worldAnchor = newAnchor;
        state.shipYaw = ship.getShipPhysicsYaw();

    }
    private static void updateGroundSupport(Entity entity, Vec3 movement) {
        if (entity.noPhysics || entity.isSpectator() || entity.isPassenger()) {
            return;
        }

        // Не устанавливаем onGround во время прыжка.
        if (movement.y > EPS) {
            return;
        }

        ShipEntity ship = findSupportShip(entity);

        if (ship == null) {
            return;
        }

        AABB localBox = worldToLocalAabb(
                ship,
                entity.getBoundingBox()
        );

        if (!hasSupport(ship, localBox, STEP_SUPPORT_ABOVE)) {
            return;
        }

        entity.setOnGround(true);
        entity.resetFallDistance();
    }
    private static void carryWithShip(Entity entity) {
        if (entity.level().isClientSide) {
            return;
        }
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

        Vec3 newAnchor = ship.localToWorldPhysics(state.localPosition);
        Vec3 delta = newAnchor.subtract(state.worldAnchor);

        if (delta.lengthSqr() > EPS) {
            entity.setPos(
                    entity.getX() + delta.x,
                    entity.getY() + delta.y,
                    entity.getZ() + delta.z
            );
        }
        float physicsYaw = ship.getShipPhysicsYaw();

        float deltaYaw = Mth.wrapDegrees(
                physicsYaw - state.shipYaw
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
            state.shipYaw = physicsYaw;
        }
    }
    /**
     * Проверяет столкновение с настоящими повернутыми collision boxes корабля.
     */
    private static Vec3 findOrientedPush(
            ShipEntity ship,
            AABB entityBox
    ) {
        Vec3 bestPush = null;
        double bestDistance = Double.MAX_VALUE;

        for (AABB localCollisionBox : ship.getCollisionBoxes()) {

            // Каждый реальный collision box корабля вращается вместе с ним.
            ShipOrientedBox orientedBox =
                    ShipOrientedBox.fromLocalAabb(ship, localCollisionBox);

            Vec3 push = orientedBox.getMinimumTranslation(entityBox);

            if (push == null) {
                continue;
            }

            double distance = push.lengthSqr();

            if (distance < bestDistance) {
                bestDistance = distance;
                bestPush = push;
            }
        }

        return bestPush;
    }
    /**
     * Если бокс сущности пересекается с коллизией корабля — сдвигает сущность
     * по оси минимального проникновения (X / Y / Z в локальной системе корабля).
     */
    private static void pushOutOfShips(Entity entity) {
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

            // Первый уровень: быстрый поиск по мировому AABB.
            if (!ship.getWorldShipBounds()
                    .inflate(0.5)
                    .intersects(entity.getBoundingBox())) {
                continue;
            }

            // Второй уровень: точная проверка повернутых боксов блоков.
            for (int i = 0; i < PUSH_ITERATIONS; i++) {

                AABB box = entity.getBoundingBox();

                Vec3 worldPush = findOrientedPush(ship, box);

                if (worldPush == null) {
                    break;
                }

                entity.setPos(
                        entity.getX() + worldPush.x,
                        entity.getY() + worldPush.y,
                        entity.getZ() + worldPush.z
                );
            }
        }
    }

    /**
     * Ищет самое «мелкое» проникновение среди коллизионных боксов корабля
     * и возвращает вектор выталкивания в локальных координатах (или null).
     */
    private static Vec3 findLocalPush(ShipEntity ship, AABB box) {
        double bestDepth = Double.MAX_VALUE;
        Vec3 best = null;

        for (AABB b : ship.getCollisionBoxes()) {
            double ox = Math.min(box.maxX, b.maxX) - Math.max(box.minX, b.minX);
            double oy = Math.min(box.maxY, b.maxY) - Math.max(box.minY, b.minY);
            double oz = Math.min(box.maxZ, b.maxZ) - Math.max(box.minZ, b.minZ);

            if (ox <= CONTACT || oy <= CONTACT || oz <= CONTACT) continue;

            // Сдвиг, после которого бокс окажется вплотную к препятствию.
            double dx = Math.abs(b.maxX - box.minX) < Math.abs(b.minX - box.maxX)
                    ? b.maxX - box.minX
                    : b.minX - box.maxX;

            double dy = Math.abs(b.maxY - box.minY) < Math.abs(b.minY - box.maxY)
                    ? b.maxY - box.minY
                    : b.minY - box.maxY;

            double dz = Math.abs(b.maxZ - box.minZ) < Math.abs(b.minZ - box.maxZ)
                    ? b.maxZ - box.minZ
                    : b.minZ - box.maxZ;

            double ax = Math.abs(dx);
            double ay = Math.abs(dy);
            double az = Math.abs(dz);

            double depth;
            Vec3 push;

            if (ax <= ay && ax <= az) {
                depth = ax;
                push = new Vec3(dx, 0.0, 0.0);
            } else if (ay <= az) {
                depth = ay;
                push = new Vec3(0.0, dy, 0.0);
            } else {
                depth = az;
                push = new Vec3(0.0, 0.0, dz);
            }

            if (depth < bestDepth) {
                bestDepth = depth;
                best = push;
            }
        }

        return best;
    }
    public static boolean intersectsShipCollision(
            Entity entity,
            AABB worldBox
    ) {
        if (entity == null || entity.isRemoved()) {
            return false;
        }

        AABB searchBounds = worldBox.inflate(1.05);

        List<ShipEntity> ships = ShipRegistry.intersecting(
                entity.level(),
                searchBounds
        );

        double shrinkX = Math.min(0.05, worldBox.getXsize() * 0.1);
        double shrinkZ = Math.min(0.05, worldBox.getZsize() * 0.1);

        // Создаём тестовый бокс.
        // Верх немного приподнят, чтобы точное касание палубы
        // не потерялось из-за строгой SAT-проверки.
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

                Vec3 push = orientedBox.getMinimumTranslation(testBox);

                if (push != null) {
                    return true;
                }
            }
        }

        return false;
    }
    // ------------------------------------------------------------
    // 2. ОТСЛЕЖИВАНИЕ СУЩНОСТИ НА КОРАБЛЕ
    // ------------------------------------------------------------
    public static double getShipAnimationDistance(Entity entity) {
        TrackingState state = getState(entity);

        if (state == null) {
            return -1.0;
        }

        // Если в текущем тике не было движения по палубе,
        // анимация должна затухать до нуля.
        if (state.animationTick != entity.tickCount) {
            return 0.0;
        }

        return state.animationDistance;
    }
    public static void afterMove(Entity entity, Vec3 movement) {

        if (entity instanceof ShipEntity || entity.isRemoved()) return;

        updateGroundSupport(entity, movement);

        ShipEntity ship = findSupportShip(entity);

        if (ship == null) {
            removeState(entity);
            return;
        }

        // Запускаем оригинальное поведение блока под ногами.
        // При прыжке stepOn вызывать не нужно.
        if (movement.y <= EPS && entity.onGround()) {
            applyStepOn(entity, ship);

            if (!entity.isAlive()) {
                removeState(entity);
                return;
            }
        }

        TrackingState previous = getState(entity);
        boolean sameShip = previous != null && previous.shipId == ship.getId();

        TrackingState state = new TrackingState();

        state.shipId = ship.getId();

        Vec3 center = entity.getBoundingBox().getCenter();
        Vec3 localCenter = ship.worldToLocalPhysics(center);

        state.localPosition = localCenter;
        state.worldAnchor = center;
        state.shipYaw = ship.getShipPhysicsYaw();
        state.lastCarryTick = entity.tickCount;

// Считаем только движение относительно корабля.
        if (sameShip) {
            double dx = localCenter.x - previous.localPosition.x;
            double dz = localCenter.z - previous.localPosition.z;

            double previousDistance =
                    previous.animationTick == entity.tickCount
                            ? previous.animationDistance
                            : 0.0;

            state.animationDistance =
                    previousDistance + Math.sqrt(dx * dx + dz * dz);
        }

        state.animationTick = entity.tickCount;

        if (sameShip) {
            state.stepProgress = previous.stepProgress;
        }

        updateFootsteps(entity, ship, sameShip ? previous : null, state);

        Map<Entity, TrackingState> map = states(entity);

        synchronized (map) {
            map.put(entity, state);
        }
    }
    /**
     * Вызывает оригинальный Block.stepOn() для блока,
     * на котором находится сущность.
     */
    private static void applyStepOn(Entity entity, ShipEntity ship) {
        ShipPlot plot = ship.getPlot();

        if (plot == null) return;

        AABB localBox = worldToLocalAabb(
                ship,
                entity.getBoundingBox()
        );

        BlockPos localPos = findStepOnBlock(
                entity,
                ship,
                plot,
                localBox
        );

        if (localPos == null) return;

        BlockPos plotPos = plot.toPlot(localPos);

        // Берём фактическое состояние из настоящего plot-чанка.
        BlockState state = entity.level().getBlockState(plotPos);

        if (state.isAir()) return;

        // Оригинальный ванильный вызов.
        state.getBlock().stepOn(
                entity.level(),
                plotPos,
                state,
                entity
        );
    }

    /**
     * Ищет блок, чья верхняя поверхность поддерживает сущность.
     *
     * Учитывает реальную форму коллизии блока, а не только его координаты.
     */
    private static BlockPos findStepOnBlock(
            Entity entity,
            ShipEntity ship,
            ShipPlot plot,
            AABB localBox
    ) {
        int minX = Mth.floor(localBox.minX);
        int maxX = Mth.floor(localBox.maxX - EPS);

        int minY = Mth.floor(
                localBox.minY - SUPPORT_BELOW - 1.0
        );

        int maxY = Mth.floor(
                localBox.minY + STEP_SUPPORT_ABOVE
        );

        int minZ = Mth.floor(localBox.minZ);
        int maxZ = Mth.floor(localBox.maxZ - EPS);

        double centerX = (localBox.minX + localBox.maxX) * 0.5;
        double centerZ = (localBox.minZ + localBox.maxZ) * 0.5;

        double bestScore = Double.MAX_VALUE;
        BlockPos bestPos = null;

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {

                    BlockPos localPos = new BlockPos(x, y, z);

                    if (!plot.canHold(localPos)) continue;

                    // Индекс корабля позволяет быстро пропустить пустые блоки.
                    BlockState indexedState = ship.getShipBlockState(localPos);

                    if (indexedState.isAir()) continue;

                    BlockPos plotPos = plot.toPlot(localPos);

                    BlockState state = entity.level().getBlockState(plotPos);

                    if (state.isAir()) continue;

                    // Получаем настоящую форму коллизии блока.
                    VoxelShape shape = state.getCollisionShape(
                            entity.level(),
                            plotPos,
                            CollisionContext.of(entity)
                    );

                    if (shape.isEmpty()) continue;

                    for (AABB shapeBox : shape.toAabbs()) {

                        // VoxelShape хранит координаты относительно блока.
                        double shapeMinX = x + shapeBox.minX;
                        double shapeMaxX = x + shapeBox.maxX;

                        double shapeMaxY = y + shapeBox.maxY;

                        double shapeMinZ = z + shapeBox.minZ;
                        double shapeMaxZ = z + shapeBox.maxZ;

                        // Проверяем горизонтальное пересечение.
                        double overlapX = Math.min(
                                localBox.maxX,
                                shapeMaxX
                        ) - Math.max(
                                localBox.minX,
                                shapeMinX
                        );

                        double overlapZ = Math.min(
                                localBox.maxZ,
                                shapeMaxZ
                        ) - Math.max(
                                localBox.minZ,
                                shapeMinZ
                        );

                        if (overlapX <= EPS || overlapZ <= EPS) {
                            continue;
                        }

                        // Проверяем расстояние от ног до верхней поверхности.
                        double verticalGap = localBox.minY - shapeMaxY;

                        if (verticalGap < -SUPPORT_BELOW
                                || verticalGap > STEP_SUPPORT_ABOVE) {
                            continue;
                        }

                        // При нескольких кандидатах предпочитаем блок,
                        // расположенный ближе к центру сущности.
                        double closestX = Mth.clamp(
                                centerX,
                                shapeMinX,
                                shapeMaxX
                        );

                        double closestZ = Mth.clamp(
                                centerZ,
                                shapeMinZ,
                                shapeMaxZ
                        );

                        double dx = centerX - closestX;
                        double dz = centerZ - closestZ;

                        double score =
                                Math.abs(verticalGap) * 1000.0
                                        + dx * dx
                                        + dz * dz;

                        if (score < bestScore) {
                            bestScore = score;
                            bestPos = localPos;
                        }
                    }
                }
            }
        }

        return bestPos;
    }
    // ------------------------------------------------------------
    // 2.1 ЗВУК ШАГОВ НА КОРАБЛЕ
    // ------------------------------------------------------------

    /**
     * Ваниль берёт блок под ногами из мира (getOnPos), а блоков корабля там нет,
     * поэтому на палубе тихо. Здесь шаги считаются по локальному смещению
     * (перенос кораблём в расчёт не входит) и играют звук блока палубы.
     */
    private static void updateFootsteps(
            Entity entity,
            ShipEntity ship,
            TrackingState previous,
            TrackingState state
    ) {
        if (!(entity instanceof LivingEntity living)) return;

        if (previous == null
                || !entity.onGround()
                || entity.isInWater()
                || entity.isPassenger()
                || living.isShiftKeyDown()) {
            return;
        }

        double dx = state.localPosition.x - previous.localPosition.x;
        double dz = state.localPosition.z - previous.localPosition.z;

        // Как в ваниле: moveDist += дистанция * 0.6, шаг — каждую единицу.
        state.stepProgress += Math.sqrt(dx * dx + dz * dz) * 0.6;

        if (state.stepProgress <= 1.0) return;

        state.stepProgress = 0.0;

        BlockState below = getBlockUnderFeet(ship, state.localPosition);

        if (below.isAir()) return;

        SoundType sound = below.getSoundType();

        entity.playSound(
                sound.getStepSound(),
                sound.getVolume() * 0.15F,
                sound.getPitch()
        );
    }

    /**
     * Блок палубы под ногами. Если прямо под ногами воздух (забор, стена —
     * их коллизия выше блока), берём блок ниже.
     */
    private static BlockState getBlockUnderFeet(ShipEntity ship, Vec3 localFeet) {
        BlockPos pos = BlockPos.containing(localFeet.x, localFeet.y - 0.2, localFeet.z);
        BlockState state = ship.getShipBlockState(pos);

        if (state.isAir()) {
            state = ship.getShipBlockState(pos.below());
        }

        return state;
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

        AABB search = worldBox.inflate(
                0.25,
                SUPPORT_ABOVE + SUPPORT_BELOW,
                0.25
        );

        for (ShipEntity ship : ShipRegistry.intersecting(
                entity.level(),
                search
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

        List<ShipEntity> ships = ShipRegistry.intersecting(
                entity.level(),
                swept.inflate(0.5)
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
    private static Vec3 clipAgainstShip(
            Entity entity,
            ShipEntity ship,
            AABB worldBox,
            Vec3 worldMotion
    ) {
        // Переводим тело и направление движения в координаты корабля.
        AABB localBox = worldToLocalAabb(ship, worldBox);
        Vec3 localMotion = worldVectorToLocal(ship, worldMotion);

        // Максимальная высота автоматического подъёма сущности.
        double maxUpStep = Math.max(0.0F, entity.maxUpStep());

        // Область поиска препятствий.
        // По Y учитываем пространство над игроком, необходимое для подъёма.
        AABB localSweep = localBox
                .expandTowards(localMotion)
                .inflate(
                        0.02,
                        Math.max(0.02, maxUpStep + 0.02),
                        0.02
                );

        List<AABB> obstacles = new ArrayList<>();

        for (AABB block : ship.getCollisionBoxes()) {
            if (localSweep.intersects(block)) {
                obstacles.add(block);
            }
        }

        if (obstacles.isEmpty()) {
            return worldMotion;
        }

        // ------------------------------------------------------------
        // 1. Обычное перемещение без подъёма.
        // ------------------------------------------------------------

        Vec3 clipped = clipMotion(
                localBox,
                localMotion,
                obstacles
        );

        boolean collidedX =
                Math.abs(clipped.x - localMotion.x) > EPS;

        boolean collidedZ =
                Math.abs(clipped.z - localMotion.z) > EPS;

        boolean horizontalCollision = collidedX || collidedZ;

        // Если сущность двигалась вниз и столкнулась с поверхностью,
        // считаем, что она приземлилась в этом тике.
        boolean hitGround =
                localMotion.y < -EPS
                        && Math.abs(clipped.y - localMotion.y) > EPS;

        // ------------------------------------------------------------
        // 2. Проверяем, разрешён ли подъём.
        // ------------------------------------------------------------

        boolean canStep =
                maxUpStep > EPS
                        && (entity.onGround() || hitGround)
                        && horizontalCollision;

        if (!canStep) {
            if (!collidedX
                    && !collidedZ
                    && Math.abs(clipped.y - localMotion.y) <= EPS) {
                return worldMotion;
            }

            return localVectorToWorld(ship, clipped);
        }

        // Если в этом тике произошло приземление,
        // сначала ставим базовый AABB на поверхность.
        double baseYOffset = hitGround ? clipped.y : 0.0;

        AABB stepBase = localBox.move(
                0.0,
                baseYOffset,
                0.0
        );

        double flatDistanceSqr =
                clipped.x * clipped.x
                        + clipped.z * clipped.z;

        // ------------------------------------------------------------
        // 3. Собираем возможные высоты подъёма.
        // ------------------------------------------------------------

        TreeSet<Double> stepHeights = new TreeSet<>();

        double minimumStepHeight = Math.max(0.0, clipped.y);

        for (AABB obstacle : obstacles) {
            // Высота верхней поверхности относительно ног сущности.
            double height = obstacle.maxY - stepBase.minY;

            if (height <= minimumStepHeight + EPS) {
                continue;
            }

            if (height > maxUpStep + CONTACT) {
                continue;
            }

            stepHeights.add(Math.min(height, maxUpStep));
        }

        // ------------------------------------------------------------
        // 4. Пробуем подняться на каждую найденную поверхность.
        //    Сначала пробуем меньшие высоты, как в Minecraft.
        // ------------------------------------------------------------

        for (double stepHeight : stepHeights) {

            Vec3 attempt = clipMotion(
                    stepBase,
                    new Vec3(
                            localMotion.x,
                            stepHeight,
                            localMotion.z
                    ),
                    obstacles
            );

            double attemptDistanceSqr =
                    attempt.x * attempt.x
                            + attempt.z * attempt.z;

            // Подъём не помог пройти дальше обычного движения.
            if (attemptDistanceSqr <= flatDistanceSqr + EPS) {
                continue;
            }

            // --------------------------------------------------------
            // 5. После подъёма разрешаем вертикальное движение вниз.
            // --------------------------------------------------------

            AABB steppedBox = stepBase.move(attempt);

            // Сколько вертикального движения ещё осталось
            // после первоначального перемещения и подъёма.
            double remainingY =
                    localMotion.y - (baseYOffset + attempt.y);

            double resolvedDown = remainingY;

            for (AABB obstacle : obstacles) {
                resolvedDown = clipY(
                        steppedBox,
                        obstacle,
                        resolvedDown
                );
            }

            Vec3 stepped = new Vec3(
                    attempt.x,
                    baseYOffset + attempt.y + resolvedDown,
                    attempt.z
            );

            // Подъём действительно позволил пройти дальше.
            return localVectorToWorld(ship, stepped);
        }

        // Ни одна высота подъёма не помогла.
        if (!collidedX
                && !collidedZ
                && Math.abs(clipped.y - localMotion.y) <= EPS) {
            return worldMotion;
        }

        return localVectorToWorld(ship, clipped);
    }
    /**
     * Разрешает движение AABB относительно списка коллизионных боксов.
     *
     * Сохраняет существующий порядок разрешения столкновений:
     * Y -> X -> Z.
     */
    /**
     * Разрешает движение AABB относительно списка коллизионных боксов.
     *
     * Сохраняет существующий порядок разрешения столкновений:
     * Y -> X -> Z.
     */
    private static Vec3 clipMotion(
            AABB box,
            Vec3 motion,
            List<AABB> obstacles
    ) {
        double dy = motion.y;

        for (AABB obstacle : obstacles) {
            dy = clipY(box, obstacle, dy);
        }

        AABB moved = box.move(0.0, dy, 0.0);

        double dx = motion.x;

        for (AABB obstacle : obstacles) {
            dx = clipX(moved, obstacle, dx);
        }

        moved = moved.move(dx, 0.0, 0.0);

        double dz = motion.z;

        for (AABB obstacle : obstacles) {
            dz = clipZ(moved, obstacle, dz);
        }

        return new Vec3(dx, dy, dz);
    }
    private static double clipX(AABB box, AABB obstacle, double value) {
        if (obstacle.maxY <= box.minY + CONTACT ||
                obstacle.minY >= box.maxY - CONTACT ||
                obstacle.maxZ <= box.minZ + CONTACT ||
                obstacle.minZ >= box.maxZ - CONTACT) {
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
        if (obstacle.maxX <= box.minX + CONTACT ||
                obstacle.minX >= box.maxX - CONTACT ||
                obstacle.maxZ <= box.minZ + CONTACT ||
                obstacle.minZ >= box.maxZ - CONTACT) {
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
        if (obstacle.maxY <= box.minY + CONTACT ||
                obstacle.minY >= box.maxY - CONTACT ||
                obstacle.maxX <= box.minX + CONTACT ||
                obstacle.minX >= box.maxX - CONTACT) {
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

    // ------------------------------------------------------------
    // 4. SHIFT — УДЕРЖАНИЕ НА КРАЮ ПАЛУБЫ
    // ------------------------------------------------------------
    public static Vec3 maybeBackOffFromEdge(
            Player player,
            Vec3 movement,
            MoverType moverType
    ) {
        if (!player.isShiftKeyDown()) return null;

        if (player.getAbilities().flying) return null;

        if (movement.y > 0.0) return null;

        if (moverType != MoverType.SELF
                && moverType != MoverType.PLAYER) {
            return null;
        }

        TrackingState state = getState(player);
        ShipEntity ship = getShip(player, state);

        if (ship == null) return null;

        float maxUpStep = player.maxUpStep();

        AABB bounds = player.getBoundingBox();

        // Проверяем, есть ли под игроком поверхность корабля.
        if (wouldSlideOff(
                player, ship, bounds,
                0.0, 0.0, maxUpStep
        )) {
            return null;
        }

        Vec3 localMovement = worldVectorToLocal(ship, movement);

        double xMovement = localMovement.x;
        double zMovement = localMovement.z;

        double step = 0.05;

        double signedStepX = Math.signum(xMovement) * step;
        double signedStepZ = Math.signum(zMovement) * step;

        int guard = 0;

        // Сначала уменьшаем движение по X.
        while (xMovement != 0.0
                && wouldSlideOff(
                player, ship, bounds,
                xMovement, 0.0, maxUpStep
        )
                && guard++ < 128) {

            if (Math.abs(xMovement) <= step) {
                xMovement = 0.0;
                break;
            }

            xMovement -= signedStepX;
        }

        guard = 0;

        // Затем по Z.
        while (zMovement != 0.0
                && wouldSlideOff(
                player, ship, bounds,
                0.0, zMovement, maxUpStep
        )
                && guard++ < 128) {

            if (Math.abs(zMovement) <= step) {
                zMovement = 0.0;
                break;
            }

            zMovement -= signedStepZ;
        }

        guard = 0;

        // После этого проверяем диагональное перемещение.
        while (xMovement != 0.0
                && zMovement != 0.0
                && wouldSlideOff(
                player, ship, bounds,
                xMovement, zMovement, maxUpStep
        )
                && guard++ < 128) {

            if (Math.abs(xMovement) <= step) {
                xMovement = 0.0;
            } else {
                xMovement -= signedStepX;
            }

            if (Math.abs(zMovement) <= step) {
                zMovement = 0.0;
            } else {
                zMovement -= signedStepZ;
            }
        }

        return localVectorToWorld(
                ship,
                new Vec3(xMovement, movement.y, zMovement)
        );
    }

    private static boolean wouldSlideOff(
            Player player,
            ShipEntity ship,
            AABB bounds,
            double localXMovement,
            double localZMovement,
            float fallDistance
    ) {
        Vec3 worldMovement = localVectorToWorld(
                ship,
                new Vec3(localXMovement, 0.0, localZMovement)
        );

        AABB boundsToCheck = new AABB(
                bounds.minX + worldMovement.x,
                bounds.minY - fallDistance - 1.0E-5,
                bounds.minZ + worldMovement.z,

                bounds.maxX + worldMovement.x,
                bounds.minY,
                bounds.maxZ + worldMovement.z
        );

        return !intersectsShipCollision(player, boundsToCheck);
    }
    private static AABB worldToLocalAabb(
            ShipEntity ship,
            AABB world
    ) {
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

    private static Vec3 worldVectorToLocal(
            ShipEntity ship,
            Vec3 world
    ) {
        double r = Math.toRadians(ship.getShipPhysicsYaw());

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
        double r = Math.toRadians(ship.getShipPhysicsYaw());

        double c = Math.cos(r);
        double s = Math.sin(r);

        return new Vec3(
                local.x * c - local.z * s,
                local.y,
                local.x * s + local.z * c
        );
    }
}