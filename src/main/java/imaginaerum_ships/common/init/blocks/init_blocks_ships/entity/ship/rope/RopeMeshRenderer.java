
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;

import net.minecraft.core.Direction;

import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;


final class RopeMeshRenderer {

    private static final double PIXEL = 1.0 / 16.0;

    // Доступен RopeCurve для расчёта коллизий.
    static final double JOINT_HALF = 2.0 * PIXEL;

    private static final float SEGMENT_MIN_X =
            1.0f / 16.0f;

    private static final float SEGMENT_MAX_X =
            15.0f / 16.0f;

    private static final double SEGMENT_CENTER_YZ =
            1.5 * PIXEL;

    private static final double SEGMENT_ORIGIN_X =
            PIXEL;

    private static final double MAX_JOINT_SPACING =
            18.0 * PIXEL;

    private static final float CLIP_EPSILON =
            0.00001f;

    private RopeMeshRenderer() {}


    // =========================================================
    // RENDER ROPE
    // =========================================================

    static void render(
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
            Vec3 sagDirection,
            BlockGetter collisionBlocks,
            ShipEntity renderShip,
            float partialTick
    ) {
        double distance = start.distanceTo(end);

        if (distance < 0.001) {
            return;
        }

        double maxSag = Math.min(1.25, distance * 0.16);

        double sag = maxSag
                * Math.max(0.0f, Math.min(1.0f, slackAmount));

        RopeCurve curve = new RopeCurve(
                start,
                end,
                sag,
                sagDirection,
                collisionBlocks,
                renderShip,
                partialTick
        );
        RopeFrameCache frameCache = new RopeFrameCache(curve);
        double maximumCurveLength = RopeCurve.estimateFreeLength(
                start,
                end,
                sagDirection,
                maxSag
        );

        int spanCount = Math.max(
                1,
                (int) Math.ceil(
                        maximumCurveLength / (MAX_JOINT_SPACING * 0.75)
                )
        );

        for (int i = 0; i <= spanCount; i++) {

            // Фиксированный параметр вдоль прямой между кнехтами.
            double parameter = (double) i / spanCount;

            // Точное расстояние по текущей кривой до этого joint.
            double startDistance = curve.distanceAtParameter(
                    parameter
            );

            Vec3 jointPosition = curve.pointAtParameter(
                    parameter
            );

            Vec3 tangent = curve.tangentAtDistance(
                    startDistance
            );

            Quaternionf rotation = frameCache.rotationAtDistance(
                    startDistance
            );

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

            double nextParameter = (double) (i + 1) / spanCount;

            double nextDistance = curve.distanceAtParameter(
                    nextParameter
            );

            // Реальная длина участка между соседними joint.
            double segmentLength = nextDistance - startDistance;

            float clipMaxX = (float) (
                    segmentLength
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
                    frameCache,
                    startDistance,
                    clipMaxX
            );
        }
    }


    // =========================================================
    // BENT SEGMENT
    // =========================================================

    private static void renderBentSegment(
            ClientLevel level,
            ShipEntity lightShip,
            List<BakedQuad> quads,
            VertexConsumer consumer,
            PoseStack poseStack,
            Vec3 camera,
            RopeCurve curve,
            RopeFrameCache frameCache,
            double startDistance,
            float clipMaxX
    ){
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
                    frameCache,
                    startDistance,
                    clipMaxX
            );
        }

        poseStack.popPose();
    }


    // =========================================================
    // BENT CLIPPED QUAD
    // =========================================================

    private static void renderBentClippedQuad(
            ClientLevel level,
            ShipEntity lightShip,
            BakedQuad quad,
            VertexConsumer consumer,
            PoseStack.Pose pose,
            RopeCurve curve,
            RopeFrameCache frameCache,
            double startDistance,
            float clipMaxX
    ){
        int[] data = quad.getVertices();

        if (RopeVertexFormat.VERTEX_STRIDE <= 0
                || data.length < RopeVertexFormat.VERTEX_STRIDE * 4) {
            return;
        }

        List<ModelVertex> original =
                new ArrayList<>(4);

        for (int i = 0; i < 4; i++) {

            int base = i * RopeVertexFormat.VERTEX_STRIDE;

            float x = Float.intBitsToFloat(
                    data[base + RopeVertexFormat.POSITION_OFFSET]
            );

            float y = Float.intBitsToFloat(
                    data[base + RopeVertexFormat.POSITION_OFFSET + 1]
            );

            float z = Float.intBitsToFloat(
                    data[base + RopeVertexFormat.POSITION_OFFSET + 2]
            );

            float u = Float.intBitsToFloat(
                    data[base + RopeVertexFormat.UV_OFFSET]
            );

            float v = Float.intBitsToFloat(
                    data[base + RopeVertexFormat.UV_OFFSET + 1]
            );

            original.add(
                    new ModelVertex(x, y, z, u, v)
            );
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
                        first, face, curve, frameCache, startDistance
                );

                emitBentVertex(
                        level, lightShip, consumer, pose,
                        second, face, curve, frameCache, startDistance
                );

                emitBentVertex(
                        level, lightShip, consumer, pose,
                        third, face, curve, frameCache, startDistance
                );
                emitBentVertex(
                        level, lightShip, consumer, pose,
                        third, face, curve, frameCache, startDistance
                );
            }
        }
    }
    static void renderPulley(
            ClientLevel level,
            ShipEntity lightShip,
            List<BakedQuad> pulleyQuads,
            VertexConsumer consumer,
            PoseStack poseStack,
            Vec3 start,
            Vec3 end,
            Vec3 camera,
            float slackAmount,
            Vec3 sagDirection,
            BlockGetter collisionBlocks,
            ShipEntity renderShip,
            float partialTick,
            float parameter
    ) {
        if (pulleyQuads.isEmpty()) {
            return;
        }

        double distance = start.distanceTo(end);

        if (distance < 0.001) {
            return;
        }

        double maxSag = Math.min(
                1.25,
                distance * 0.16
        );

        double sag = maxSag
                * Math.max(0.0f, Math.min(1.0f, slackAmount));

        RopeCurve curve = new RopeCurve(
                start,
                end,
                sag,
                sagDirection,
                collisionBlocks,
                renderShip,
                partialTick
        );

        RopeFrameCache frameCache =
                new RopeFrameCache(curve);

        double pulleyDistance = curve.distanceAtParameter(
                Math.max(0.0, Math.min(1.0, parameter))
        );

        Vec3 pulleyPosition = curve.pointAtParameter(parameter);

        Quaternionf rotation =
                frameCache.rotationAtDistance(pulleyDistance);

// Разворачиваем модель на 90 градусов вокруг её локальной Y.
// Теперь локальная Z направлена вдоль несущего каната,
// а боковые пластины остаются по сторонам шкива.
        Quaternionf pulleyRotation = new Quaternionf(rotation)
                .rotateY((float) (Math.PI / 2.0));

        poseStack.pushPose();

        poseStack.translate(
                pulleyPosition.x - camera.x,
                pulleyPosition.y - camera.y,
                pulleyPosition.z - camera.z
        );

        // Локальная ось X модели направляется
        // точно вдоль касательной несущего каната.
        poseStack.mulPose(pulleyRotation);

        // Точка прохода каната в модели:
        // X = 8, Y = 4.5, Z = 8 пикселей.
        poseStack.translate(
                -8.0 / 16.0,
                -4.5 / 16.0,
                -8.0 / 16.0
        );

        PoseStack.Pose pose = poseStack.last();

        int packedLight = RopeLighting.getPackedLight(
                level,
                lightShip,
                pulleyPosition
        );

        for (BakedQuad quad : pulleyQuads) {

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
    private static void emitBentVertex(
            ClientLevel level,
            ShipEntity lightShip,
            VertexConsumer consumer,
            PoseStack.Pose pose,
            ModelVertex vertex,
            Direction face,
            RopeCurve curve,
            RopeFrameCache frameCache,
            double startDistance
    ){
        double distanceAlongRope =
                startDistance
                        + vertex.x
                        + SEGMENT_ORIGIN_X;

        Vec3 center =
                curve.pointAtDistance(distanceAlongRope);

        Quaternionf rotation =
                frameCache.rotationAtDistance(distanceAlongRope);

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

        int packedLight = RopeLighting.getPackedLight(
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


    // =========================================================
    // JOINT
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

        int packedLight = RopeLighting.getPackedLight(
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
// CONTINUOUS ROPE FRAME
// =========================================================

    private static final class RopeFrameCache {

        private static final int FRAME_SAMPLES = 192;

        private final RopeCurve curve;
        private final double totalLength;

        private final List<RopeFrame> frames =
                new ArrayList<>(FRAME_SAMPLES + 1);

        private RopeFrameCache(RopeCurve curve) {

            this.curve = curve;

            this.totalLength = Math.max(
                    0.0,
                    curve.distanceAtParameter(1.0)
            );

            Vector3f previousTangent = normalizeDirection(
                    curve.tangentAtDistance(0.0)
            );

            Vector3f previousNormal =
                    createInitialNormal(previousTangent);

            Vector3f previousBinormal =
                    new Vector3f(previousTangent)
                            .cross(previousNormal)
                            .normalize();

            frames.add(new RopeFrame(
                    new Vector3f(previousTangent),
                    new Vector3f(previousNormal),
                    new Vector3f(previousBinormal)
            ));

            for (int i = 1; i <= FRAME_SAMPLES; i++) {

                double distance = totalLength
                        * i / FRAME_SAMPLES;

                Vector3f tangent = normalizeDirection(
                        curve.tangentAtDistance(distance)
                );

                Vector3f normal = transportNormal(
                        previousTangent,
                        tangent,
                        previousNormal
                );

                Vector3f binormal = new Vector3f(tangent)
                        .cross(normal);

                if (binormal.lengthSquared() < 0.000001f) {
                    normal = createInitialNormal(tangent);

                    binormal.set(tangent)
                            .cross(normal);
                }

                binormal.normalize();

                frames.add(new RopeFrame(
                        new Vector3f(tangent),
                        new Vector3f(normal),
                        new Vector3f(binormal)
                ));

                previousTangent = tangent;
                previousNormal = normal;
            }
        }


        private Quaternionf rotationAtDistance(double distance) {

            double clampedDistance = Math.max(
                    0.0,
                    Math.min(totalLength, distance)
            );

            double progress = totalLength > 0.000001
                    ? clampedDistance / totalLength
                    : 0.0;

            double samplePosition = progress * FRAME_SAMPLES;

            int index = Math.min(
                    FRAME_SAMPLES - 1,
                    (int) Math.floor(samplePosition)
            );

            float alpha = (float) (
                    samplePosition - index
            );

            RopeFrame first = frames.get(index);
            RopeFrame second = frames.get(index + 1);

            Vector3f tangent = normalizeDirection(
                    curve.tangentAtDistance(clampedDistance)
            );

            Vector3f normal = new Vector3f(first.normal)
                    .lerp(second.normal, alpha);

            // Сохраняем нормаль перпендикулярной касательной.
            normal.sub(
                    new Vector3f(tangent)
                            .mul(normal.dot(tangent))
            );

            if (normal.lengthSquared() < 0.000001f) {

                normal = transportNormal(
                        first.tangent,
                        tangent,
                        first.normal
                );

            } else {

                normal.normalize();
            }

            Vector3f binormal = new Vector3f(tangent)
                    .cross(normal)
                    .normalize();

            Matrix3f basis = new Matrix3f()
                    .setColumn(0, tangent)
                    .setColumn(1, normal)
                    .setColumn(2, binormal);

            return new Quaternionf()
                    .setFromNormalized(basis);
        }


        private static Vector3f normalizeDirection(Vec3 direction) {

            if (direction == null || direction.lengthSqr() < 0.000001) {
                return new Vector3f(1, 0, 0);
            }

            return new Vector3f(
                    (float) direction.x,
                    (float) direction.y,
                    (float) direction.z
            ).normalize();
        }


        private static Vector3f createInitialNormal(
                Vector3f tangent
        ) {

            Vector3f reference = Math.abs(tangent.y) < 0.90f
                    ? new Vector3f(0, 1, 0)
                    : new Vector3f(0, 0, 1);

            Vector3f normal = new Vector3f(reference)
                    .sub(
                            new Vector3f(tangent)
                                    .mul(reference.dot(tangent))
                    );

            if (normal.lengthSquared() < 0.000001f) {

                reference.set(1, 0, 0);

                normal.set(reference)
                        .sub(
                                new Vector3f(tangent)
                                        .mul(reference.dot(tangent))
                        );
            }

            return normal.normalize();
        }


        private static Vector3f transportNormal(
                Vector3f previousTangent,
                Vector3f currentTangent,
                Vector3f previousNormal
        ) {

            Vector3f axis = new Vector3f(previousTangent)
                    .cross(currentTangent);

            float sin = axis.length();

            float cos = Math.max(
                    -1.0f,
                    Math.min(
                            1.0f,
                            previousTangent.dot(currentTangent)
                    )
            );

            Vector3f normal = new Vector3f(previousNormal);

            if (sin > 0.000001f) {

                axis.div(sin);

                Vector3f rotated = new Vector3f(previousNormal)
                        .mul(cos);

                rotated.add(
                        new Vector3f(axis)
                                .cross(previousNormal)
                                .mul(sin)
                );

                rotated.add(
                        new Vector3f(axis)
                                .mul(
                                        axis.dot(previousNormal)
                                                * (1.0f - cos)
                                )
                );

                normal = rotated;
            }

            // Убираем возможную составляющую вдоль касательной.
            normal.sub(
                    new Vector3f(currentTangent)
                            .mul(normal.dot(currentTangent))
            );

            if (normal.lengthSquared() < 0.000001f) {
                return createInitialNormal(currentTangent);
            }

            return normal.normalize();
        }


        private record RopeFrame(
                Vector3f tangent,
                Vector3f normal,
                Vector3f binormal
        ) {}
    }


    // =========================================================
    // POLYGON CLIPPING
    // =========================================================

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
        List<ModelVertex> output =
                new ArrayList<>(5);

        if (input.isEmpty()) {
            return output;
        }

        ModelVertex previous =
                input.get(input.size() - 1);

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
    // INTERSECTION
    // =========================================================

    private static ModelVertex intersect(
            ModelVertex a,
            ModelVertex b,
            float x
    ) {
        float dx = b.x - a.x;

        float t;

        if (Math.abs(dx) < 0.0000001f) {
            t = 0.0f;
        } else {
            t = (x - a.x) / dx;
        }

        t = Math.max(
                0.0f,
                Math.min(1.0f, t)
        );

        return new ModelVertex(
                x,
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
