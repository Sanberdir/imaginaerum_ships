
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import imaginaerum_ships.ImaginaerumShips;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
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
                    partialTick
            );

            Vec3 end = resolveEndpoint(
                    level,
                    link.second(),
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

            BlockGetter collisionBlocks = null;

            // Кривая корабельного каната строится
            // в локальных координатах.
            // Мировой канат — непосредственно в мировых.

            Vec3 curveStart = start;
            Vec3 curveEnd = end;
            BlockState firstState = resolveEndpointState(
                    level,
                    link.first()
            );

            BlockState secondState = resolveEndpointState(
                    level,
                    link.second()
            );

            Vec3 sagDirection;
            if (ropeShip != null && ropeShip.getPlot() != null) {

                firstState = ropeShip.getShipBlockState(
                        link.first().localPos()
                );

                secondState = ropeShip.getShipBlockState(
                        link.second().localPos()
                );

                if (firstState.getBlock() instanceof KxentBlock
                        && secondState.getBlock() instanceof KxentBlock) {

                    curveStart = Vec3.atCenterOf(
                            link.first().localPos()
                    ).add(getAttachmentOffset(firstState));

                    curveEnd = Vec3.atCenterOf(
                            link.second().localPos()
                    ).add(getAttachmentOffset(secondState));

                    collisionBlocks =
                            new ShipBlockGetter(ropeShip);
                }

            } else if (bothWorld) {

                collisionBlocks = level;
            }
            sagDirection = getSagDirection(
                    curveStart,
                    curveEnd,
                    firstState,
                    secondState
            );
            ShipEntity lightShip =
                    resolveLightShip(level, link);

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

        if (rendered) {
            buffers.endBatch(ROPE_RENDER_TYPE);
        }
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
            float partialTick
    ) {
        BlockPos storagePos = endpoint.storagePos();

        // -----------------------------------------------------
        // KXENT ON SHIP
        // -----------------------------------------------------

        if (endpoint.shipUuid() != null) {

            ShipEntity ship = findShip(
                    level,
                    endpoint.shipUuid()
            );

            if (ship == null || ship.isRemoved()) {
                return null;
            }

            BlockState state =
                    ship.getShipBlockState(endpoint.localPos());

            if (!(state.getBlock() instanceof KxentBlock)) {
                return null;
            }

            Vec3 offset = getAttachmentOffset(state);

            Vec3 plotPosition =
                    Vec3.atCenterOf(storagePos).add(offset);

            return ShipHangingTransform.plotToWorld(
                    ship,
                    plotPosition,
                    partialTick
            );
        }

        // -----------------------------------------------------
        // KXENT IN NORMAL WORLD
        // -----------------------------------------------------

        BlockState state =
                level.getBlockState(storagePos);

        if (!(state.getBlock() instanceof KxentBlock)) {
            return null;
        }

        return Vec3.atCenterOf(storagePos)
                .add(getAttachmentOffset(state));
    }


    // =========================================================
    // ATTACHMENT
    // =========================================================

    private static Vec3 getAttachmentOffset(
            BlockState state
    ) {
        Direction facing =
                state.getValue(KxentBlock.FACING);

        return new Vec3(
                facing.getStepX(),
                facing.getStepY(),
                facing.getStepZ()
        ).scale(0.10);
    }
    private static BlockState resolveEndpointState(
            ClientLevel level,
            RopeSyncPayload.Endpoint endpoint
    ) {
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
        if (state == null
                || !(state.getBlock() instanceof KxentBlock)) {
            return null;
        }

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
}
