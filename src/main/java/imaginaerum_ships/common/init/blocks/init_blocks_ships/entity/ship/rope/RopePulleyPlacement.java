package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.common.init.item.InitItemsShips;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.MastBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.PulleyBlock;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging.ShipHangingTransform;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class RopePulleyPlacement {

    private static final int CURVE_SAMPLES = 192;

    private static final double PICK_RADIUS = 0.28;

    private RopePulleyPlacement() {}

    public record Hit(
            UUID linkId,
            float parameter,
            double rayDistance,
            Vec3 position
    ) {}

    private record Candidate(
            UUID id,
            RopeSyncPayload.Link link
    ) {}

    private record CurveData(
            RopeCurve curve
    ) {}

    // =====================================================
    // FIND NEAREST ROPE
    // =====================================================

    public static Hit findNearest(
            Level level,
            Player player
    ) {
        Vec3 rayStart = player.getEyePosition();

        Vec3 rayDirection = player.getLookAngle().normalize();

        double range = player.blockInteractionRange();

        Vec3 rayEnd = rayStart.add(
                rayDirection.scale(range)
        );

        AABB searchBounds = new AABB(
                rayStart,
                rayEnd
        ).inflate(128.0);

        List<Candidate> candidates = getCandidates(level);

        if (candidates.isEmpty()) {
            return null;
        }

        Hit bestHit = null;

        double bestDistanceSqr =
                PICK_RADIUS * PICK_RADIUS;

        for (Candidate candidate : candidates) {

            CurveData data = buildCurve(
                    level,
                    player,
                    candidate,
                    searchBounds
            );

            if (data == null) {
                continue;
            }

            RopeCurve curve = data.curve();

            for (int i = 0; i <= CURVE_SAMPLES; i++) {

                float parameter =
                        (float) i / CURVE_SAMPLES;

                Vec3 point = curve.pointAtParameter(parameter);

                Vec3 fromRay = point.subtract(rayStart);

                double rayParameter = clamp(
                        fromRay.dot(rayDirection),
                        0.0,
                        range
                );

                Vec3 nearestRayPoint = rayStart.add(
                        rayDirection.scale(rayParameter)
                );

                double distanceSqr =
                        point.distanceToSqr(nearestRayPoint);

                if (distanceSqr >= bestDistanceSqr) {
                    continue;
                }

                bestDistanceSqr = distanceSqr;

                bestHit = new Hit(
                        candidate.id(),
                        parameter,
                        rayParameter,
                        point
                );
            }
        }

        if (bestHit == null) {
            return null;
        }

        // Не позволяем устанавливать шкив сквозь блоки.
        HitResult obstruction = level.clip(
                new ClipContext(
                        rayStart,
                        rayEnd,
                        ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,
                        player
                )
        );

        if (obstruction.getType() != HitResult.Type.MISS) {

            double obstructionDistance =
                    obstruction.getLocation().distanceTo(rayStart);

            if (obstructionDistance + 0.12
                    < bestHit.rayDistance()) {
                return null;
            }
        }

        return bestHit;
    }

    private static List<Candidate> getCandidates(Level level) {

        List<Candidate> result = new ArrayList<>();

        if (level instanceof ServerLevel serverLevel) {

            RopeConnectionsSavedData data =
                    RopeConnectionsSavedData.get(serverLevel);

            for (RopeConnectionsSavedData.LinkEntry entry
                    : data.getLinkEntriesSnapshot()) {

                result.add(
                        new Candidate(
                                entry.id(),
                                entry.link()
                        )
                );
            }

        } else {

            for (RopeSyncPayload.Link link : ClientRopeConnections.getLinks()) {
                result.add(new Candidate(null, link));
            }
        }

        return result;
    }

    // =====================================================
    // BUILD SAME ROPE CURVE AS RENDERER
    // =====================================================

    private static CurveData buildCurve(
            Level level,
            Player player,
            Candidate candidate,
            AABB searchBounds
    ) {
        RopeSyncPayload.Link link = candidate.link();

        RopeSyncPayload.Endpoint first = link.first();
        RopeSyncPayload.Endpoint second = link.second();

        ShipEntity firstShip = findShip(
                level,
                first.shipUuid(),
                searchBounds
        );

        ShipEntity secondShip = findShip(
                level,
                second.shipUuid(),
                searchBounds
        );

        if (first.shipUuid() != null && firstShip == null) {
            return null;
        }

        if (second.shipUuid() != null && secondShip == null) {
            return null;
        }

        BlockState firstState = getEndpointState(
                level,
                first,
                firstShip
        );

        BlockState secondState = getEndpointState(
                level,
                second,
                secondShip
        );

        if (!isAnchor(firstState) || !isAnchor(secondState)) {
            return null;
        }

        boolean sameShip =
                first.shipUuid() != null
                        && first.shipUuid().equals(second.shipUuid());

        Vec3 start;
        Vec3 end;

        ShipEntity renderShip = null;
        net.minecraft.world.level.BlockGetter collisionBlocks = null;

        if (sameShip) {

            if (firstShip == null) {
                return null;
            }

            renderShip = firstShip;

            Vec3 firstLocal = Vec3.atCenterOf(first.localPos());
            Vec3 secondLocal = Vec3.atCenterOf(second.localPos());

            Vec3 direction = secondLocal.subtract(firstLocal);

            start = firstLocal.add(
                    getAttachmentOffset(firstState, direction)
            );

            end = secondLocal.add(
                    getAttachmentOffset(
                            secondState,
                            direction.scale(-1.0)
                    )
            );

            if (link.slack() > 0.001f) {
                collisionBlocks = new ShipBlockGetter(firstShip);
            }

        } else {

            Vec3 firstCenter = resolveWorldCenter(
                    first,
                    firstShip
            );

            Vec3 secondCenter = resolveWorldCenter(
                    second,
                    secondShip
            );

            if (firstCenter == null || secondCenter == null) {
                return null;
            }

            Vec3 worldDirection = secondCenter.subtract(firstCenter);

            Vec3 firstDirection = firstShip == null
                    ? worldDirection
                    : firstShip.worldToLocal(secondCenter)
                    .subtract(firstShip.worldToLocal(firstCenter));

            Vec3 secondDirection = secondShip == null
                    ? worldDirection.scale(-1.0)
                    : secondShip.worldToLocal(firstCenter)
                    .subtract(secondShip.worldToLocal(secondCenter));

            start = resolveWorldPosition(
                    first,
                    firstShip,
                    getAttachmentOffset(firstState, firstDirection)
            );

            end = resolveWorldPosition(
                    second,
                    secondShip,
                    getAttachmentOffset(secondState, secondDirection)
            );

            if (first.shipUuid() == null
                    && second.shipUuid() == null
                    && link.slack() > 0.001f) {
                collisionBlocks = level;
            }
        }

        Vec3 line = end.subtract(start);

        double distance = line.length();

        if (distance < 0.001) {
            return null;
        }

        double sag = Math.min(
                1.25,
                distance * 0.16
        ) * link.slack();

        Vec3 sagDirection = getSagDirection(line);

        return new CurveData(
                new RopeCurve(
                        start,
                        end,
                        sag,
                        sagDirection,
                        collisionBlocks,
                        renderShip,
                        1.0f
                )
        );
    }

    public record PulleyHit(
            UUID pulleyId,
            float parameter,
            double rayDistance,
            Vec3 position
    ) {}
    private record PulleyCandidate(
            UUID id,
            float parameter,
            RopeSyncPayload.Link link
    ) {}
    public static PulleyHit findNearestSuspendedPulley(
            Level level,
            Player player
    ) {
        Vec3 rayStart = player.getEyePosition();
        Vec3 rayDirection = player.getLookAngle().normalize();

        double range = player.blockInteractionRange();

        Vec3 rayEnd = rayStart.add(
                rayDirection.scale(range)
        );

        AABB searchBounds = new AABB(
                rayStart,
                rayEnd
        ).inflate(128.0);

        List<PulleyCandidate> candidates = new ArrayList<>();

        if (level instanceof ServerLevel serverLevel) {

            RopeConnectionsSavedData data =
                    RopeConnectionsSavedData.get(serverLevel);

            for (RopeConnectionsSavedData.SuspendedPulleyEntry pulley
                    : data.getSuspendedPulleyEntriesSnapshot()) {

                RopeSyncPayload.Link carrier = data.getLink(
                        pulley.carrierLinkId()
                );

                if (carrier != null) {
                    candidates.add(new PulleyCandidate(
                            pulley.id(),
                            pulley.parameter(),
                            carrier
                    ));
                }
            }

        } else {

            for (RopePulleySyncPayload.Attachment pulley
                    : ClientRopePulleys.get()) {

                RopeSyncPayload.Link carrier = findCarrierLink(
                        ClientRopeConnections.getLinks(),
                        pulley
                );

                if (carrier != null) {
                    candidates.add(new PulleyCandidate(
                            pulley.id(),
                            pulley.parameter(),
                            carrier
                    ));
                }
            }
        }

        PulleyHit bestHit = null;

        double bestDistanceSqr = 0.36 * 0.36;

        for (PulleyCandidate candidate : candidates) {

            CurveData data = buildCurve(
                    level,
                    player,
                    new Candidate(candidate.id(), candidate.link()),
                    searchBounds
            );

            if (data == null) {
                continue;
            }

            Vec3 point = data.curve().pointAtParameter(
                    candidate.parameter()
            );

            Vec3 fromRay = point.subtract(rayStart);

            double rayParameter = clamp(
                    fromRay.dot(rayDirection),
                    0.0,
                    range
            );

            Vec3 nearestRayPoint = rayStart.add(
                    rayDirection.scale(rayParameter)
            );

            double distanceSqr = point.distanceToSqr(
                    nearestRayPoint
            );

            if (distanceSqr >= bestDistanceSqr) {
                continue;
            }

            bestDistanceSqr = distanceSqr;

            bestHit = new PulleyHit(
                    candidate.id(),
                    candidate.parameter(),
                    rayParameter,
                    point
            );
        }

        if (bestHit == null) {
            return null;
        }

        HitResult obstruction = level.clip(
                new ClipContext(
                        rayStart,
                        rayEnd,
                        ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,
                        player
                )
        );

        if (obstruction.getType() != HitResult.Type.MISS) {

            double obstructionDistance =
                    obstruction.getLocation().distanceTo(rayStart);

            if (obstructionDistance + 0.12 < bestHit.rayDistance()) {
                return null;
            }
        }

        return bestHit;
    }
    private static RopeSyncPayload.Link findCarrierLink(
            List<RopeSyncPayload.Link> links,
            RopePulleySyncPayload.Attachment attachment
    ) {
        for (RopeSyncPayload.Link link : links) {

            boolean direct =
                    link.first().equals(attachment.first())
                            && link.second().equals(attachment.second());

            boolean reversed =
                    link.first().equals(attachment.second())
                            && link.second().equals(attachment.first());

            if (direct || reversed) {
                return link;
            }
        }

        return null;
    }
    private static ShipEntity findShip(
            Level level,
            UUID uuid,
            AABB searchBounds
    ) {
        if (uuid == null) {
            return null;
        }

        for (ShipEntity ship : level.getEntitiesOfClass(
                ShipEntity.class,
                searchBounds,
                entity -> entity.getUUID().equals(uuid)
        )) {
            if (!ship.isRemoved() && ship.getPlot() != null) {
                return ship;
            }
        }

        return null;
    }

    private static BlockState getEndpointState(
            Level level,
            RopeSyncPayload.Endpoint endpoint,
            ShipEntity ship
    ) {
        if (endpoint.shipUuid() == null) {
            return level.getBlockState(endpoint.storagePos());
        }

        if (ship == null || ship.getPlot() == null) {
            return null;
        }

        return ship.getShipBlockState(endpoint.localPos());
    }

    private static Vec3 resolveWorldCenter(
            RopeSyncPayload.Endpoint endpoint,
            ShipEntity ship
    ) {
        if (endpoint.shipUuid() == null) {
            return Vec3.atCenterOf(endpoint.storagePos());
        }

        if (ship == null || ship.getPlot() == null) {
            return null;
        }

        BlockPos plotPos =
                ship.getPlot().toPlot(endpoint.localPos());

        return ShipHangingTransform.plotToWorld(
                ship,
                Vec3.atCenterOf(plotPos),
                1.0f
        );
    }

    private static Vec3 resolveWorldPosition(
            RopeSyncPayload.Endpoint endpoint,
            ShipEntity ship,
            Vec3 offset
    ) {
        if (endpoint.shipUuid() == null) {
            return Vec3.atCenterOf(endpoint.storagePos()).add(offset);
        }

        if (ship == null || ship.getPlot() == null) {
            return null;
        }

        BlockPos plotPos =
                ship.getPlot().toPlot(endpoint.localPos());

        return ShipHangingTransform.plotToWorld(
                ship,
                Vec3.atCenterOf(plotPos).add(offset),
                1.0f
        );
    }

    // =====================================================
    // ANCHOR OFFSETS
    // =====================================================

    private static boolean isAnchor(BlockState state) {
        return state != null && RopeAnchorSupport.isAnchor(state);
    }

    private static Vec3 getAttachmentOffset(
            BlockState state,
            Vec3 direction
    ) {
        if (state.getBlock() instanceof KxentBlock) {

            Direction facing = state.getValue(KxentBlock.FACING);

            return new Vec3(
                    facing.getStepX(),
                    facing.getStepY(),
                    facing.getStepZ()
            ).scale(0.025);
        }

        if (state.getBlock() instanceof PulleyBlock) {

            Direction facing = state.getValue(PulleyBlock.FACING);

            return new Vec3(
                    -facing.getStepX(),
                    -facing.getStepY(),
                    -facing.getStepZ()
            ).scale(3.5 / 16.0);
        }

        if (state.getBlock() instanceof MastBlock) {

            Direction.Axis axis =
                    state.getValue(RotatedPillarBlock.AXIS);

            double x = direction.x;
            double y = direction.y;
            double z = direction.z;

            return switch (axis) {

                case X -> {
                    if (Math.abs(y) >= Math.abs(z)) {
                        yield new Vec3(0, y >= 0 ? 0.25 : -0.25, 0);
                    }

                    yield new Vec3(0, 0, z >= 0 ? 0.25 : -0.25);
                }

                case Y -> {
                    if (Math.abs(x) >= Math.abs(z)) {
                        yield new Vec3(x >= 0 ? 0.25 : -0.25, 0, 0);
                    }

                    yield new Vec3(0, 0, z >= 0 ? 0.25 : -0.25);
                }

                case Z -> {
                    if (Math.abs(x) >= Math.abs(y)) {
                        yield new Vec3(x >= 0 ? 0.25 : -0.25, 0, 0);
                    }

                    yield new Vec3(0, y >= 0 ? 0.25 : -0.25, 0);
                }
            };
        }

        return Vec3.ZERO;
    }

    // =====================================================
    // SAG
    // =====================================================

    private static Vec3 getSagDirection(Vec3 line) {

        if (line.lengthSqr() < 0.000001) {
            return new Vec3(0, -1, 0);
        }

        Vec3 axis = line.normalize();

        Vec3 gravity = new Vec3(0, -1, 0);

        Vec3 perpendicular = gravity.subtract(
                axis.scale(gravity.dot(axis))
        );

        if (perpendicular.lengthSqr() > 0.0001) {
            return perpendicular.normalize();
        }

        Vec3 reference = Math.abs(axis.x) < 0.9
                ? new Vec3(1, 0, 0)
                : new Vec3(0, 0, 1);

        return reference.subtract(
                axis.scale(reference.dot(axis))
        ).normalize();
    }

    private static double clamp(
            double value,
            double min,
            double max
    ) {
        return Math.max(min, Math.min(max, value));
    }

    // =====================================================
    // SERVER PLACEMENT
    // =====================================================

    public static boolean tryPlaceFromPacket(ServerPlayer player) {

        if (!player.isAlive() || player.isSpectator()) {
            return false;
        }

        ItemStack stack = player.getMainHandItem();

        if (!stack.is(InitItemsShips.PULLEY.get())) {
            return false;
        }

        ServerLevel level = player.serverLevel();

        Hit hit = findNearest(level, player);

        if (hit == null || hit.linkId() == null) {
            return false;
        }

        return place(level, player, stack, hit);
    }

    public static boolean place(
            ServerLevel level,
            Player player,
            ItemStack stack,
            Hit hit
    ) {
        if (hit == null || hit.linkId() == null) {
            return false;
        }

        if (!stack.is(InitItemsShips.PULLEY.get())) {
            return false;
        }

        RopeConnectionsSavedData data =
                RopeConnectionsSavedData.get(level);

        if (!data.addSuspendedPulley(
                level,
                hit.linkId(),
                hit.parameter()
        )) {
            return false;
        }

        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }

        player.displayClientMessage(
                net.minecraft.network.chat.Component.literal(
                        "Подвесной шкив закреплён на канате."
                ),
                true
        );

        return true;
    }
}