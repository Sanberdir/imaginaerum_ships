package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.MastBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.PulleyBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public final class RopeCollisionManager {

    private static final int CURVE_SEGMENTS = 96;
    private static final double ROPE_RADIUS = 0.075;
    private static final double MAX_SAG = 1.25;
    private static final double EPSILON = 1.0E-5;
    private static final double SUPPORT_BELOW = 0.08;
    private static final double SUPPORT_SAMPLE_TOLERANCE = 0.18;
    private static final double MAX_CARRY_DISTANCE = MAX_SAG + 0.25;
    private static final Map<Level, TickCurveCache> CURVE_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    private record CollisionCurveKey(
            long startX,
            long startY,
            long startZ,
            long endX,
            long endY,
            long endZ,
            long sag,
            long directionX,
            long directionY,
            long directionZ,
            Object collisionOwner,
            boolean collisionEnabled
    ) {}

    private static final class TickCurveCache {

        final long gameTime;
        final Map<CollisionCurveKey, RopeCurve> curves = new HashMap<>();

        TickCurveCache(long gameTime) {
            this.gameTime = gameTime;
        }
    }

    private static final class CollisionBuildContext {

        final Map<UUID, ResolvedEndpoint> pulleyPositions = new HashMap<>();

        final Map<CollisionCurveKey, RopeCurve> curves;

        CollisionBuildContext(Map<CollisionCurveKey, RopeCurve> curves) {
            this.curves = curves;
        }
    }

    private static CollisionBuildContext createBuildContext(Level level) {
        long gameTime = level.getGameTime();

        synchronized (CURVE_CACHE) {
            TickCurveCache cached = CURVE_CACHE.get(level);

            if (cached == null || cached.gameTime != gameTime) {
                cached = new TickCurveCache(gameTime);
                CURVE_CACHE.put(level, cached);
            }

            return new CollisionBuildContext(cached.curves);
        }
    }
    private static RopeCurve getOrCreateCurve(
            Level level,
            CollisionBuildContext context,
            Vec3 start,
            Vec3 end,
            double sag,
            Vec3 sagDirection,
            BlockGetter collisionBlocks,
            ShipEntity sameShip
    ) {
        Vec3 sagAxis = sagDirection == null
                || sagDirection.lengthSqr() < 0.000001
                ? new Vec3(0.0, -1.0, 0.0)
                : sagDirection.normalize();

        double safeSag = Double.isFinite(sag)
                ? Math.max(0.0, sag)
                : 0.0;

        Object collisionOwner = sameShip != null
                ? sameShip
                : level;

        CollisionCurveKey key = new CollisionCurveKey(
                Double.doubleToLongBits(start.x),
                Double.doubleToLongBits(start.y),
                Double.doubleToLongBits(start.z),

                Double.doubleToLongBits(end.x),
                Double.doubleToLongBits(end.y),
                Double.doubleToLongBits(end.z),

                Double.doubleToLongBits(safeSag),

                Double.doubleToLongBits(sagAxis.x),
                Double.doubleToLongBits(sagAxis.y),
                Double.doubleToLongBits(sagAxis.z),

                collisionOwner,
                collisionBlocks != null && safeSag > 0.000001
        );

        synchronized (context.curves) {
            RopeCurve cached = context.curves.get(key);

            if (cached != null) {
                return cached;
            }

            RopeCurve created = new RopeCurve(
                    start,
                    end,
                    safeSag,
                    sagAxis,
                    collisionBlocks,
                    null,
                    0.0F
            );

            context.curves.put(key, created);

            return created;
        }
    }
    private static final Map<Level, LinkCache> SERVER_LINK_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final Map<Entity, SupportSample> SUPPORT_SAMPLES =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final Map<Entity, Long> LAST_CARRY_TICK =
            Collections.synchronizedMap(new WeakHashMap<>());

    private RopeCollisionManager() {}

    private record SupportSample(double x, double z, double surfaceY, long gameTime) {}

    private record LinkCache(long gameTime, List<RopeSyncPayload.Link> links) {}

    private record ResolvedEndpoint(ShipEntity ship, Vec3 position, BlockState state) {
        Vec3 toWorld() {
            return ship == null ? position : ship.localToWorldPhysics(position);
        }
    }

    // =========================================================
    // PUBLIC API
    // =========================================================

    /**
     * Поднимает сущность вместе с канатом,
     * если поверхность каната поднялась с прошлого тика.
     */
    public static void carryWithRopes(Entity entity) {
        if (entity.isRemoved() || entity.noPhysics || entity.isSpectator() || entity.isPassenger())
            return;

        Level level = entity.level();
        long gameTime = level.getGameTime();

        // Не переносим одну сущность несколько раз за тик.
        synchronized (LAST_CARRY_TICK) {
            Long previousTick = LAST_CARRY_TICK.get(entity);
            if (previousTick != null && previousTick == gameTime) return;
            LAST_CARRY_TICK.put(entity, gameTime);
        }

        SupportSample previous;
        synchronized (SUPPORT_SAMPLES) {
            previous = SUPPORT_SAMPLES.get(entity);
        }

        if (previous == null || previous.gameTime() >= gameTime) return;

        // Не используем устаревшие данные после долгого отсутствия движения.
        if (previous.gameTime() < gameTime - 1) {
            SUPPORT_SAMPLES.remove(entity);
            return;
        }

        AABB entityBox = entity.getBoundingBox();

        if (Math.abs(entityBox.minY - previous.surfaceY()) > SUPPORT_SAMPLE_TOLERANCE) {
            SUPPORT_SAMPLES.remove(entity);
            return;
        }

        double centerX = (entityBox.minX + entityBox.maxX) * 0.5;
        double centerZ = (entityBox.minZ + entityBox.maxZ) * 0.5;

        if (Math.abs(centerX - previous.x()) > 0.75
                || Math.abs(centerZ - previous.z()) > 0.75) {
            SUPPORT_SAMPLES.remove(entity);
            return;
        }

        double currentSurface = findRopeSurfaceNear(
                level, previous.x(), previous.z(), previous.surfaceY(), entity.getBbWidth());

        if (!Double.isFinite(currentSurface)) return;

        double lift = currentSurface - previous.surfaceY();
        if (lift <= EPSILON || lift > MAX_CARRY_DISTANCE) return;

        double safeLift = resolveSafeLift(entity, lift);
        if (safeLift <= EPSILON) return;

        entity.setPos(entity.getX(), entity.getY() + safeLift, entity.getZ());
        entity.setOnGround(true);
        entity.resetFallDistance();

        synchronized (SUPPORT_SAMPLES) {
            SUPPORT_SAMPLES.put(entity, new SupportSample(
                    previous.x(), previous.z(), previous.surfaceY() + safeLift, gameTime));
        }
    }

    /**
     * Проверяет, находится ли LivingEntity рядом с вертикальным канатом.
     */
    public static boolean isOnVerticalRope(LivingEntity entity) {
        if (entity.isRemoved()
                || entity.noPhysics
                || entity.isSpectator()
                || entity.isPassenger()) {
            return false;
        }

        Level level = entity.level();
        AABB contactBox = entity.getBoundingBox().inflate(0.20, 0.06, 0.20);

        // Один контекст на всю проверку.
        // Кривые и положения подвесных шкивов будут переиспользоваться.
        CollisionBuildContext context = createBuildContext(level);

        for (RopeSyncPayload.Link link : getLinks(level)) {

            ResolvedEndpoint first = resolveEndpoint(
                    level,
                    link.first(),
                    link.second(),
                    context
            );

            ResolvedEndpoint second = resolveEndpoint(
                    level,
                    link.second(),
                    link.first(),
                    context
            );

            if (first == null || second == null) {
                continue;
            }

            Vec3 start = first.toWorld();
            Vec3 end = second.toWorld();
            Vec3 direction = end.subtract(start);

            double vertical = Math.abs(direction.y);

            double horizontal = Math.sqrt(
                    direction.x * direction.x
                            + direction.z * direction.z
            );

            // Разрешаем лазать только по преимущественно вертикальным канатам.
            if (vertical < 0.25 || horizontal > vertical * 0.45) {
                continue;
            }

            List<AABB> ropeBoxes = new ArrayList<>();

            appendLinkBoxes(
                    level,
                    link,
                    contactBox,
                    ropeBoxes,
                    context
            );

            for (AABB ropeBox : ropeBoxes) {
                if (ropeBox.intersects(contactBox)) {
                    return true;
                }
            }
        }

        return false;
    }

    public static void updateSupportSample(Entity entity) {
        if (entity.isRemoved() || entity.noPhysics || entity.isSpectator() || entity.isPassenger()) {
            SUPPORT_SAMPLES.remove(entity);
            return;
        }

        AABB box = entity.getBoundingBox();
        double surfaceY = findRopeSurfaceAtFeet(entity.level(), box);

        if (!Double.isFinite(surfaceY)) {
            SUPPORT_SAMPLES.remove(entity);
            return;
        }

        SUPPORT_SAMPLES.put(entity, new SupportSample(
                (box.minX + box.maxX) * 0.5,
                (box.minZ + box.maxZ) * 0.5,
                surfaceY,
                entity.level().getGameTime()
        ));
    }

    /**
     * Находит поверхность каната непосредственно под ногами.
     */
    private static double findRopeSurfaceAtFeet(Level level, AABB entityBox) {
        AABB search = new AABB(
                entityBox.minX, entityBox.minY - SUPPORT_SAMPLE_TOLERANCE, entityBox.minZ,
                entityBox.maxX, entityBox.minY + SUPPORT_SAMPLE_TOLERANCE, entityBox.maxZ
        ).inflate(0.05, 0.0, 0.05);

        double bestY = Double.NEGATIVE_INFINITY;

        for (AABB ropeBox : getCollisionBoxes(level, search)) {
            boolean overlapX = entityBox.maxX > ropeBox.minX + EPSILON
                    && entityBox.minX < ropeBox.maxX - EPSILON;

            boolean overlapZ = entityBox.maxZ > ropeBox.minZ + EPSILON
                    && entityBox.minZ < ropeBox.maxZ - EPSILON;

            if (!overlapX || !overlapZ) continue;

            double difference = entityBox.minY - ropeBox.maxY;

            if (difference < -SUPPORT_SAMPLE_TOLERANCE
                    || difference > SUPPORT_SAMPLE_TOLERANCE) continue;

            bestY = Math.max(bestY, ropeBox.maxY);
        }

        return bestY;
    }

    /**
     * Ищет новую высоту поверхности в сохранённой точке каната.
     */
    private static double findRopeSurfaceNear(
            Level level, double x, double z, double previousY, float entityWidth) {

        double halfWidth = Math.max(0.30, entityWidth * 0.5);

        AABB search = new AABB(
                x - halfWidth, previousY - SUPPORT_SAMPLE_TOLERANCE, z - halfWidth,
                x + halfWidth, previousY + MAX_CARRY_DISTANCE, z + halfWidth
        );

        double bestY = Double.NEGATIVE_INFINITY;

        for (AABB ropeBox : getCollisionBoxes(level, search)) {
            boolean overlapsX = ropeBox.maxX > x - halfWidth && ropeBox.minX < x + halfWidth;
            boolean overlapsZ = ropeBox.maxZ > z - halfWidth && ropeBox.minZ < z + halfWidth;

            if (!overlapsX || !overlapsZ) continue;

            double top = ropeBox.maxY;

            if (top < previousY - SUPPORT_SAMPLE_TOLERANCE
                    || top > previousY + MAX_CARRY_DISTANCE) continue;

            bestY = Math.max(bestY, top);
        }

        return bestY;
    }

    /**
     * Не позволяет подъёму протолкнуть сущность сквозь потолок.
     */
    private static double resolveSafeLift(Entity entity, double requestedLift) {
        AABB originalBox = entity.getBoundingBox();
        int steps = Math.max(1, (int) Math.ceil(requestedLift / 0.05));
        double safeLift = 0.0;

        for (int i = 1; i <= steps; i++) {
            double candidate = requestedLift * i / steps;
            AABB movedBox = originalBox.move(0.0, candidate, 0.0);

            if (!entity.level().noCollision(entity, movedBox)) break;
            safeLift = candidate;
        }

        return safeLift;
    }

    /**
     * Если натягивающийся канат вошёл в хитбокс игрока снизу,
     * поднимает игрока до верхней поверхности каната.
     *
     * Вызывается перед каждым Entity.move().
     */
    public static void resolveRopePenetration(Entity entity) {
        if (entity.isRemoved() || entity.noPhysics || entity.isSpectator() || entity.isPassenger())
            return;

        AABB playerBox = entity.getBoundingBox();
        AABB search = playerBox.inflate(
                ROPE_RADIUS + 0.1, MAX_SAG + 0.3, ROPE_RADIUS + 0.1);

        List<AABB> ropeBoxes = getCollisionBoxes(entity.level(), search);
        if (ropeBoxes.isEmpty()) return;

        double targetY = playerBox.minY;

        for (AABB ropeBox : ropeBoxes) {
            if (ropeBox.maxX <= playerBox.minX + EPSILON
                    || ropeBox.minX >= playerBox.maxX - EPSILON
                    || ropeBox.maxZ <= playerBox.minZ + EPSILON
                    || ropeBox.minZ >= playerBox.maxZ - EPSILON) continue;

            if (ropeBox.minY >= playerBox.maxY - EPSILON) continue;
            if (ropeBox.maxY <= playerBox.minY + EPSILON) continue;

            double ropeCenterY = (ropeBox.minY + ropeBox.maxY) * 0.5;

            if (ropeCenterY > playerBox.minY + entity.getBbHeight() * 0.55) continue;
            targetY = Math.max(targetY, ropeBox.maxY);
        }

        double requestedLift = targetY - playerBox.minY + EPSILON;
        if (requestedLift <= EPSILON) return;

        requestedLift = Math.min(requestedLift, MAX_CARRY_DISTANCE);

        double safeLift = 0.0;
        int steps = Math.max(1, (int) Math.ceil(requestedLift / 0.025));

        for (int i = 1; i <= steps; i++) {
            double candidate = requestedLift * i / steps;
            AABB candidateBox = playerBox.move(0.0, candidate, 0.0);

            if (!entity.level().noCollision(entity, candidateBox)) break;
            safeLift = candidate;
        }

        if (safeLift <= EPSILON) return;

        entity.setPos(entity.getX(), entity.getY() + safeLift, entity.getZ());
        entity.setOnGround(true);
        entity.resetFallDistance();
    }

    public static List<AABB> getCollisionBoxes(Level level, AABB query) {
        List<RopeSyncPayload.Link> links = getLinks(level);

        if (links.isEmpty()) {
            return List.of();
        }

        AABB search = query.inflate(0.02);

        List<AABB> result = new ArrayList<>();

        CollisionBuildContext context = createBuildContext(level);

        for (RopeSyncPayload.Link link : links) {
            appendLinkBoxes(
                    level,
                    link,
                    search,
                    result,
                    context
            );
        }

        return result;
    }

    /**
     * Проверяет, находится ли нижняя сторона сущности
     * на коллизионной поверхности каната.
     */
    public static boolean hasSupport(Level level, AABB entityBox, double tolerance) {
        AABB search = new AABB(
                entityBox.minX, entityBox.minY - tolerance - SUPPORT_BELOW, entityBox.minZ,
                entityBox.maxX, entityBox.maxY + 0.02, entityBox.maxZ
        );

        for (AABB ropeBox : getCollisionBoxes(level, search)) {
            boolean overlapX = entityBox.maxX > ropeBox.minX + EPSILON
                    && entityBox.minX < ropeBox.maxX - EPSILON;

            boolean overlapZ = entityBox.maxZ > ropeBox.minZ + EPSILON
                    && entityBox.minZ < ropeBox.maxZ - EPSILON;

            if (!overlapX || !overlapZ) continue;

            double difference = entityBox.minY - ropeBox.maxY;

            if (difference >= -SUPPORT_BELOW && difference <= tolerance) return true;
        }

        return false;
    }

    /**
     * Вызывается при изменении серверного списка соединений.
     */
    public static void invalidate(Level level) {
        synchronized (SERVER_LINK_CACHE) {
            SERVER_LINK_CACHE.remove(level);
        }
        synchronized (CURVE_CACHE) {
            CURVE_CACHE.remove(level);
        }
    }

    // =========================================================
    // LINK SNAPSHOT
    // =========================================================

    private static List<RopeSyncPayload.Link> getLinks(Level level) {
        if (level.isClientSide) return ClientRopeConnections.getLinks();
        if (!(level instanceof ServerLevel serverLevel)) return List.of();

        long gameTime = level.getGameTime();

        synchronized (SERVER_LINK_CACHE) {
            LinkCache cached = SERVER_LINK_CACHE.get(level);
            if (cached != null && cached.gameTime == gameTime) return cached.links;
        }

        List<RopeSyncPayload.Link> snapshot =
                RopeConnectionsSavedData.get(serverLevel).getLinksSnapshot();

        synchronized (SERVER_LINK_CACHE) {
            SERVER_LINK_CACHE.put(level, new LinkCache(gameTime, snapshot));
        }

        return snapshot;
    }

    // =========================================================
    // BUILD COLLISION
    // =========================================================

    private static void appendLinkBoxes(
            Level level,
            RopeSyncPayload.Link link,
            AABB search,
            List<AABB> result,
            CollisionBuildContext context
    ){

        ResolvedEndpoint first = resolveEndpoint(
                level, link.first(), link.second(), context
        );

        ResolvedEndpoint second = resolveEndpoint(
                level, link.second(), link.first(), context
        );

        if (first == null || second == null) return;

        ShipEntity sameShip = first.ship != null && first.ship == second.ship
                ? first.ship : null;

        Vec3 worldStart = first.toWorld();
        Vec3 worldEnd = second.toWorld();

        if (worldStart.distanceToSqr(worldEnd) < 0.0025) return;

        Vec3 curveStart = sameShip != null ? first.position : worldStart;
        Vec3 curveEnd = sameShip != null ? second.position : worldEnd;
        double distance = curveStart.distanceTo(curveEnd);

        double maxSag = Math.min(MAX_SAG, distance * 0.16);

        AABB roughBounds = createBounds(worldStart, worldEnd)
                .inflate(maxSag + ROPE_RADIUS + 0.05);

        if (!roughBounds.intersects(search)) return;

        float slack = level.isClientSide
                ? ClientRopeConnections.getRenderSlack(link)
                : link.slack();

        Vec3 sagDirection = getSagDirection(
                curveStart, curveEnd, first.state, second.state);

        BlockGetter collisionBlocks = sameShip != null
                ? new ShipBlockGetter(sameShip)
                : level;

        RopeCurve curve = getOrCreateCurve(
                level,
                context,
                curveStart,
                curveEnd,
                maxSag * slack,
                sagDirection,
                collisionBlocks,
                sameShip
        );

        Vec3 previous = curve.pointAtParameter(0.0);
        if (sameShip != null) previous = sameShip.localToWorldPhysics(previous);

        for (int i = 1; i <= CURVE_SEGMENTS; i++) {
            double t = (double) i / CURVE_SEGMENTS;
            Vec3 current = curve.pointAtParameter(t);

            if (sameShip != null) current = sameShip.localToWorldPhysics(current);

            AABB segmentBox = createBounds(previous, current).inflate(ROPE_RADIUS);
            if (segmentBox.intersects(search)) result.add(segmentBox);

            previous = current;
        }
    }

    private static ResolvedEndpoint resolveEndpoint(
            Level level,
            RopeSyncPayload.Endpoint endpoint,
            RopeSyncPayload.Endpoint otherEndpoint,
            CollisionBuildContext context
    ) {
        // Подвесной шкив — виртуальная точка на другом канате.
        if (endpoint.isSuspendedPulley()) {
            return resolveSuspendedPulley(level, endpoint, context);
        }

        Vec3 otherWorldPosition = resolveEndpointCenter(
                level,
                otherEndpoint,
                context
        );
        if (otherWorldPosition == null) return null;

        if (endpoint.shipUuid() != null) {
            ShipEntity ship = ShipRegistry.findByUUID(level, endpoint.shipUuid());
            if (ship == null || ship.isRemoved()) return null;

            BlockState state = ship.getShipBlockState(endpoint.localPos());
            if (!isRopeAnchor(state)) return null;

            Vec3 center = Vec3.atCenterOf(endpoint.localPos());
            Vec3 otherLocalPosition = ship.worldToLocalPhysics(otherWorldPosition);
            Vec3 direction = otherLocalPosition.subtract(center);
            Vec3 localPosition = center.add(getAttachmentOffset(state, direction));

            return new ResolvedEndpoint(ship, localPosition, state);
        }

        BlockState state = level.getBlockState(endpoint.storagePos());
        if (!isRopeAnchor(state)) return null;

        Vec3 center = Vec3.atCenterOf(endpoint.storagePos());
        Vec3 direction = otherWorldPosition.subtract(center);
        Vec3 worldPosition = center.add(getAttachmentOffset(state, direction));

        return new ResolvedEndpoint(null, worldPosition, state);
    }
    private static ResolvedEndpoint resolveSuspendedPulley(
            Level level,
            RopeSyncPayload.Endpoint endpoint,
            CollisionBuildContext context
    ) {
        if (!endpoint.isSuspendedPulley()) {
            return null;
        }

        UUID pulleyId = endpoint.pulleyId();

        if (pulleyId == null) {
            return null;
        }

        if (context.pulleyPositions.containsKey(pulleyId)) {
            return context.pulleyPositions.get(pulleyId);
        }

        ResolvedEndpoint result = resolveSuspendedPulleyUncached(
                level,
                endpoint,
                context
        );

        context.pulleyPositions.put(pulleyId, result);

        return result;
    }
    private static ResolvedEndpoint resolveSuspendedPulleyUncached(
            Level level,
            RopeSyncPayload.Endpoint endpoint,
            CollisionBuildContext context
    ) {
        if (!endpoint.isSuspendedPulley()) return null;

        UUID pulleyId = endpoint.pulleyId();
        RopeSyncPayload.Link carrier = null;
        float parameter = Float.NaN;

        // Сервер: получаем несущий канат из SavedData.
        if (level instanceof ServerLevel serverLevel) {
            RopeConnectionsSavedData data = RopeConnectionsSavedData.get(serverLevel);

            for (RopeConnectionsSavedData.SuspendedPulleyEntry pulley
                    : data.getSuspendedPulleyEntriesSnapshot()) {

                if (!pulley.id().equals(pulleyId)) continue;

                carrier = data.getLink(pulley.carrierLinkId());
                parameter = pulley.parameter();
                break;
            }
        } else {
            // Клиент: получаем привязку из синхронизированного списка.
            for (RopePulleySyncPayload.Attachment pulley : ClientRopePulleys.get()) {
                if (!pulley.id().equals(pulleyId)) continue;

                carrier = findCarrierLink(
                        ClientRopeConnections.getLinks(),
                        pulley
                );

                parameter = pulley.parameter();
                break;
            }
        }

        if (carrier == null || !Float.isFinite(parameter)) return null;

        // Несущий канат должен иметь реальные блоки-якоря.
        if (carrier.first().isSuspendedPulley()
                || carrier.second().isSuspendedPulley()) {
            return null;
        }

        ResolvedEndpoint first = resolveEndpoint(
                level,
                carrier.first(),
                carrier.second(),
                context
        );

        ResolvedEndpoint second = resolveEndpoint(
                level,
                carrier.second(),
                carrier.first(),
                context
        );

        if (first == null || second == null) return null;

        ShipEntity sameShip = first.ship != null && first.ship == second.ship
                ? first.ship : null;

        Vec3 worldStart = first.toWorld();
        Vec3 worldEnd = second.toWorld();

        Vec3 curveStart = sameShip != null ? first.position : worldStart;
        Vec3 curveEnd = sameShip != null ? second.position : worldEnd;

        double distance = curveStart.distanceTo(curveEnd);
        if (distance < 0.001) return null;

        float slack = level.isClientSide
                ? ClientRopeConnections.getRenderSlack(carrier)
                : carrier.slack();

        slack = Math.max(0.0f, Math.min(1.0f, slack));

        double sag = Math.min(MAX_SAG, distance * 0.16) * slack;

        BlockGetter collisionBlocks = sameShip != null
                ? new ShipBlockGetter(sameShip)
                : level;

        RopeCurve carrierCurve = getOrCreateCurve(
                level,
                context,
                curveStart,
                curveEnd,
                sag,
                getSagDirection(curveStart, curveEnd, first.state, second.state),
                collisionBlocks,
                sameShip
        );

        Vec3 pulleyPosition = carrierCurve.pointAtParameter(parameter);

        // Для шкива на одном корабле сохраняем локальные координаты.
        // Для остальных случаев используем мировые координаты.
        return new ResolvedEndpoint(sameShip, pulleyPosition, null);
    }
    private static RopeSyncPayload.Link findCarrierLink(
            List<RopeSyncPayload.Link> links,
            RopePulleySyncPayload.Attachment attachment
    ) {
        for (RopeSyncPayload.Link link : links) {
            boolean direct = link.first().equals(attachment.first())
                    && link.second().equals(attachment.second());

            boolean reversed = link.first().equals(attachment.second())
                    && link.second().equals(attachment.first());

            if (direct || reversed) return link;
        }

        return null;
    }
    private static boolean isRopeAnchor(BlockState state) {
        return RopeAnchorSupport.isAnchor(state);
    }

    private static Vec3 resolveEndpointCenter(
            Level level,
            RopeSyncPayload.Endpoint endpoint,
            CollisionBuildContext context
    ){
        if (endpoint.isSuspendedPulley()) {
            ResolvedEndpoint resolved = resolveSuspendedPulley(
                    level,
                    endpoint,
                    context
            );

            return resolved == null ? null : resolved.toWorld();
        }

        if (endpoint.shipUuid() != null) {
            ShipEntity ship = ShipRegistry.findByUUID(level, endpoint.shipUuid());
            if (ship == null || ship.isRemoved()) return null;

            return ship.localToWorldPhysics(Vec3.atCenterOf(endpoint.localPos()));
        }

        return Vec3.atCenterOf(endpoint.storagePos());
    }

    // =========================================================
    // ANCHOR OFFSETS
    // =========================================================

    private static Vec3 getAttachmentOffset(BlockState state, Vec3 direction) {
        if (state.getBlock() instanceof KxentBlock) {
            Direction facing = state.getValue(KxentBlock.FACING);
            return new Vec3(facing.getStepX(), facing.getStepY(), facing.getStepZ()).scale(0.10);
        }

        if (state.getBlock() instanceof PulleyBlock) {
            Direction facing = state.getValue(PulleyBlock.FACING);
            return new Vec3(-facing.getStepX(), -facing.getStepY(), -facing.getStepZ())
                    .scale(3.5 / 16.0);
        }

        if (state.getBlock() instanceof MastBlock)
            return Vec3.ZERO;

        return Vec3.ZERO;
    }

    // =========================================================
    // SAG DIRECTION
    // =========================================================

    private static Vec3 getSagDirection(
            Vec3 start, Vec3 end, BlockState firstState, BlockState secondState) {

        Vec3 line = end.subtract(start);
        if (line.lengthSqr() < 0.000001) return new Vec3(0.0, -1.0, 0.0);

        Vec3 axis = line.normalize();
        Vec3 gravity = new Vec3(0.0, -1.0, 0.0);
        Vec3 gravityPerpendicular = gravity.subtract(axis.scale(gravity.dot(axis)));

        if (gravityPerpendicular.lengthSqr() > 0.0001)
            return gravityPerpendicular.normalize();

        Vec3 first = getWallNormal(firstState);
        Vec3 second = getWallNormal(secondState);
        Vec3 fallback = null;

        if (first != null && second != null) {
            fallback = first.add(second);
            if (fallback.lengthSqr() < 0.000001) fallback = first;
        } else if (first != null) {
            fallback = first;
        } else if (second != null) {
            fallback = second;
        }

        if (fallback != null) {
            fallback = fallback.subtract(axis.scale(fallback.dot(axis)));
            if (fallback.lengthSqr() > 0.000001) return fallback.normalize();
        }

        Vec3 reference = Math.abs(axis.x) < 0.9
                ? new Vec3(1.0, 0.0, 0.0)
                : new Vec3(0.0, 0.0, 1.0);

        Vec3 side = reference.subtract(axis.scale(reference.dot(axis)));
        return side.normalize();
    }

    private static Vec3 getWallNormal(BlockState state) {
        if (state == null) return null;

        Direction facing;

        if (state.getBlock() instanceof KxentBlock) {
            facing = state.getValue(KxentBlock.FACING);
        } else if (state.getBlock() instanceof PulleyBlock) {
            facing = state.getValue(PulleyBlock.FACING);
        } else {
            return null;
        }

        if (facing.getAxis() == Direction.Axis.Y) return null;

        return new Vec3(
                facing.getStepX(), facing.getStepY(), facing.getStepZ()
        ).normalize();
    }

    // =========================================================
    // AABB
    // =========================================================

    private static AABB createBounds(Vec3 a, Vec3 b) {
        return new AABB(
                Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z),
                Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z)
        );
    }
}