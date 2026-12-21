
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

            Quaternionf rotation = rotationFromDirection(
                    tangent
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
            double startDistance,
            float clipMaxX
    ) {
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

                // Четвёртая вершина повторяет третью:
                // это вырожденная половина QUAD.
                emitBentVertex(
                        level, lightShip, consumer, pose,
                        third, face, curve, startDistance
                );
            }
        }
    }


    // =========================================================
    // BENT VERTEX
    // =========================================================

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
    // ROTATION
    // =========================================================

    private static Quaternionf rotationFromDirection(
            Vec3 direction
    ) {
        Vector3f x = new Vector3f(
                (float) direction.x,
                (float) direction.y,
                (float) direction.z
        ).normalize();

        Vector3f referenceUp =
                new Vector3f(0, 1, 0);

        Vector3f z =
                new Vector3f(x).cross(referenceUp);

        if (z.lengthSquared() < 0.000001f) {
            referenceUp.set(0, 0, 1);
            z.set(x).cross(referenceUp);
        }

        z.normalize();

        Vector3f y = new Vector3f(z)
                .cross(x)
                .normalize();

        Matrix3f basis = new Matrix3f()
                .setColumn(0, x)
                .setColumn(1, y)
                .setColumn(2, z);

        return new Quaternionf().setFromNormalized(basis);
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
