
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging.ShipHangingTransform;

import net.minecraft.core.BlockPos;

import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;


final class RopeCurve {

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

    private final Vec3[] points =
            new Vec3[SAMPLES + 1];

    private final double[] accumulatedLength =
            new double[SAMPLES + 1];

    private final ShipEntity renderShip;
    private final float partialTick;


    // =========================================================
    // CONSTRUCTOR
    // =========================================================

    RopeCurve(
            Vec3 start,
            Vec3 end,
            double sag,
            Vec3 sagDirection,
            BlockGetter collisionBlocks,
            ShipEntity renderShip,
            float partialTick
    ) {
        this.renderShip = renderShip;
        this.partialTick = partialTick;
        Vec3 sagAxis = sagDirection == null
                || sagDirection.lengthSqr() < 0.000001
                ? new Vec3(0.0, -1.0, 0.0)
                : sagDirection.normalize();
        double effectiveSag = softenSag(start, end, sag);
        Vec3[] freePoints =
                new Vec3[SAMPLES + 1];

        double[] freeDistances =
                new double[SAMPLES + 1];

        double[] requiredHeights =
                new double[SAMPLES + 1];

        double[] heightProfile =
                new double[SAMPLES + 1];

        double[] straightHeights =
                new double[SAMPLES + 1];

        // -----------------------------------------------------
        // 1. FREE CURVE
        // -----------------------------------------------------

        for (int i = 0; i <= SAMPLES; i++) {

            double t = (double) i / SAMPLES;

            straightHeights[i] =
                    start.y + (end.y - start.y) * t;

            freePoints[i] = createFreePoint(
                    start,
                    end,
                    effectiveSag,
                    sagAxis,
                    t
            );

            requiredHeights[i] = Double.NEGATIVE_INFINITY;

            heightProfile[i] = freePoints[i].y;
        }

        // -----------------------------------------------------
        // 2. FREE CURVE LENGTH
        // -----------------------------------------------------

        freeDistances[0] = 0.0;

        for (int i = 1; i <= SAMPLES; i++) {

            freeDistances[i] =
                    freeDistances[i - 1]
                            + freePoints[i - 1].distanceTo(
                            freePoints[i]
                    );
        }

        // -----------------------------------------------------
        // 3. COLLISION PASSES
        // -----------------------------------------------------

        if (collisionBlocks != null && effectiveSag > 0.000001) {

            for (int pass = 0;
                 pass < MAX_COLLISION_PASSES;
                 pass++) {

                boolean foundCollision = false;

                for (int i = 3; i < SAMPLES - 2; i++) {

                    Vec3 candidate = new Vec3(
                            freePoints[i].x,
                            heightProfile[i],
                            freePoints[i].z
                    );

                    Vec3 halfExtents =
                            getCollisionHalfExtents(
                                    freePoints,
                                    heightProfile,
                                    i
                            );

                    double requiredY =
                            requiredClearanceHeight(
                                    collisionBlocks,
                                    candidate,
                                    halfExtents.x,
                                    halfExtents.y,
                                    halfExtents.z
                            );

                    if (!Double.isFinite(requiredY)) {
                        continue;
                    }
                    if (requiredY > straightHeights[i] + COLLISION_EPSILON) {
                        continue;
                    }
                    if (requiredY
                            <= heightProfile[i] + COLLISION_EPSILON) {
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

                heightProfile = buildHeightProfile(
                        freePoints,
                        freeDistances,
                        requiredHeights,
                        straightHeights
                );
            }
        }

        // -----------------------------------------------------
        // 4. FINAL POINTS
        // -----------------------------------------------------

        for (int i = 0; i <= SAMPLES; i++) {

            double finalY = Math.max(
                    freePoints[i].y,
                    Math.min(
                            straightHeights[i],
                            heightProfile[i]
                    )
            );

            points[i] = new Vec3(
                    freePoints[i].x,
                    finalY,
                    freePoints[i].z
            );
        }

        // -----------------------------------------------------
        // 5. FINAL LENGTH
        // -----------------------------------------------------

        accumulatedLength[0] = 0.0;

        for (int i = 1; i <= SAMPLES; i++) {

            accumulatedLength[i] =
                    accumulatedLength[i - 1]
                            + points[i - 1].distanceTo(
                            points[i]
                    );
        }
    }


    // =========================================================
    // FREE CURVE
    // =========================================================

    private static Vec3 createFreePoint(
            Vec3 start,
            Vec3 end,
            double sag,
            Vec3 sagDirection,
            double t
    ) {
        Vec3 linear = start.add(
                end.subtract(start).scale(t)
        );

        double drop = 4.0 * sag * t * (1.0 - t);

        return linear.add(
                sagDirection.scale(drop)
        );
    }

    private static double softenSag(
            Vec3 start,
            Vec3 end,
            double sag
    ) {
        double maxSag = Math.min(
                1.25,
                start.distanceTo(end) * 0.16
        );

        if (maxSag <= 0.000001) {
            return 0.0;
        }

        double slack = Math.max(
                0.0,
                Math.min(1.0, sag / maxSag)
        );

        return maxSag * Math.pow(slack, 1.5);
    }
    // =========================================================
    // COLLISION BOUNDS
    // =========================================================

    private static Vec3 getCollisionHalfExtents(
            Vec3[] basePoints,
            double[] heights,
            int index
    ) {
        int previousIndex =
                Math.max(0, index - 1);

        int nextIndex =
                Math.min(SAMPLES, index + 1);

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

        Vec3 tangent =
                next.subtract(previous);

        if (tangent.lengthSqr() < 0.000001) {
            tangent = new Vec3(1.0, 0.0, 0.0);
        } else {
            tangent = tangent.normalize();
        }

        Quaternionf rotation =
                rotationFromDirection(tangent);

        Vector3f axisX = rotation.transform(
                new Vector3f(1.0f, 0.0f, 0.0f)
        );

        Vector3f axisY = rotation.transform(
                new Vector3f(0.0f, 1.0f, 0.0f)
        );

        Vector3f axisZ = rotation.transform(
                new Vector3f(0.0f, 0.0f, 1.0f)
        );

        double jointHalf =
                RopeMeshRenderer.JOINT_HALF;

        double extentX = jointHalf * (
                Math.abs(axisX.x)
                        + Math.abs(axisY.x)
                        + Math.abs(axisZ.x)
        );

        double extentY = jointHalf * (
                Math.abs(axisX.y)
                        + Math.abs(axisY.y)
                        + Math.abs(axisZ.y)
        );

        double extentZ = jointHalf * (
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


    // =========================================================
    // COLLISION DETECTION
    // =========================================================

    private static double requiredClearanceHeight(
            BlockGetter blocks,
            Vec3 point,
            double halfX,
            double halfY,
            double halfZ
    ) {
        double centerY = point.y;

        boolean collided = false;

        int minX =
                (int) Math.floor(point.x - halfX);

        int maxX =
                (int) Math.floor(point.x + halfX);

        int minZ =
                (int) Math.floor(point.z - halfZ);

        int maxZ =
                (int) Math.floor(point.z + halfZ);

        for (int iteration = 0;
             iteration < MAX_VERTICAL_LIFT_STEPS;
             iteration++) {

            double highestSurface =
                    Double.NEGATIVE_INFINITY;

            int minY =
                    (int) Math.floor(centerY - halfY) - 1;

            int maxY =
                    (int) Math.floor(centerY + halfY) + 1;

            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {

                    for (int y = minY; y <= maxY; y++) {

                        BlockPos pos =
                                new BlockPos(x, y, z);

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

                            double minBoxX =
                                    x + box.minX;

                            double maxBoxX =
                                    x + box.maxX;

                            double minBoxY =
                                    y + box.minY;

                            double maxBoxY =
                                    y + box.maxY;

                            double minBoxZ =
                                    z + box.minZ;

                            double maxBoxZ =
                                    z + box.maxZ;

                            // X intersection
                            if (point.x + halfX
                                    < minBoxX - COLLISION_EPSILON
                                    || point.x - halfX
                                    > maxBoxX + COLLISION_EPSILON) {
                                continue;
                            }

                            // Z intersection
                            if (point.z + halfZ
                                    < minBoxZ - COLLISION_EPSILON
                                    || point.z - halfZ
                                    > maxBoxZ + COLLISION_EPSILON) {
                                continue;
                            }

                            // Y intersection
                            if (centerY + halfY
                                    <= minBoxY + COLLISION_EPSILON
                                    || centerY - halfY
                                    >= maxBoxY - COLLISION_EPSILON) {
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

            if (highestSurface
                    == Double.NEGATIVE_INFINITY) {
                break;
            }

            collided = true;

            double nextCenterY =
                    highestSurface
                            + halfY
                            + SURFACE_CLEARANCE;

            if (nextCenterY
                    <= centerY + COLLISION_EPSILON) {
                break;
            }

            centerY = nextCenterY;
        }

        return collided
                ? centerY
                : Double.NEGATIVE_INFINITY;
    }


    // =========================================================
    // SMOOTH HEIGHT PROFILE
    // =========================================================

    private static double[] buildHeightProfile(
            Vec3[] freePoints,
            double[] distances,
            double[] requiredHeights,
            double[] straightHeights
    ) {
        double[] profile =
                new double[SAMPLES + 1];

        boolean hasConstraints = false;

        for (int i = 0; i <= SAMPLES; i++) {

            profile[i] = freePoints[i].y;

            if (Double.isFinite(requiredHeights[i])
                    && requiredHeights[i]
                    > freePoints[i].y + COLLISION_EPSILON) {

                hasConstraints = true;
            }
        }

        if (!hasConstraints) {
            return profile;
        }

        // -----------------------------------------------------
        // SMOOTH RAMP
        // -----------------------------------------------------

        for (int j = 3; j < SAMPLES - 2; j++) {

            if (!Double.isFinite(requiredHeights[j])) {
                continue;
            }

            double lift =
                    requiredHeights[j] - freePoints[j].y;

            if (lift <= COLLISION_EPSILON) {
                continue;
            }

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

                double t =
                        distance / rampLength;

                double smooth =
                        t * t * (3.0 - 2.0 * t);

                double influence =
                        1.0 - smooth;

                double candidateY = Math.min(
                        straightHeights[i],
                        freePoints[i].y + lift * influence
                );

                profile[i] = Math.max(
                        profile[i],
                        candidateY
                );
            }
        }

        // -----------------------------------------------------
        // PRESERVE COLLISION CONSTRAINTS
        // -----------------------------------------------------

        for (int i = 3; i < SAMPLES - 2; i++) {

            if (Double.isFinite(requiredHeights[i])) {

                profile[i] = Math.max(
                        profile[i],
                        Math.min(
                                requiredHeights[i],
                                straightHeights[i]
                        )
                );
            }
        }

        profile[0] = freePoints[0].y;
        profile[SAMPLES] = freePoints[SAMPLES].y;

        // -----------------------------------------------------
        // SMOOTHING PASSES
        // -----------------------------------------------------

        for (int pass = 0;
             pass < SMOOTH_PASSES;
             pass++) {

            double[] next = profile.clone();

            for (int i = 1; i < SAMPLES; i++) {

                double average =
                        profile[i - 1] * 0.25
                                + profile[i] * 0.50
                                + profile[i + 1] * 0.25;

                double minimumY =
                        freePoints[i].y;

                if (Double.isFinite(requiredHeights[i])) {

                    minimumY = Math.max(
                            minimumY,
                            requiredHeights[i]
                    );
                }

                next[i] = Math.min(
                        straightHeights[i],
                        Math.max(minimumY, average)
                );
            }

            next[0] = freePoints[0].y;
            next[SAMPLES] = freePoints[SAMPLES].y;

            profile = next;
        }

        // -----------------------------------------------------
        // FINAL COLLISION CONSTRAINTS
        // -----------------------------------------------------

        for (int i = 3; i < SAMPLES - 2; i++) {

            if (Double.isFinite(requiredHeights[i])) {

                profile[i] = Math.max(
                        profile[i],
                        Math.min(
                                requiredHeights[i],
                                straightHeights[i]
                        )
                );
            }
        }

        return profile;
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
    // DISTANCE
    // =========================================================

    double length() {
        return accumulatedLength[SAMPLES];
    }


    private double parameterAtDistance(
            double distance
    ) {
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


    // =========================================================
    // POINT ON CURVE
    // =========================================================

    private Vec3 pointAtT(double t) {

        double sample = Math.max(
                0.0,
                Math.min(1.0, t)
        ) * SAMPLES;

        int index = Math.min(
                SAMPLES - 1,
                (int) Math.floor(sample)
        );

        double alpha =
                sample - index;

        return points[index].lerp(
                points[index + 1],
                alpha
        );
    }

    // Точка по фиксированному параметру прямого отрезка.
// 0.0 — начало, 1.0 — конец.
    Vec3 pointAtParameter(double t) {
        return toRenderPosition(pointAtT(t));
    }


    // Расстояние вдоль уже построенной кривой
// до точки с фиксированным параметром.
    double distanceAtParameter(double t) {
        t = Math.max(0.0, Math.min(1.0, t));

        double sample = t * SAMPLES;

        int index = Math.min(
                SAMPLES - 1,
                (int) Math.floor(sample)
        );

        double alpha = sample - index;

        return accumulatedLength[index]
                + (accumulatedLength[index + 1]
                - accumulatedLength[index]) * alpha;
    }


    static double estimateFreeLength(
            Vec3 start,
            Vec3 end,
            Vec3 sagDirection,
            double sag
    ) {
        sag = softenSag(start, end, sag);

        Vec3 sagAxis = sagDirection == null
                || sagDirection.lengthSqr() < 0.000001
                ? new Vec3(0.0, -1.0, 0.0)
                : sagDirection.normalize();

        Vec3 previous = createFreePoint(
                start,
                end,
                sag,
                sagAxis,
                0.0
        );

        double result = 0.0;

        for (int i = 1; i <= SAMPLES; i++) {
            double t = (double) i / SAMPLES;

            Vec3 current = createFreePoint(
                    start,
                    end,
                    sag,
                    sagAxis,
                    t
            );

            result += previous.distanceTo(current);
            previous = current;
        }

        return result;
    }

    // =========================================================
    // SHIP PLOT -> WORLD
    // =========================================================

    private Vec3 toRenderPosition(
            Vec3 point
    ) {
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


    Vec3 pointAtDistance(
            double distance
    ) {
        double t =
                parameterAtDistance(distance);

        return toRenderPosition(
                pointAtT(t)
        );
    }


    // =========================================================
    // TANGENT
    // =========================================================

    Vec3 tangentAtDistance(
            double distance
    ) {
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

        Vec3 before =
                pointAtDistance(beforeDistance);

        Vec3 after =
                pointAtDistance(afterDistance);

        Vec3 tangent =
                after.subtract(before);

        if (tangent.lengthSqr() < 0.000001) {
            return new Vec3(1.0, 0.0, 0.0);
        }

        return tangent.normalize();
    }
}
