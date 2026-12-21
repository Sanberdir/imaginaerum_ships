package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import imaginaerum_ships.ImaginaerumShips;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging.ShipHangingTransform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import net.minecraft.util.RandomSource;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;


@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        value = Dist.CLIENT
)
public final class RopeStrandRenderer {

    // ---------------------------------------------------------
    // RENDER SETTINGS
    // ---------------------------------------------------------

    private static final double MAX_RENDER_DISTANCE_SQR =
            160.0 * 160.0;

    private static final RenderType ROPE_RENDER_TYPE =
            RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS);

    private static final double PIXEL = 1.0 / 16.0;

    // ---------------------------------------------------------
    // MODEL DIMENSIONS
    // ---------------------------------------------------------

    // rope_joint: 4x4x4
    private static final double JOINT_HALF =
            2.0 * PIXEL;

    // rope_segment:
    // X = 1..15
    // Y = 0..3
    // Z = 0..3

    private static final float SEGMENT_MIN_X =
            1.0f / 16.0f;

    private static final float SEGMENT_MAX_X =
            15.0f / 16.0f;

    // Центр сечения сегмента.
    private static final double SEGMENT_CENTER_YZ =
            1.5 * PIXEL;

    // Сдвиг начала модели относительно центра joint.
    // Модель начинается с X=1, поэтому добавляем ещё 1 пиксель.
    private static final double SEGMENT_ORIGIN_X =
            PIXEL;

    // Максимальный шаг между центрами joint:
    // 4 пикселя joint + 14 пикселей segment.
    private static final double MAX_JOINT_SPACING =
            18.0 * PIXEL;

    private static final float CLIP_EPSILON =
            0.00001f;

    // ---------------------------------------------------------
    // BAKED VERTEX FORMAT
    // ---------------------------------------------------------

    private static final int VERTEX_STRIDE =
            DefaultVertexFormat.BLOCK.getVertexSize() / Integer.BYTES;

    private static final int POSITION_OFFSET =
            DefaultVertexFormat.BLOCK.getOffset(
                    VertexFormatElement.POSITION
            ) / Integer.BYTES;

    private static final int UV_OFFSET =
            DefaultVertexFormat.BLOCK.getOffset(
                    VertexFormatElement.UV0
            ) / Integer.BYTES;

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

            boolean normalWorld =
                    link.first().shipUuid() == null
                            && link.second().shipUuid() == null;

            ShipEntity ropeShip = findSharedShip(level, link);

            BlockGetter collisionBlocks = null;

            boolean bothWorld =
                    link.first().shipUuid() == null
                            && link.second().shipUuid() == null;

// Кривая корабельного каната строится в локальных координатах.
// Мировой канат — непосредственно в мировых координатах.
            Vec3 curveStart = start;
            Vec3 curveEnd = end;

            if (ropeShip != null && ropeShip.getPlot() != null) {

                BlockState firstState =
                        ropeShip.getShipBlockState(link.first().localPos());

                BlockState secondState =
                        ropeShip.getShipBlockState(link.second().localPos());

                if (firstState.getBlock() instanceof KxentBlock
                        && secondState.getBlock() instanceof KxentBlock) {

                    curveStart = Vec3.atCenterOf(
                            link.first().localPos()
                    ).add(getAttachmentOffset(firstState));

                    curveEnd = Vec3.atCenterOf(
                            link.second().localPos()
                    ).add(getAttachmentOffset(secondState));

                    collisionBlocks = new ShipBlockGetter(ropeShip);
                }

            } else if (bothWorld) {

                collisionBlocks = level;
            }
            ShipEntity lightShip = resolveLightShip(level, link);
            renderRope(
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
    private static int getPackedLight(
            ClientLevel level,
            ShipEntity ship,
            Vec3 worldPosition
    ) {
        BlockPos pos;

        if (ship != null
                && !ship.isRemoved()
                && ship.getPlot() != null) {

            // Получаем локальную координату точки каната
            // относительно корабля.
            pos = BlockPos.containing(
                    ship.worldToLocal(worldPosition)
            );

            int blockLight = ship.getShipBlockLight(pos);
            int skyLight = ship.getShipSkyLight(pos);

            return LightTexture.pack(
                    blockLight,
                    skyLight
            );
        }

        // Обычный мир.
        pos = BlockPos.containing(worldPosition);

        return LightTexture.pack(
                level.getBrightness(LightLayer.BLOCK, pos),
                level.getBrightness(LightLayer.SKY, pos)
        );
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

    // =========================================================
    // COLLECT MODEL QUADS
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

        // Quads without a cull direction.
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
    // ENDPOINT -> WORLD POSITION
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


    private static Vec3 getAttachmentOffset(BlockState state) {
        Direction facing = state.getValue(KxentBlock.FACING);

        return new Vec3(
                facing.getStepX(),
                facing.getStepY(),
                facing.getStepZ()
        ).scale(0.10);
    }


    private static void renderRope(
            ClientLevel level,
            ShipEntity lightShip,
            List<BakedQuad> jointQuads,
            List<BakedQuad> segmentQuads,
            VertexConsumer consumer,
            PoseStack poseStack,
            Vec3 start,
            Vec3 end,
            Vec3 camera,
            float slackAmount,
            BlockGetter collisionBlocks,
            ShipEntity renderShip,
            float partialTick
    ) {
        double distance = start.distanceTo(end);

        if (distance < 0.001) {
            return;
        }

        double sag = Math.min(1.25, distance * 0.16)
                * Math.max(0.0f, Math.min(1.0f, slackAmount));

        RopeCurve curve = new RopeCurve(
                start,
                end,
                sag,
                collisionBlocks,
                renderShip,
                partialTick
        );

        double curveLength = curve.length();

        int spanCount = Math.max(
                1,
                (int) Math.ceil(
                        curveLength / MAX_JOINT_SPACING - 0.0000001
                )
        );

        double jointSpacing = curveLength / spanCount;

        for (int i = 0; i <= spanCount; i++) {

            double startDistance = jointSpacing * i;

            Vec3 jointPosition =
                    curve.pointAtDistance(startDistance);

            Vec3 tangent =
                    curve.tangentAtDistance(startDistance);

            Quaternionf rotation =
                    rotationFromDirection(tangent);

            renderJoint(
                    level,
                    lightShip,
                    jointQuads,
                    consumer,
                    poseStack,
                    jointPosition,
                    camera,
                    rotation
            );

            if (i >= spanCount) {
                continue;
            }

            float clipMaxX = (float) (
                    jointSpacing
                            - JOINT_HALF
                            - SEGMENT_ORIGIN_X
            );

            clipMaxX = Math.min(
                    SEGMENT_MAX_X,
                    clipMaxX
            );

            if (clipMaxX <= SEGMENT_MIN_X + CLIP_EPSILON) {
                continue;
            }

            renderBentSegment(
                    level,
                    lightShip,
                    segmentQuads,
                    consumer,
                    poseStack,
                    camera,
                    curve,
                    startDistance,
                    clipMaxX
            );
        }
    }
    private static void renderBentSegment(
            ClientLevel level,
            ShipEntity lightShip,
            List<BakedQuad> quads,
            VertexConsumer consumer,
            PoseStack poseStack,
            Vec3 camera,
            RopeCurve curve,
            double startDistance,
            float clipMaxX
    ) {
        poseStack.pushPose();

        poseStack.translate(
                -camera.x,
                -camera.y,
                -camera.z
        );

        PoseStack.Pose pose = poseStack.last();

        for (BakedQuad quad : quads) {
            renderBentClippedQuad(
                    level,
                    lightShip,
                    quad,
                    consumer,
                    pose,
                    curve,
                    startDistance,
                    clipMaxX
            );
        }

        poseStack.popPose();
    }

    private static void emitBentVertex(
            ClientLevel level,
            ShipEntity lightShip,
            VertexConsumer consumer,
            PoseStack.Pose pose,
            ModelVertex vertex,
            Direction face,
            RopeCurve curve,
            double startDistance
    ) {
        double distanceAlongRope =
                startDistance
                        + vertex.x
                        + SEGMENT_ORIGIN_X;

        Vec3 center =
                curve.pointAtDistance(distanceAlongRope);

        Vec3 tangent =
                curve.tangentAtDistance(distanceAlongRope);

        Quaternionf rotation =
                rotationFromDirection(tangent);

        Vector3f offset = rotation.transform(
                new Vector3f(
                        0.0f,
                        (float) (vertex.y - SEGMENT_CENTER_YZ),
                        (float) (vertex.z - SEGMENT_CENTER_YZ)
                )
        );

        Vec3 worldPosition = center.add(
                offset.x,
                offset.y,
                offset.z
        );

        Vector3f normal = rotation.transform(
                new Vector3f(
                        face.getStepX(),
                        face.getStepY(),
                        face.getStepZ()
                )
        );

        int packedLight = getPackedLight(
                level,
                lightShip,
                worldPosition
        );

        consumer.addVertex(
                        pose,
                        (float) worldPosition.x,
                        (float) worldPosition.y,
                        (float) worldPosition.z
                )
                .setColor(255, 255, 255, 255)
                .setUv(vertex.u, vertex.v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(packedLight)
                .setNormal(
                        pose,
                        normal.x,
                        normal.y,
                        normal.z
                );
    }
    private static void renderBentClippedQuad(
            ClientLevel level,
            ShipEntity lightShip,
            BakedQuad quad,
            VertexConsumer consumer,
            PoseStack.Pose pose,
            RopeCurve curve,
            double startDistance,
            float clipMaxX
    ) {
        int[] data = quad.getVertices();

        if (VERTEX_STRIDE <= 0
                || data.length < VERTEX_STRIDE * 4) {
            return;
        }

        List<ModelVertex> original = new ArrayList<>(4);

        for (int i = 0; i < 4; i++) {

            int base = i * VERTEX_STRIDE;

            float x = Float.intBitsToFloat(
                    data[base + POSITION_OFFSET]
            );

            float y = Float.intBitsToFloat(
                    data[base + POSITION_OFFSET + 1]
            );

            float z = Float.intBitsToFloat(
                    data[base + POSITION_OFFSET + 2]
            );

            float u = Float.intBitsToFloat(
                    data[base + UV_OFFSET]
            );

            float v = Float.intBitsToFloat(
                    data[base + UV_OFFSET + 1]
            );

            original.add(new ModelVertex(x, y, z, u, v));
        }

        Direction face = quad.getDirection();

        if (face == null) {
            return;
        }

        final int subdivisions = 8;

        for (int slice = 0; slice < subdivisions; slice++) {

            float minX = SEGMENT_MIN_X
                    + (clipMaxX - SEGMENT_MIN_X)
                    * slice / subdivisions;

            float maxX = SEGMENT_MIN_X
                    + (clipMaxX - SEGMENT_MIN_X)
                    * (slice + 1) / subdivisions;

            List<ModelVertex> clipped =
                    clipPolygonRange(original, minX, maxX);

            if (clipped.size() < 3) {
                continue;
            }

            ModelVertex first = clipped.get(0);

            for (int i = 1; i < clipped.size() - 1; i++) {

                ModelVertex second = clipped.get(i);
                ModelVertex third = clipped.get(i + 1);

                emitBentVertex(
                        level, lightShip, consumer, pose,
                        first, face, curve, startDistance
                );

                emitBentVertex(
                        level, lightShip, consumer, pose,
                        second, face, curve, startDistance
                );

                emitBentVertex(
                        level, lightShip, consumer, pose,
                        third, face, curve, startDistance
                );

                emitBentVertex(
                        level, lightShip, consumer, pose,
                        third, face, curve, startDistance
                );
            }
        }
    }
    private static List<ModelVertex> clipPolygonRange(
            List<ModelVertex> input,
            float minX,
            float maxX
    ) {
        List<ModelVertex> result =
                clipPolygonMin(input, minX);

        return clipPolygon(result, maxX);
    }


    private static List<ModelVertex> clipPolygonMin(
            List<ModelVertex> input,
            float minX
    ) {
        List<ModelVertex> output = new ArrayList<>(5);

        if (input.isEmpty()) {
            return output;
        }

        ModelVertex previous = input.get(input.size() - 1);

        boolean previousInside =
                previous.x >= minX - CLIP_EPSILON;

        for (ModelVertex current : input) {

            boolean currentInside =
                    current.x >= minX - CLIP_EPSILON;

            if (previousInside && currentInside) {

                addUnique(output, current);

            } else if (previousInside) {

                addUnique(
                        output,
                        intersect(previous, current, minX)
                );

            } else if (currentInside) {

                addUnique(
                        output,
                        intersect(previous, current, minX)
                );

                addUnique(output, current);
            }

            previous = current;
            previousInside = currentInside;
        }

        if (output.size() > 1
                && sameVertex(
                output.get(0),
                output.get(output.size() - 1)
        )) {

            output.remove(output.size() - 1);
        }

        return output;
    }
    private static Vec3 ropePoint(
            Vec3 start,
            Vec3 end,
            double t,
            double sag
    ) {
        Vec3 linear = start.add(
                end.subtract(start).scale(t)
        );

        double drop = 4.0 * sag * t * (1.0 - t);

        return linear.add(0.0, -drop, 0.0);
    }


    /**
     * Приблизительно вычисляет длину кривой.
     */
    private static double estimateCurveLength(
            Vec3 start,
            Vec3 end,
            double sag
    ) {
        final int samples = 32;

        double length = 0.0;

        Vec3 previous = start;

        for (int i = 1; i <= samples; i++) {

            double t = (double) i / samples;

            Vec3 current = ropePoint(
                    start,
                    end,
                    t,
                    sag
            );

            length += previous.distanceTo(current);

            previous = current;
        }

        return length;
    }


    /**
     * Поворачивает модель вдоль конкретного участка каната.
     */
    private static Quaternionf rotationFromDirection(Vec3 direction) {

        Vector3f x = new Vector3f(
                (float) direction.x,
                (float) direction.y,
                (float) direction.z
        ).normalize();

        // Используем постоянное мировое направление вверх.
        Vector3f referenceUp = new Vector3f(0, 1, 0);

        // Строим боковую ось перпендикулярно канату.
        Vector3f z = new Vector3f(x).cross(referenceUp);

        // Защита для почти вертикального направления.
        if (z.lengthSquared() < 0.000001f) {
            referenceUp.set(0, 0, 1);
            z.set(x).cross(referenceUp);
        }

        z.normalize();

        // Вторая поперечная ось.
        Vector3f y = new Vector3f(z)
                .cross(x)
                .normalize();

        // Стабильный базис:
        // X — вдоль каната.
        // Y — вверх относительно каната.
        // Z — поперёк каната.
        Matrix3f basis = new Matrix3f()
                .setColumn(0, x)
                .setColumn(1, y)
                .setColumn(2, z);

        return new Quaternionf().setFromNormalized(basis);
    }
    // =========================================================
    // RENDER JOINT
    // =========================================================

    private static void renderJoint(
            ClientLevel level,
            ShipEntity lightShip,
            List<BakedQuad> quads,
            VertexConsumer consumer,
            PoseStack poseStack,
            Vec3 position,
            Vec3 camera,
            Quaternionf rotation
    ) {
        poseStack.pushPose();

        poseStack.translate(
                position.x - camera.x,
                position.y - camera.y,
                position.z - camera.z
        );

        poseStack.mulPose(rotation);

        poseStack.translate(
                -JOINT_HALF,
                -JOINT_HALF,
                -JOINT_HALF
        );

        PoseStack.Pose pose = poseStack.last();

        int packedLight = getPackedLight(
                level,
                lightShip,
                position
        );

        for (BakedQuad quad : quads) {

            consumer.putBulkData(
                    pose,
                    quad,
                    1.0f,
                    1.0f,
                    1.0f,
                    1.0f,
                    packedLight,
                    OverlayTexture.NO_OVERLAY
            );
        }

        poseStack.popPose();
    }


    // =========================================================
    // RENDER SEGMENT
    // =========================================================

    private static void renderSegment(
            List<BakedQuad> quads,
            VertexConsumer consumer,
            PoseStack poseStack,
            Vec3 startJoint,
            Vec3 camera,
            Quaternionf rotation,
            float clipMaxX
    ) {
        poseStack.pushPose();

        poseStack.translate(
                startJoint.x - camera.x,
                startJoint.y - camera.y,
                startJoint.z - camera.z
        );

        poseStack.mulPose(rotation);

        // rope_segment.json:
        // X = 1..15
        // Y = 0..3
        // Z = 0..3
        //
        // Move the beginning of its geometry
        // to the inner face of the first joint.

        poseStack.translate(
                SEGMENT_ORIGIN_X,
                -SEGMENT_CENTER_YZ,
                -SEGMENT_CENTER_YZ
        );

        PoseStack.Pose pose =
                poseStack.last();

        for (BakedQuad quad : quads) {

            renderClippedQuad(
                    quad,
                    consumer,
                    pose,
                    clipMaxX
            );
        }

        poseStack.popPose();
    }


    // =========================================================
    // CLIP ONE BAKED QUAD
    // =========================================================

    private static void renderClippedQuad(
            BakedQuad quad,
            VertexConsumer consumer,
            PoseStack.Pose pose,
            float clipMaxX
    ) {
        int[] data = quad.getVertices();

        if (VERTEX_STRIDE <= 0
                || data.length < VERTEX_STRIDE * 4) {
            return;
        }

        List<ModelVertex> original =
                new ArrayList<>(4);

        // -----------------------------------------------------
        // READ ORIGINAL FOUR VERTICES
        // -----------------------------------------------------

        for (int i = 0; i < 4; i++) {

            int base = i * VERTEX_STRIDE;

            float x = Float.intBitsToFloat(
                    data[base + POSITION_OFFSET]
            );

            float y = Float.intBitsToFloat(
                    data[base + POSITION_OFFSET + 1]
            );

            float z = Float.intBitsToFloat(
                    data[base + POSITION_OFFSET + 2]
            );

            float u = Float.intBitsToFloat(
                    data[base + UV_OFFSET]
            );

            float v = Float.intBitsToFloat(
                    data[base + UV_OFFSET + 1]
            );

            original.add(
                    new ModelVertex(x, y, z, u, v)
            );
        }

        // -----------------------------------------------------
        // CUT THE QUAD AT THE REQUIRED X POSITION
        // -----------------------------------------------------

        List<ModelVertex> clipped =
                clipPolygon(original, clipMaxX);

        if (clipped.size() < 3) {
            return;
        }

        Direction face = quad.getDirection();

        if (face == null) {
            return;
        }

        float normalX = face.getStepX();
        float normalY = face.getStepY();
        float normalZ = face.getStepZ();

        // -----------------------------------------------------
        // TRIANGULATE THE RESULTING POLYGON
        // -----------------------------------------------------

        // Clipping a quad can produce a polygon
        // with three, four or five vertices.
        //
        // We draw it as a triangle fan.
        //
        // UV coordinates were interpolated during clipping.

        ModelVertex first = clipped.get(0);

        for (int i = 1; i < clipped.size() - 1; i++) {

            ModelVertex second = clipped.get(i);
            ModelVertex third = clipped.get(i + 1);

            // Один треугольник упаковываем в QUAD:
            // четвёртая вершина повторяет третью.
            // Получается один полноценный треугольник
            // и один вырожденный.

            emitVertex(
                    consumer, pose, first,
                    normalX, normalY, normalZ
            );

            emitVertex(
                    consumer, pose, second,
                    normalX, normalY, normalZ
            );

            emitVertex(
                    consumer, pose, third,
                    normalX, normalY, normalZ
            );

            emitVertex(
                    consumer, pose, third,
                    normalX, normalY, normalZ
            );
        }
    }


    // =========================================================
    // POLYGON CLIPPING
    // =========================================================

    private static List<ModelVertex> clipPolygon(
            List<ModelVertex> input,
            float maxX
    ) {
        List<ModelVertex> output =
                new ArrayList<>(5);

        if (input.isEmpty()) {
            return output;
        }

        ModelVertex previous =
                input.get(input.size() - 1);

        boolean previousInside =
                previous.x <= maxX + CLIP_EPSILON;

        for (ModelVertex current : input) {

            boolean currentInside =
                    current.x <= maxX + CLIP_EPSILON;

            if (previousInside && currentInside) {

                addUnique(output, current);

            } else if (previousInside) {

                addUnique(
                        output,
                        intersect(previous, current, maxX)
                );

            } else if (currentInside) {

                addUnique(
                        output,
                        intersect(previous, current, maxX)
                );

                addUnique(output, current);
            }

            previous = current;
            previousInside = currentInside;
        }

        // Remove duplicated closing vertex.
        if (output.size() > 1
                && sameVertex(
                output.get(0),
                output.get(output.size() - 1)
        )) {
            output.remove(output.size() - 1);
        }

        return output;
    }


    // =========================================================
    // INTERSECTION WITH CUTTING PLANE
    // =========================================================

    private static ModelVertex intersect(
            ModelVertex a,
            ModelVertex b,
            float maxX
    ) {
        float dx = b.x - a.x;

        float t;

        if (Math.abs(dx) < 0.0000001f) {
            t = 0.0f;
        } else {
            t = (maxX - a.x) / dx;
        }

        t = Math.max(
                0.0f,
                Math.min(1.0f, t)
        );

        return new ModelVertex(
                maxX,
                lerp(a.y, b.y, t),
                lerp(a.z, b.z, t),
                lerp(a.u, b.u, t),
                lerp(a.v, b.v, t)
        );
    }


    private static float lerp(
            float a,
            float b,
            float t
    ) {
        return a + (b - a) * t;
    }


    // =========================================================
    // POLYGON HELPERS
    // =========================================================

    private static void addUnique(
            List<ModelVertex> vertices,
            ModelVertex vertex
    ) {
        if (vertices.isEmpty()
                || !sameVertex(
                vertices.get(vertices.size() - 1),
                vertex
        )) {

            vertices.add(vertex);
        }
    }


    private static boolean sameVertex(
            ModelVertex a,
            ModelVertex b
    ) {
        return Math.abs(a.x - b.x) < CLIP_EPSILON
                && Math.abs(a.y - b.y) < CLIP_EPSILON
                && Math.abs(a.z - b.z) < CLIP_EPSILON
                && Math.abs(a.u - b.u) < CLIP_EPSILON
                && Math.abs(a.v - b.v) < CLIP_EPSILON;
    }


    // =========================================================
    // EMIT CLIPPED VERTEX
    // =========================================================

    private static void emitVertex(
            VertexConsumer consumer,
            PoseStack.Pose pose,
            ModelVertex vertex,
            float normalX,
            float normalY,
            float normalZ
    ) {
        consumer.addVertex(
                        pose,
                        vertex.x,
                        vertex.y,
                        vertex.z
                )
                .setColor(255, 255, 255, 255)
                .setUv(vertex.u, vertex.v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(
                        pose,
                        normalX,
                        normalY,
                        normalZ
                );
    }

    private static final class RopeCurve {

        private static final int SAMPLES = 192;

        private static final int MAX_COLLISION_PASSES = 12;
        private static final int MAX_VERTICAL_LIFT_STEPS = 24;
        private static final int SMOOTH_PASSES = 4;

        private static final double SURFACE_CLEARANCE = 0.02;
        private static final double COLLISION_MARGIN = 0.01;
        private static final double COLLISION_EPSILON = 0.00001;

        private static final double MIN_RAMP_LENGTH = 0.45;
        private static final double BASE_RAMP_LENGTH = 0.55;
        private static final double RAMP_PER_BLOCK = 1.35;
        private static final double MAX_RAMP_LENGTH = 3.0;

        private final Vec3[] points = new Vec3[SAMPLES + 1];

        private final double[] accumulatedLength =
                new double[SAMPLES + 1];

        private final ShipEntity renderShip;
        private final float partialTick;

        private RopeCurve(
                Vec3 start,
                Vec3 end,
                double sag,
                BlockGetter collisionBlocks,
                ShipEntity renderShip,
                float partialTick
        ) {
            this.renderShip = renderShip;
            this.partialTick = partialTick;

            Vec3[] freePoints = new Vec3[SAMPLES + 1];

            double[] freeDistances = new double[SAMPLES + 1];
            double[] requiredHeights = new double[SAMPLES + 1];

            double[] heightProfile = new double[SAMPLES + 1];

            // -------------------------------------------------
            // 1. СТРОИМ ИСХОДНУЮ СВОБОДНУЮ КРИВУЮ
            // -------------------------------------------------

            for (int i = 0; i <= SAMPLES; i++) {

                double t = (double) i / SAMPLES;

                freePoints[i] = createFreePoint(
                        start,
                        end,
                        sag,
                        t
                );

                requiredHeights[i] = Double.NEGATIVE_INFINITY;

                heightProfile[i] = freePoints[i].y;
            }

            // -------------------------------------------------
            // 2. ДЛИНА ИСХОДНОЙ КРИВОЙ
            // -------------------------------------------------

            freeDistances[0] = 0.0;

            for (int i = 1; i <= SAMPLES; i++) {

                freeDistances[i] =
                        freeDistances[i - 1]
                                + freePoints[i - 1].distanceTo(
                                freePoints[i]
                        );
            }

            // -------------------------------------------------
            // 3. ПОИСК СТОЛКНОВЕНИЙ И ПОСТРОЕНИЕ ПРОФИЛЯ
            // -------------------------------------------------

            if (collisionBlocks != null) {

                for (int pass = 0; pass < MAX_COLLISION_PASSES; pass++) {

                    boolean foundCollision = false;

                    for (int i = 3; i < SAMPLES - 2; i++) {

                        Vec3 candidate = new Vec3(
                                freePoints[i].x,
                                heightProfile[i],
                                freePoints[i].z
                        );

                        // Размеры учитывают:
                        // - поворот кубической модели joint;
                        // - толщину участка между соседними точками;
                        // - небольшой дополнительный запас.

                        Vec3 halfExtents = getCollisionHalfExtents(
                                freePoints,
                                heightProfile,
                                i
                        );

                        double requiredY = requiredClearanceHeight(
                                collisionBlocks,
                                candidate,
                                halfExtents.x,
                                halfExtents.y,
                                halfExtents.z
                        );

                        if (!Double.isFinite(requiredY)) {
                            continue;
                        }

                        if (requiredY <= heightProfile[i] + COLLISION_EPSILON) {
                            continue;
                        }

                        requiredHeights[i] = Math.max(
                                requiredHeights[i],
                                requiredY
                        );

                        foundCollision = true;
                    }

                    if (!foundCollision) {
                        break;
                    }

                    // После обнаружения препятствий пересобираем
                    // всю кривую, а не просто поднимаем одну точку.

                    heightProfile = buildHeightProfile(
                            freePoints,
                            freeDistances,
                            requiredHeights
                    );
                }
            }

            // -------------------------------------------------
            // 4. СОЗДАЁМ ИТОГОВЫЕ ТОЧКИ
            // -------------------------------------------------

            for (int i = 0; i <= SAMPLES; i++) {

                points[i] = new Vec3(
                        freePoints[i].x,
                        heightProfile[i],
                        freePoints[i].z
                );
            }

            // -------------------------------------------------
            // 5. ПЕРЕСЧИТЫВАЕМ ДЛИНУ УЖЕ ИЗОГНУТОГО КАНАТА
            // -------------------------------------------------

            accumulatedLength[0] = 0.0;

            for (int i = 1; i <= SAMPLES; i++) {

                accumulatedLength[i] =
                        accumulatedLength[i - 1]
                                + points[i - 1].distanceTo(points[i]);
            }
        }


        // =====================================================
        // FREE CURVE
        // =====================================================

        private static Vec3 createFreePoint(
                Vec3 start,
                Vec3 end,
                double sag,
                double t
        ) {
            Vec3 linear = start.add(
                    end.subtract(start).scale(t)
            );

            double drop =
                    4.0 * sag * t * (1.0 - t);

            return linear.add(0.0, -drop, 0.0);
        }


        // =====================================================
        // COLLISION BOUNDS
        // =====================================================

        /**
         * Получает размеры ограничивающего параллелепипеда
         * для модели rope_joint в текущем направлении каната.
         *
         * Дополнительно расширяет его на половину расстояния
         * до соседних точек, чтобы проверять также пространство
         * между точками кривой.
         */
        private static Vec3 getCollisionHalfExtents(
                Vec3[] basePoints,
                double[] heights,
                int index
        ) {
            int previousIndex = Math.max(0, index - 1);
            int nextIndex = Math.min(SAMPLES, index + 1);

            Vec3 previous = new Vec3(
                    basePoints[previousIndex].x,
                    heights[previousIndex],
                    basePoints[previousIndex].z
            );

            Vec3 current = new Vec3(
                    basePoints[index].x,
                    heights[index],
                    basePoints[index].z
            );

            Vec3 next = new Vec3(
                    basePoints[nextIndex].x,
                    heights[nextIndex],
                    basePoints[nextIndex].z
            );

            Vec3 tangent = next.subtract(previous);

            if (tangent.lengthSqr() < 0.000001) {
                tangent = new Vec3(1.0, 0.0, 0.0);
            } else {
                tangent = tangent.normalize();
            }

            Quaternionf rotation = rotationFromDirection(tangent);

            Vector3f axisX = rotation.transform(
                    new Vector3f(1.0f, 0.0f, 0.0f)
            );

            Vector3f axisY = rotation.transform(
                    new Vector3f(0.0f, 1.0f, 0.0f)
            );

            Vector3f axisZ = rotation.transform(
                    new Vector3f(0.0f, 0.0f, 1.0f)
            );

            // Проекция куба joint на мировые оси.
            double extentX = JOINT_HALF * (
                    Math.abs(axisX.x)
                            + Math.abs(axisY.x)
                            + Math.abs(axisZ.x)
            );

            double extentY = JOINT_HALF * (
                    Math.abs(axisX.y)
                            + Math.abs(axisY.y)
                            + Math.abs(axisZ.y)
            );

            double extentZ = JOINT_HALF * (
                    Math.abs(axisX.z)
                            + Math.abs(axisY.z)
                            + Math.abs(axisZ.z)
            );

            double previousStep =
                    current.distanceTo(previous);

            double nextStep =
                    current.distanceTo(next);

            double sweep = Math.max(
                    previousStep,
                    nextStep
            ) * 0.5 + COLLISION_MARGIN;

            return new Vec3(
                    extentX + sweep,
                    extentY + sweep,
                    extentZ + sweep
            );
        }


        // =====================================================
        // COLLISION DETECTION
        // =====================================================

        /**
         * Проверяет пересечение объёма каната с коллизионными
         * формами блоков.
         *
         * Если канат пересекает блок, поднимает его над верхней
         * поверхностью. Повторная проверка нужна для случаев,
         * когда над первым блоком находится следующий блок.
         */
        private static double requiredClearanceHeight(
                BlockGetter blocks,
                Vec3 point,
                double halfX,
                double halfY,
                double halfZ
        ) {
            double centerY = point.y;

            boolean collided = false;

            int minX = (int) Math.floor(point.x - halfX);
            int maxX = (int) Math.floor(point.x + halfX);

            int minZ = (int) Math.floor(point.z - halfZ);
            int maxZ = (int) Math.floor(point.z + halfZ);

            for (int iteration = 0;
                 iteration < MAX_VERTICAL_LIFT_STEPS;
                 iteration++) {

                double highestSurface =
                        Double.NEGATIVE_INFINITY;

                int minY = (int) Math.floor(centerY - halfY) - 1;
                int maxY = (int) Math.floor(centerY + halfY) + 1;

                for (int x = minX; x <= maxX; x++) {
                    for (int z = minZ; z <= maxZ; z++) {

                        for (int y = minY; y <= maxY; y++) {

                            BlockPos pos = new BlockPos(x, y, z);

                            BlockState state =
                                    blocks.getBlockState(pos);

                            if (state.isAir()) {
                                continue;
                            }

                            VoxelShape shape =
                                    state.getCollisionShape(
                                            blocks,
                                            pos,
                                            CollisionContext.empty()
                                    );

                            if (shape.isEmpty()) {
                                continue;
                            }

                            for (AABB box : shape.toAabbs()) {

                                double minBoxX = x + box.minX;
                                double maxBoxX = x + box.maxX;

                                double minBoxY = y + box.minY;
                                double maxBoxY = y + box.maxY;

                                double minBoxZ = z + box.minZ;
                                double maxBoxZ = z + box.maxZ;

                                // Проверка пересечения по X.
                                if (point.x + halfX < minBoxX - COLLISION_EPSILON
                                        || point.x - halfX > maxBoxX + COLLISION_EPSILON) {
                                    continue;
                                }

                                // Проверка пересечения по Z.
                                if (point.z + halfZ < minBoxZ - COLLISION_EPSILON
                                        || point.z - halfZ > maxBoxZ + COLLISION_EPSILON) {
                                    continue;
                                }

                                // Проверка пересечения по Y.
                                if (centerY + halfY <= minBoxY + COLLISION_EPSILON
                                        || centerY - halfY >= maxBoxY - COLLISION_EPSILON) {
                                    continue;
                                }

                                highestSurface = Math.max(
                                        highestSurface,
                                        maxBoxY
                                );
                            }
                        }
                    }
                }

                // В текущем положении столкновений больше нет.
                if (highestSurface == Double.NEGATIVE_INFINITY) {
                    break;
                }

                collided = true;

                // Поднимаем центр каната над самой высокой
                // поверхностью, которой он сейчас касается.
                double nextCenterY =
                        highestSurface
                                + halfY
                                + SURFACE_CLEARANCE;

                if (nextCenterY <= centerY + COLLISION_EPSILON) {
                    break;
                }

                centerY = nextCenterY;
            }

            return collided
                    ? centerY
                    : Double.NEGATIVE_INFINITY;
        }


        // =====================================================
        // SMOOTH HEIGHT PROFILE
        // =====================================================

        /**
         * Создаёт плавный подъём и спуск вокруг препятствий.
         *
         * Вместо резкого изменения высоты одной точки
         * распределяет подъём на соседние участки кривой.
         */
        private static double[] buildHeightProfile(
                Vec3[] freePoints,
                double[] distances,
                double[] requiredHeights
        ) {
            double[] profile = new double[SAMPLES + 1];

            boolean hasConstraints = false;

            for (int i = 0; i <= SAMPLES; i++) {

                profile[i] = freePoints[i].y;

                if (Double.isFinite(requiredHeights[i])
                        && requiredHeights[i] > freePoints[i].y + COLLISION_EPSILON) {
                    hasConstraints = true;
                }
            }

            if (!hasConstraints) {
                return profile;
            }

            // -------------------------------------------------
            // ПЛАВНО РАСПРОСТРАНЯЕМ ПОДЪЁМ
            // -------------------------------------------------

            for (int j = 3; j < SAMPLES - 2; j++) {

                if (!Double.isFinite(requiredHeights[j])) {
                    continue;
                }

                double lift =
                        requiredHeights[j] - freePoints[j].y;

                if (lift <= COLLISION_EPSILON) {
                    continue;
                }

                // Чем выше препятствие, тем длиннее подъём.
                double rampLength = Math.max(
                        MIN_RAMP_LENGTH,
                        BASE_RAMP_LENGTH + lift * RAMP_PER_BLOCK
                );

                rampLength = Math.min(
                        rampLength,
                        MAX_RAMP_LENGTH
                );

                for (int i = 0; i <= SAMPLES; i++) {

                    double distance = Math.abs(
                            distances[i] - distances[j]
                    );

                    if (distance >= rampLength) {
                        continue;
                    }

                    double t = distance / rampLength;

                    // Smoothstep:
                    // плавный вход и выход без резкого изменения наклона.
                    double smooth = t * t * (3.0 - 2.0 * t);

                    double influence = 1.0 - smooth;

                    double candidateY =
                            freePoints[i].y + lift * influence;

                    profile[i] = Math.max(
                            profile[i],
                            candidateY
                    );
                }
            }

            // Сами точки столкновения должны оставаться
            // выше найденной поверхности.
            for (int i = 3; i < SAMPLES - 2; i++) {

                if (Double.isFinite(requiredHeights[i])) {

                    profile[i] = Math.max(
                            profile[i],
                            requiredHeights[i]
                    );
                }
            }

            // Крепления не перемещаем.
            profile[0] = freePoints[0].y;
            profile[SAMPLES] = freePoints[SAMPLES].y;

            // -------------------------------------------------
            // ДОПОЛНИТЕЛЬНОЕ СГЛАЖИВАНИЕ
            // -------------------------------------------------

            for (int pass = 0; pass < SMOOTH_PASSES; pass++) {

                double[] next = profile.clone();

                for (int i = 1; i < SAMPLES; i++) {

                    double average =
                            profile[i - 1] * 0.25
                                    + profile[i] * 0.50
                                    + profile[i + 1] * 0.25;

                    double minimumY = freePoints[i].y;

                    if (Double.isFinite(requiredHeights[i])) {
                        minimumY = Math.max(
                                minimumY,
                                requiredHeights[i]
                        );
                    }

                    next[i] = Math.max(
                            minimumY,
                            average
                    );
                }

                next[0] = freePoints[0].y;
                next[SAMPLES] = freePoints[SAMPLES].y;

                profile = next;
            }

            // Последняя гарантия: точки столкновения не должны
            // опуститься ниже поверхности после сглаживания.
            for (int i = 3; i < SAMPLES - 2; i++) {

                if (Double.isFinite(requiredHeights[i])) {

                    profile[i] = Math.max(
                            profile[i],
                            requiredHeights[i]
                    );
                }
            }

            return profile;
        }


        // =====================================================
        // DISTANCE
        // =====================================================

        private double length() {
            return accumulatedLength[SAMPLES];
        }


        private double parameterAtDistance(double distance) {

            distance = Math.max(
                    0.0,
                    Math.min(length(), distance)
            );

            int low = 0;
            int high = SAMPLES;

            while (low + 1 < high) {

                int middle = (low + high) >>> 1;

                if (accumulatedLength[middle] < distance) {
                    low = middle;
                } else {
                    high = middle;
                }
            }

            double segmentLength =
                    accumulatedLength[high]
                            - accumulatedLength[low];

            if (segmentLength < 0.0000001) {
                return (double) low / SAMPLES;
            }

            double alpha =
                    (distance - accumulatedLength[low])
                            / segmentLength;

            return (low + alpha) / SAMPLES;
        }


        // =====================================================
        // POINT ON CURVE
        // =====================================================

        private Vec3 pointAtT(double t) {

            double sample = Math.max(
                    0.0,
                    Math.min(1.0, t)
            ) * SAMPLES;

            int index = Math.min(
                    SAMPLES - 1,
                    (int) Math.floor(sample)
            );

            double alpha = sample - index;

            return points[index].lerp(
                    points[index + 1],
                    alpha
            );
        }


        // =====================================================
        // SHIP PLOT -> WORLD
        // =====================================================

        private Vec3 toRenderPosition(Vec3 point) {

            if (renderShip == null) {
                return point;
            }

            if (renderShip.getPlot() == null) {
                return point;
            }

            Vec3 plotPosition =
                    renderShip.getPlot().toPlot(point);

            return ShipHangingTransform.plotToWorld(
                    renderShip,
                    plotPosition,
                    partialTick
            );
        }


        private Vec3 pointAtDistance(double distance) {

            double t = parameterAtDistance(distance);

            return toRenderPosition(pointAtT(t));
        }


        // =====================================================
        // TANGENT
        // =====================================================

        private Vec3 tangentAtDistance(double distance) {

            double epsilon = Math.min(
                    0.025,
                    Math.max(0.005, length() * 0.001)
            );

            double beforeDistance = Math.max(
                    0.0,
                    distance - epsilon
            );

            double afterDistance = Math.min(
                    length(),
                    distance + epsilon
            );

            Vec3 before = pointAtDistance(beforeDistance);
            Vec3 after = pointAtDistance(afterDistance);

            Vec3 tangent = after.subtract(before);

            if (tangent.lengthSqr() < 0.000001) {
                return new Vec3(1.0, 0.0, 0.0);
            }

            return tangent.normalize();
        }
    }


    // =========================================================
    // MODEL VERTEX
    // =========================================================

    private record ModelVertex(
            float x,
            float y,
            float z,
            float u,
            float v
    ) {}
}