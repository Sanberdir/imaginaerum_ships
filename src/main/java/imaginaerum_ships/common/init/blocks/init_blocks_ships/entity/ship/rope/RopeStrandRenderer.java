package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import imaginaerum_ships.ImaginaerumShips;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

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

            renderRope(
                    jointQuads,
                    segmentQuads,
                    ropeConsumer,
                    poseStack,
                    start,
                    end,
                    cameraPosition,
                    link.slack()
            );

            rendered = true;
        }

        if (rendered) {
            buffers.endBatch(ROPE_RENDER_TYPE);
        }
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
            List<BakedQuad> jointQuads,
            List<BakedQuad> segmentQuads,
            VertexConsumer consumer,
            PoseStack poseStack,
            Vec3 start,
            Vec3 end,
            Vec3 camera,
            boolean slack
    ) {
        double distance = start.distanceTo(end);

        if (distance < 0.001) {
            return;
        }

        // Глубина провисания.
        double sag = slack
                ? Math.min(1.25, distance * 0.16)
                : 0.0;

        // Единая кривая для всего каната.
        RopeCurve curve = new RopeCurve(start, end, sag);

        double curveLength = curve.length();

        // Расстояние между шарнирами.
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

            // Шарнир ориентируется по касательной кривой.
            renderJoint(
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

            // Сегмент не должен заходить внутрь следующего шарнира.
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

            // Здесь деформируются именно вершины Blockbench-модели.
            renderBentSegment(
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
            List<BakedQuad> quads,
            VertexConsumer consumer,
            PoseStack poseStack,
            Vec3 camera,
            RopeCurve curve,
            double startDistance,
            float clipMaxX
    ) {
        poseStack.pushPose();

        // Теперь вершины передаются в мировых координатах,
        // а камера вычитается матрицей.
        poseStack.translate(
                -camera.x,
                -camera.y,
                -camera.z
        );

        PoseStack.Pose pose = poseStack.last();

        for (BakedQuad quad : quads) {
            renderBentClippedQuad(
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
            VertexConsumer consumer,
            PoseStack.Pose pose,
            ModelVertex vertex,
            Direction face,
            RopeCurve curve,
            double startDistance
    ) {
        /*
         * X определяет положение вершины вдоль каната.
         * Добавляем SEGMENT_ORIGIN_X, поскольку модель
         * начинается со смещением на один пиксель.
         */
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

        /*
         * Поперечное сечение модели.
         * Y и Z преобразуются относительно центра модели.
         */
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

        // Поворачиваем нормаль вместе с поверхностью модели.
        Vector3f normal = rotation.transform(
                new Vector3f(
                        face.getStepX(),
                        face.getStepY(),
                        face.getStepZ()
                )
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
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(
                        pose,
                        normal.x,
                        normal.y,
                        normal.z
                );
    }
    private static void renderBentClippedQuad(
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

            original.add(
                    new ModelVertex(x, y, z, u, v)
            );
        }

        // Сохраняем существующую обрезку модели.
        List<ModelVertex> clipped =
                clipPolygon(original, clipMaxX);

        if (clipped.size() < 3) {
            return;
        }

        Direction face = quad.getDirection();

        if (face == null) {
            return;
        }

        ModelVertex first = clipped.get(0);

        // Триангуляция обрезанного полигона.
        for (int i = 1; i < clipped.size() - 1; i++) {

            ModelVertex second = clipped.get(i);
            ModelVertex third = clipped.get(i + 1);

            emitBentVertex(
                    consumer, pose, first,
                    face, curve, startDistance
            );

            emitBentVertex(
                    consumer, pose, second,
                    face, curve, startDistance
            );

            emitBentVertex(
                    consumer, pose, third,
                    face, curve, startDistance
            );

            // Четвёртая вершина вырожденная.
            emitBentVertex(
                    consumer, pose, third,
                    face, curve, startDistance
            );
        }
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
        return new Quaternionf().rotationTo(
                new Vector3f(1, 0, 0),
                new Vector3f(
                        (float) direction.x,
                        (float) direction.y,
                        (float) direction.z
                )
        );
    }

    // =========================================================
    // RENDER JOINT
    // =========================================================

    private static void renderJoint(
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

        // rope_joint.json:
        // from [0,0,0]
        // to   [4,4,4]
        //
        // Move its center to the current rope point.

        poseStack.translate(
                -JOINT_HALF,
                -JOINT_HALF,
                -JOINT_HALF
        );

        PoseStack.Pose pose =
                poseStack.last();

        for (BakedQuad quad : quads) {

            consumer.putBulkData(
                    pose,
                    quad,
                    1.0f,
                    1.0f,
                    1.0f,
                    1.0f,
                    LightTexture.FULL_BRIGHT,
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
    // =========================================================
// ROPE CURVE
// =========================================================

    private static final class RopeCurve {

        private static final int SAMPLES = 256;

        private final Vec3 start;
        private final Vec3 end;
        private final double sag;

        private final double[] accumulatedLength =
                new double[SAMPLES + 1];

        private RopeCurve(
                Vec3 start,
                Vec3 end,
                double sag
        ) {
            this.start = start;
            this.end = end;
            this.sag = sag;

            Vec3 previous = pointAtT(0.0);

            accumulatedLength[0] = 0.0;

            for (int i = 1; i <= SAMPLES; i++) {

                double t = (double) i / SAMPLES;

                Vec3 current = pointAtT(t);

                accumulatedLength[i] =
                        accumulatedLength[i - 1]
                                + previous.distanceTo(current);

                previous = current;
            }
        }

        private double length() {
            return accumulatedLength[SAMPLES];
        }

        private Vec3 pointAtT(double t) {

            Vec3 linear = start.add(
                    end.subtract(start).scale(t)
            );

            double drop = 4.0 * sag * t * (1.0 - t);

            return linear.add(0.0, -drop, 0.0);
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

        private Vec3 pointAtDistance(double distance) {
            return pointAtT(parameterAtDistance(distance));
        }

        private Vec3 tangentAtDistance(double distance) {

            double t = parameterAtDistance(distance);

            Vec3 tangent = end.subtract(start).add(
                    0.0,
                    -4.0 * sag * (1.0 - 2.0 * t),
                    0.0
            );

            if (tangent.lengthSqr() < 0.000001) {
                return end.subtract(start).normalize();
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