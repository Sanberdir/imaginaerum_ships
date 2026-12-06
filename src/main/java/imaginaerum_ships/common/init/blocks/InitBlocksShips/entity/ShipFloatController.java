
package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;

import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.companion.math.Pose3d;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;

import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.OptionalDouble;

public final class ShipFloatController {

    public static final String SHIP_MARKER =
            "imaginaerum_ships_ship";

    // Нижняя точка корпуса находится на 0.5 блока ниже воды.
    private static final double DRAFT = 0.5;

    private static final int GRID_SIZE = 5;

    private static final double POSITION_EPSILON = 0.0001;

    private static final double ROTATION_EPSILON = 1.0E-8;

    private ShipFloatController() {}

    /**
     * Вызывается после каждого физического подшага Sable.
     */
    public static void afterPhysicsPose(ServerSubLevel ship) {

        CompoundTag data = ship.getUserDataTag();

        if (data == null || !data.getBoolean(SHIP_MARKER)) {
            return;
        }

        if (ship.isRemoved()) {
            return;
        }

        ServerLevel level = ship.getLevel();

        ServerSubLevelContainer container =
                SubLevelContainer.getContainer(level);

        if (container == null) {
            return;
        }

        RigidBodyHandle handle =
                container.physicsSystem().getPhysicsHandle(ship);

        if (handle == null || !handle.isValid()) {
            return;
        }

// Получаем актуальную логическую позу.
        Pose3d pose = ship.logicalPose();

// Обновляем глобальные границы по текущей позе.
        ship.updateBoundingBox();

        BoundingBox3dc worldBounds =
                ship.boundingBox();

        OptionalDouble water =
                findWaterSurface(level, worldBounds);

        if (water.isEmpty()) {
            return;
        }

        double waterY = water.getAsDouble();

        Quaterniond current =
                new Quaterniond(pose.orientation()).normalize();

        // Сохраняем направление носа.
        Vector3d forward =
                current.transform(new Vector3d(0.0, 0.0, 1.0));

        forward.y = 0.0;

        if (forward.lengthSquared() < 1.0E-10) {
            forward.set(0.0, 0.0, 1.0);
        }

        forward.normalize();

        double yaw = Math.atan2(forward.x, forward.z);

        // Целевая ориентация без крена и дифферента.
        Quaterniond upright =
                new Quaterniond().rotationY(yaw);

        // Геометрические границы корабля в plot.
        BoundingBox3ic localBounds =
                ship.getPlot().getBoundingBox();

        // Нижняя точка относительно центра вращения.
        double bottomOffset =
                calculateBottomOffset(localBounds, pose, upright);

        // Постоянная осадка.
        double targetY =
                waterY - DRAFT - bottomOffset;

        Vector3d targetPosition =
                new Vector3d(pose.position());

        targetPosition.y = targetY;

        // Снимаем вертикальную скорость.
        Vector3d linearVelocity =
                handle.getLinearVelocity(new Vector3d());

        // Снимаем угловую скорость по X/Z.
        Vector3d angularVelocity =
                handle.getAngularVelocity(new Vector3d());

        Vector3d linearCorrection = new Vector3d(
                0.0,
                -linearVelocity.y,
                0.0
        );

        Vector3d angularCorrection = new Vector3d(
                -angularVelocity.x,
                0.0,
                -angularVelocity.z
        );

        if (Math.abs(linearVelocity.y) > POSITION_EPSILON ||
                Math.abs(angularVelocity.x) > POSITION_EPSILON ||
                Math.abs(angularVelocity.z) > POSITION_EPSILON) {

            handle.addLinearAndAngularVelocity(
                    linearCorrection,
                    angularCorrection
            );
        }

        double orientationDot =
                Math.abs(current.dot(upright));

        boolean rotationChanged =
                1.0 - orientationDot > ROTATION_EPSILON;

        boolean positionChanged =
                Math.abs(pose.position().y - targetY) > POSITION_EPSILON;

        if (positionChanged || rotationChanged) {

            handle.teleport(
                    targetPosition,
                    upright
            );
            ship.updateBoundingBox();
            // Синхронизируем логическую позу с физическим телом.
            pose.position().set(targetPosition);
            pose.orientation().set(upright);
        }

        // Не позволяем Sable сохранять старые значения крена.
        ship.latestLinearVelocity.y = 0.0;

        ship.latestAngularVelocity.x = 0.0;
        ship.latestAngularVelocity.z = 0.0;
    }

    /**
     * Находит нижнюю точку параллелепипеда
     * после применения новой ориентации.
     */
    private static double calculateBottomOffset(
            BoundingBox3ic bounds,
            Pose3d pose,
            Quaterniond orientation
    ) {
        double minY = Double.POSITIVE_INFINITY;

        double[] xs = {
                bounds.minX(),
                bounds.maxX() + 1.0
        };

        double[] ys = {
                bounds.minY(),
                bounds.maxY() + 1.0
        };

        double[] zs = {
                bounds.minZ(),
                bounds.maxZ() + 1.0
        };

        for (double x : xs) {
            for (double y : ys) {
                for (double z : zs) {

                    Vector3d offset =
                            new Vector3d(x, y, z);

                    offset.sub(pose.rotationPoint());
                    offset.mul(pose.scale());

                    orientation.transform(offset);

                    minY = Math.min(minY, offset.y);
                }
            }
        }

        return minY;
    }

    /**
     * Определяет среднюю поверхность воды под корпусом.
     */
    private static OptionalDouble findWaterSurface(
            ServerLevel level,
            BoundingBox3dc bounds
    ) {

        List<Double> heights = new ArrayList<>();

        double minX = bounds.minX() + 0.5;
        double maxX = bounds.maxX() - 0.5;

        double minZ = bounds.minZ() + 0.5;
        double maxZ = bounds.maxZ() - 0.5;

        if (maxX < minX) {
            minX = maxX =
                    (bounds.minX() + bounds.maxX()) * 0.5;
        }

        if (maxZ < minZ) {
            minZ = maxZ =
                    (bounds.minZ() + bounds.maxZ()) * 0.5;
        }

        for (int ix = 0; ix < GRID_SIZE; ix++) {

            double tx = ix / (double) (GRID_SIZE - 1);

            int x = Mth.floor(Mth.lerp(tx, minX, maxX));

            for (int iz = 0; iz < GRID_SIZE; iz++) {

                double tz = iz / (double) (GRID_SIZE - 1);

                int z = Mth.floor(Mth.lerp(tz, minZ, maxZ));

                int surfaceBlockY = level.getHeight(
                        Heightmap.Types.WORLD_SURFACE,
                        x,
                        z
                );

                if (surfaceBlockY <= level.getMinBuildHeight()) {
                    continue;
                }

                BlockPos fluidPos =
                        new BlockPos(x, surfaceBlockY - 1, z);

                FluidState fluid =
                        level.getFluidState(fluidPos);

                if (!fluid.is(FluidTags.WATER)) {
                    continue;
                }

                double surfaceY =
                        fluidPos.getY() +
                                fluid.getHeight(level, fluidPos);

                heights.add(surfaceY);
            }
        }

        if (heights.isEmpty()) {
            return OptionalDouble.empty();
        }

        Collections.sort(heights);

        int middle = heights.size() / 2;

        double median;

        if (heights.size() % 2 == 0) {
            median = (
                    heights.get(middle - 1) +
                            heights.get(middle)
            ) * 0.5;
        } else {
            median = heights.get(middle);
        }

        return OptionalDouble.of(median);
    }
}
