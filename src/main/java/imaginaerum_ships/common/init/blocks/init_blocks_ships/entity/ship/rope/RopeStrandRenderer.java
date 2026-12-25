
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import imaginaerum_ships.ImaginaerumShips;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.MastBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.PulleyBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging.ShipHangingTransform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import net.minecraft.util.RandomSource;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;


@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        value = Dist.CLIENT
)
public final class RopeStrandRenderer {

    private static final double MAX_RENDER_DISTANCE_SQR =
            160.0 * 160.0;

    private static final RenderType ROPE_RENDER_TYPE =
            RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS);

    private static boolean modelInfoPrinted = false;

    private RopeStrandRenderer() {}


    // =========================================================
    // RENDER EVENT
    // =========================================================

    @SubscribeEvent
    public static void onRenderLevel(
            RenderLevelStageEvent event
    ) {
        if (event.getStage()
                != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        ClientLevel level = minecraft.level;

        if (level == null) {
            return;
        }

        List<RopeSyncPayload.Link> links =
                ClientRopeConnections.getLinks();

        if (links.isEmpty()) {
            return;
        }

        // -----------------------------------------------------
        // LOAD MODELS
        // -----------------------------------------------------

        BakedModel jointModel =
                minecraft.getModelManager().getModel(
                        RopeModelRegistration.ROPE_JOINT_MODEL
                );

        BakedModel segmentModel =
                minecraft.getModelManager().getModel(
                        RopeModelRegistration.ROPE_SEGMENT_MODEL
                );

        List<BakedQuad> jointQuads =
                collectQuads(jointModel);

        List<BakedQuad> segmentQuads =
                collectQuads(segmentModel);

        if (!modelInfoPrinted) {
            System.out.println(
                    "[SHIP ROPE MODEL] joint quads = "
                            + jointQuads.size()
                            + ", segment quads = "
                            + segmentQuads.size()
            );

            modelInfoPrinted = true;
        }

        if (jointQuads.isEmpty() || segmentQuads.isEmpty()) {
            return;
        }
        BakedModel pulleyModel =
                minecraft.getModelManager().getModel(
                        RopeModelRegistration.ROPE_PULLEY_MODEL
                );

        List<BakedQuad> pulleyQuads =
                collectQuads(pulleyModel);
        // -----------------------------------------------------
        // RENDER CONTEXT
        // -----------------------------------------------------

        float partialTick =
                minecraft.getTimer()
                        .getGameTimeDeltaPartialTick(false);

        Vec3 cameraPosition =
                event.getCamera().getPosition();

        PoseStack poseStack =
                event.getPoseStack();

        MultiBufferSource.BufferSource buffers =
                minecraft.renderBuffers().bufferSource();

        VertexConsumer ropeConsumer =
                buffers.getBuffer(ROPE_RENDER_TYPE);

        boolean rendered = false;

        // -----------------------------------------------------
        // RENDER EACH CONNECTION
        // -----------------------------------------------------

        for (RopeSyncPayload.Link link : links) {

            float renderSlack =
                    ClientRopeConnections.getRenderSlack(link);

            Vec3 start = resolveEndpoint(
                    level,
                    link.first(),
                    link.second(),
                    partialTick
            );

            Vec3 end = resolveEndpoint(
                    level,
                    link.second(),
                    link.first(),
                    partialTick
            );

            if (start == null || end == null) {
                continue;
            }

            if (start.distanceToSqr(cameraPosition)
                    > MAX_RENDER_DISTANCE_SQR
                    && end.distanceToSqr(cameraPosition)
                    > MAX_RENDER_DISTANCE_SQR) {
                continue;
            }

            if (start.distanceToSqr(end) < 0.05 * 0.05) {
                continue;
            }

            boolean bothWorld =
                    link.first().shipUuid() == null
                            && link.second().shipUuid() == null;

            ShipEntity ropeShip =
                    findSharedShip(level, link);

            // -------------------------------------------------
            // ПОВТОРНАЯ ПРОВЕРКА СОСТОЯНИЙ ЯКОРЕЙ
            // -------------------------------------------------

            BlockState firstState = resolveEndpointState(
                    level,
                    link.first()
            );

            BlockState secondState = resolveEndpointState(
                    level,
                    link.second()
            );

            if (!isValidRopeEndpoint(
                    level, link.first(), firstState, partialTick
            ) || !isValidRopeEndpoint(
                    level, link.second(), secondState, partialTick
            )) {
                continue;
            }

            BlockGetter collisionBlocks = null;

            Vec3 curveStart = start;
            Vec3 curveEnd = end;

            // -------------------------------------------------
            // КОРАБЕЛЬНЫЙ КАНАТ
            // -------------------------------------------------

            if (ropeShip != null && ropeShip.getPlot() != null) {

                firstState = ropeShip.getShipBlockState(
                        link.first().localPos()
                );

                secondState = ropeShip.getShipBlockState(
                        link.second().localPos()
                );

                if (!isValidRopeEndpoint(
                        level, link.first(), firstState, partialTick
                ) || !isValidRopeEndpoint(
                        level, link.second(), secondState, partialTick
                )) {
                    continue;
                }

                Vec3 firstLocal = Vec3.atCenterOf(
                        link.first().localPos()
                );

                Vec3 secondLocal = Vec3.atCenterOf(
                        link.second().localPos()
                );

                Vec3 direction = secondLocal.subtract(firstLocal);

                curveStart = firstLocal.add(
                        getAttachmentOffset(firstState, direction)
                );

                curveEnd = secondLocal.add(
                        getAttachmentOffset(
                                secondState,
                                direction.scale(-1.0)
                        )
                );

                collisionBlocks = new ShipBlockGetter(ropeShip);
            }

            // -------------------------------------------------
            // КАНАТ В ОБЫЧНОМ МИРЕ
            // -------------------------------------------------

            else if (bothWorld) {
                collisionBlocks = level;
            }

            // -------------------------------------------------
            // SAG DIRECTION
            // -------------------------------------------------

            Vec3 sagDirection = getSagDirection(
                    curveStart,
                    curveEnd,
                    firstState,
                    secondState
            );

            // -------------------------------------------------
            // LIGHT
            // -------------------------------------------------

            ShipEntity lightShip =
                    resolveLightShip(level, link);

            // -------------------------------------------------
            // RENDER
            // -------------------------------------------------

            RopeMeshRenderer.render(
                    level,
                    lightShip,
                    jointQuads,
                    segmentQuads,
                    ropeConsumer,
                    poseStack,
                    curveStart,
                    curveEnd,
                    cameraPosition,
                    renderSlack,
                    sagDirection,
                    collisionBlocks,
                    ropeShip,
                    partialTick
            );

            rendered = true;
        }
        if (!pulleyQuads.isEmpty()) {

            rendered |= renderPulleyAttachments(
                    level,
                    links,
                    pulleyQuads,
                    ropeConsumer,
                    poseStack,
                    cameraPosition,
                    partialTick
            );
        }
        if (rendered) {
            buffers.endBatch(ROPE_RENDER_TYPE);
        }
    }
    private static Vec3 resolveSuspendedPulleyPosition(
            ClientLevel level,
            UUID pulleyId,
            float partialTick
    ) {
        RopePulleySyncPayload.Attachment attachment = null;

        for (RopePulleySyncPayload.Attachment candidate
                : ClientRopePulleys.get()) {

            if (candidate.id().equals(pulleyId)) {
                attachment = candidate;
                break;
            }
        }

        if (attachment == null) {
            return null;
        }

        RopeSyncPayload.Link carrier = findCarrierLink(
                ClientRopeConnections.getLinks(),
                attachment
        );

        if (carrier == null) {
            return null;
        }

        Vec3 start = resolveEndpoint(
                level,
                carrier.first(),
                carrier.second(),
                partialTick
        );

        Vec3 end = resolveEndpoint(
                level,
                carrier.second(),
                carrier.first(),
                partialTick
        );

        if (start == null || end == null) {
            return null;
        }

        float slack = ClientRopeConnections.getRenderSlack(carrier);

        BlockState firstState = resolveEndpointState(
                level,
                carrier.first()
        );

        BlockState secondState = resolveEndpointState(
                level,
                carrier.second()
        );

        ShipEntity ropeShip = findSharedShip(level, carrier);

        Vec3 curveStart = start;
        Vec3 curveEnd = end;

        BlockGetter collisionBlocks = null;

        boolean bothWorld =
                carrier.first().shipUuid() == null
                        && carrier.second().shipUuid() == null;

        if (ropeShip != null && ropeShip.getPlot() != null) {

            Vec3 firstLocal = Vec3.atCenterOf(
                    carrier.first().localPos()
            );

            Vec3 secondLocal = Vec3.atCenterOf(
                    carrier.second().localPos()
            );

            Vec3 direction = secondLocal.subtract(firstLocal);

            curveStart = firstLocal.add(
                    getAttachmentOffset(firstState, direction)
            );

            curveEnd = secondLocal.add(
                    getAttachmentOffset(
                            secondState,
                            direction.scale(-1.0)
                    )
            );

            if (slack > 0.001f) {
                collisionBlocks = new ShipBlockGetter(ropeShip);
            }

        } else if (bothWorld && slack > 0.001f) {

            collisionBlocks = level;
        }

        Vec3 line = curveEnd.subtract(curveStart);

        double distance = line.length();

        if (distance < 0.001) {
            return null;
        }

        double sag = Math.min(
                1.25,
                distance * 0.16
        ) * slack;

        Vec3 sagDirection = getSagDirection(
                curveStart,
                curveEnd,
                firstState,
                secondState
        );

        RopeCurve curve = new RopeCurve(
                curveStart,
                curveEnd,
                sag,
                sagDirection,
                collisionBlocks,
                ropeShip,
                partialTick
        );

        return curve.pointAtParameter(attachment.parameter());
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


    private static boolean renderPulleyAttachments(
            ClientLevel level,
            List<RopeSyncPayload.Link> links,
            List<BakedQuad> pulleyQuads,
            VertexConsumer consumer,
            PoseStack poseStack,
            Vec3 cameraPosition,
            float partialTick
    ) {
        boolean rendered = false;

        for (RopePulleySyncPayload.Attachment attachment
                : ClientRopePulleys.get()) {

            RopeSyncPayload.Link link = findCarrierLink(
                    links,
                    attachment
            );

            if (link == null) {
                continue;
            }

            float slack = ClientRopeConnections.getRenderSlack(link);

            Vec3 start = resolveEndpoint(
                    level,
                    link.first(),
                    link.second(),
                    partialTick
            );

            Vec3 end = resolveEndpoint(
                    level,
                    link.second(),
                    link.first(),
                    partialTick
            );

            if (start == null || end == null) {
                continue;
            }

            if (start.distanceToSqr(cameraPosition)
                    > MAX_RENDER_DISTANCE_SQR
                    && end.distanceToSqr(cameraPosition)
                    > MAX_RENDER_DISTANCE_SQR) {
                continue;
            }

            boolean bothWorld =
                    link.first().shipUuid() == null
                            && link.second().shipUuid() == null;

            ShipEntity ropeShip = findSharedShip(level, link);

            BlockState firstState = resolveEndpointState(
                    level,
                    link.first()
            );

            BlockState secondState = resolveEndpointState(
                    level,
                    link.second()
            );

            if (!isRopeAnchor(firstState)
                    || !isRopeAnchor(secondState)) {
                continue;
            }

            Vec3 curveStart = start;
            Vec3 curveEnd = end;

            BlockGetter collisionBlocks = null;

            // Канат между двумя точками одного корабля
            // строим в локальном пространстве корабля.
            if (ropeShip != null && ropeShip.getPlot() != null) {

                firstState = ropeShip.getShipBlockState(
                        link.first().localPos()
                );

                secondState = ropeShip.getShipBlockState(
                        link.second().localPos()
                );

                if (!isRopeAnchor(firstState)
                        || !isRopeAnchor(secondState)) {
                    continue;
                }

                Vec3 firstLocal = Vec3.atCenterOf(
                        link.first().localPos()
                );

                Vec3 secondLocal = Vec3.atCenterOf(
                        link.second().localPos()
                );

                Vec3 direction = secondLocal.subtract(firstLocal);

                curveStart = firstLocal.add(
                        getAttachmentOffset(firstState, direction)
                );

                curveEnd = secondLocal.add(
                        getAttachmentOffset(
                                secondState,
                                direction.scale(-1.0)
                        )
                );

                if (slack > 0.001f) {
                    collisionBlocks = new ShipBlockGetter(ropeShip);
                }

            } else if (bothWorld && slack > 0.001f) {

                collisionBlocks = level;
            }

            Vec3 sagDirection = getSagDirection(
                    curveStart,
                    curveEnd,
                    firstState,
                    secondState
            );

            ShipEntity lightShip = resolveLightShip(level, link);

            RopeMeshRenderer.renderPulley(
                    level,
                    lightShip,
                    pulleyQuads,
                    consumer,
                    poseStack,
                    curveStart,
                    curveEnd,
                    cameraPosition,
                    slack,
                    sagDirection,
                    collisionBlocks,
                    ropeShip,
                    partialTick,
                    attachment.parameter()
            );

            rendered = true;
        }

        return rendered;
    }
    // =========================================================
    // MODEL QUADS
    // =========================================================

    private static List<BakedQuad> collectQuads(
            BakedModel model
    ) {
        List<BakedQuad> result = new ArrayList<>();

        for (Direction direction : Direction.values()) {

            result.addAll(
                    model.getQuads(
                            null,
                            direction,
                            RandomSource.create(42L)
                    )
            );
        }

        result.addAll(
                model.getQuads(
                        null,
                        null,
                        RandomSource.create(42L)
                )
        );

        return result;
    }


    // =========================================================
    // FIND SHIP
    // =========================================================

    private static ShipEntity findShip(
            ClientLevel level,
            UUID uuid
    ) {
        for (Entity entity : level.entitiesForRendering()) {

            if (entity instanceof ShipEntity ship
                    && ship.getUUID().equals(uuid)) {

                return ship;
            }
        }

        return null;
    }


    private static ShipEntity findSharedShip(
            ClientLevel level,
            RopeSyncPayload.Link link
    ) {
        UUID firstUuid = link.first().shipUuid();
        UUID secondUuid = link.second().shipUuid();

        if (firstUuid == null
                || secondUuid == null
                || !firstUuid.equals(secondUuid)) {
            return null;
        }

        return findShip(level, firstUuid);
    }


    private static ShipEntity resolveLightShip(
            ClientLevel level,
            RopeSyncPayload.Link link
    ) {
        UUID first = link.first().shipUuid();
        UUID second = link.second().shipUuid();

        if (first == null || !first.equals(second)) {
            return null;
        }

        return findShip(level, first);
    }


    // =========================================================
    // ENDPOINT POSITION
    // =========================================================

    private static Vec3 resolveEndpoint(
            ClientLevel level,
            RopeSyncPayload.Endpoint endpoint,
            RopeSyncPayload.Endpoint otherEndpoint,
            float partialTick
    ) {
        if (endpoint.isSuspendedPulley()) {
            return resolveSuspendedPulleyPosition(
                    level,
                    endpoint.pulleyId(),
                    partialTick
            );
        }
        BlockState state = resolveEndpointState(level, endpoint);

        if (!isRopeAnchor(state)) {
            return null;
        }

        Vec3 center = resolveEndpointCenter(
                level,
                endpoint,
                partialTick
        );

        Vec3 otherCenter = resolveEndpointCenter(
                level,
                otherEndpoint,
                partialTick
        );

        if (center == null || otherCenter == null) {
            return null;
        }

        Vec3 direction = otherCenter.subtract(center);

        // Для корабля направление переводим
        // в локальную систему координат корабля.
        if (endpoint.shipUuid() != null) {

            ShipEntity ship = findShip(
                    level,
                    endpoint.shipUuid()
            );

            if (ship == null || ship.isRemoved()) {
                return null;
            }

            if (endpoint.shipUuid().equals(otherEndpoint.shipUuid())) {

                direction = Vec3.atCenterOf(otherEndpoint.localPos())
                        .subtract(Vec3.atCenterOf(endpoint.localPos()));

            } else {

                direction = ship.worldToLocal(otherCenter)
                        .subtract(ship.worldToLocal(center));
            }

            Vec3 offset = getAttachmentOffset(state, direction);

            return ShipHangingTransform.plotToWorld(
                    ship,
                    Vec3.atCenterOf(endpoint.storagePos()).add(offset),
                    partialTick
            );
        }

        return center.add(
                getAttachmentOffset(state, direction)
        );
    }
    private static Vec3 resolveEndpointCenter(
            ClientLevel level,
            RopeSyncPayload.Endpoint endpoint,
            float partialTick
    ) {
        if (endpoint.shipUuid() != null) {

            ShipEntity ship = findShip(
                    level,
                    endpoint.shipUuid()
            );

            if (ship == null || ship.isRemoved()) {
                return null;
            }

            return ShipHangingTransform.plotToWorld(
                    ship,
                    Vec3.atCenterOf(endpoint.storagePos()),
                    partialTick
            );
        }

        return Vec3.atCenterOf(endpoint.storagePos());
    }

    // =========================================================
    // ATTACHMENT
    // =========================================================

    private static Vec3 getAttachmentOffset(
            BlockState state,
            Vec3 direction
    ) {
        // =====================================================
        // КНЕХТ
        // =====================================================

        if (state.getBlock() instanceof KxentBlock) {

            Direction facing = state.getValue(KxentBlock.FACING);

            return new Vec3(
                    facing.getStepX(),
                    facing.getStepY(),
                    facing.getStepZ()
            ).scale(0.025);
        }

        // =====================================================
        // ШКИВ
        // =====================================================

        if (state.getBlock() instanceof PulleyBlock) {

            Direction facing = state.getValue(PulleyBlock.FACING);

            // Центр ролика находится на 3.5 пикселя
            // в сторону от основания блока.
            // FACING указывает от опоры, поэтому смещаемся против него.

            return new Vec3(
                    -facing.getStepX(),
                    -facing.getStepY(),
                    -facing.getStepZ()
            ).scale(3.5 / 16.0);
        }

        // =====================================================
        // МАЧТА
        // =====================================================

        if (state.getBlock() instanceof MastBlock) {

            Direction.Axis axis =
                    state.getValue(RotatedPillarBlock.AXIS);

            double x = direction.x;
            double y = direction.y;
            double z = direction.z;

            return switch (axis) {

                // Мачта вдоль X: боковые грани по Y или Z.
                case X -> {
                    if (Math.abs(y) >= Math.abs(z)) {
                        yield new Vec3(
                                0,
                                y >= 0 ? 0.25 : -0.25,
                                0
                        );
                    }

                    yield new Vec3(
                            0,
                            0,
                            z >= 0 ? 0.25 : -0.25
                    );
                }

                // Вертикальная мачта: боковые грани по X или Z.
                case Y -> {
                    if (Math.abs(x) >= Math.abs(z)) {
                        yield new Vec3(
                                x >= 0 ? 0.25 : -0.25,
                                0,
                                0
                        );
                    }

                    yield new Vec3(
                            0,
                            0,
                            z >= 0 ? 0.25 : -0.25
                    );
                }

                // Мачта вдоль Z: боковые грани по X или Y.
                case Z -> {
                    if (Math.abs(x) >= Math.abs(y)) {
                        yield new Vec3(
                                x >= 0 ? 0.25 : -0.25,
                                0,
                                0
                        );
                    }

                    yield new Vec3(
                            0,
                            y >= 0 ? 0.25 : -0.25,
                            0
                    );
                }
            };
        }

        return Vec3.ZERO;
    }
    private static boolean isRopeAnchor(BlockState state) {
        if (state == null) {
            return false;
        }

        return RopeAnchorSupport.isAnchor(state);
    }
    private static boolean isValidRopeEndpoint(
            ClientLevel level,
            RopeSyncPayload.Endpoint endpoint,
            BlockState state,
            float partialTick
    ) {
        if (endpoint.isSuspendedPulley()) {
            return resolveSuspendedPulleyPosition(
                    level,
                    endpoint.pulleyId(),
                    partialTick
            ) != null;
        }

        return isRopeAnchor(state);
    }
    private static BlockState resolveEndpointState(
            ClientLevel level,
            RopeSyncPayload.Endpoint endpoint
    ) {
        if (endpoint.isSuspendedPulley()) {
            return null;
        }
        if (endpoint.shipUuid() != null) {
            ShipEntity ship = findShip(level, endpoint.shipUuid());

            if (ship == null || ship.isRemoved()) {
                return null;
            }

            return ship.getShipBlockState(endpoint.localPos());
        }

        return level.getBlockState(endpoint.storagePos());
    }


    private static Vec3 getSagDirection(
            Vec3 start,
            Vec3 end,
            BlockState firstState,
            BlockState secondState
    ) {
        Vec3 line = end.subtract(start);

        if (line.lengthSqr() < 0.000001) {
            return new Vec3(0.0, -1.0, 0.0);
        }

        Vec3 axis = line.normalize();

        // Основная сила — гравитация.
        Vec3 gravity = new Vec3(0.0, -1.0, 0.0);

        // Убираем составляющую гравитации вдоль самого каната.
        // Для горизонтального каната направление останется строго вниз.
        Vec3 gravityPerpendicular = gravity.subtract(
                axis.scale(gravity.dot(axis))
        );

        if (gravityPerpendicular.lengthSqr() > 0.0001) {
            return gravityPerpendicular.normalize();
        }

        // Почти вертикальный канат:
        // выбираем боковое направление, чтобы провисание
        // не шло вдоль самой нити.
        Vec3 first = getWallNormal(firstState);
        Vec3 second = getWallNormal(secondState);

        Vec3 fallback = null;

        if (first != null && second != null) {
            fallback = first.add(second);

            if (fallback.lengthSqr() < 0.000001) {
                fallback = first;
            }
        } else if (first != null) {
            fallback = first;
        } else if (second != null) {
            fallback = second;
        }

        if (fallback != null) {
            fallback = fallback.subtract(
                    axis.scale(fallback.dot(axis))
            );

            if (fallback.lengthSqr() > 0.000001) {
                return fallback.normalize();
            }
        }

        // Последний резервный вариант — стабильная
        // горизонтальная ось, перпендикулярная канату.
        Vec3 reference = Math.abs(axis.x) < 0.9
                ? new Vec3(1.0, 0.0, 0.0)
                : new Vec3(0.0, 0.0, 1.0);

        Vec3 side = reference.subtract(
                axis.scale(reference.dot(axis))
        );

        return side.normalize();
    }


    private static Vec3 getWallNormal(BlockState state) {

        if (state == null) {
            return null;
        }

        // =====================================================
        // КНЕХТ
        // =====================================================

        if (state.getBlock() instanceof KxentBlock) {

            Direction facing = state.getValue(KxentBlock.FACING);

            if (facing.getAxis() == Direction.Axis.Y) {
                return null;
            }

            return new Vec3(
                    facing.getStepX(),
                    facing.getStepY(),
                    facing.getStepZ()
            ).normalize();
        }

        // =====================================================
        // ШКИВ
        // =====================================================

        if (state.getBlock() instanceof PulleyBlock) {

            Direction facing = state.getValue(PulleyBlock.FACING);

            if (facing.getAxis() == Direction.Axis.Y) {
                return null;
            }

            return new Vec3(
                    facing.getStepX(),
                    facing.getStepY(),
                    facing.getStepZ()
            ).normalize();
        }

        // =====================================================
        // МАЧТА
        // =====================================================

        if (state.getBlock() instanceof MastBlock) {

            Direction.Axis axis =
                    state.getValue(RotatedPillarBlock.AXIS);

            return switch (axis) {
                case X -> new Vec3(0, 0, 1);
                case Y -> new Vec3(1, 0, 0);
                case Z -> new Vec3(1, 0, 0);
            };
        }

        return null;
    }
}
