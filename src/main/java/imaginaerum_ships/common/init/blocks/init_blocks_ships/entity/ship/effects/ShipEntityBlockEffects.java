package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.effects;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;

import net.minecraft.CrashReport;
import net.minecraft.CrashReportCategory;
import net.minecraft.ReportedException;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Consumer;

public final class ShipEntityBlockEffects {

    private static final double SEARCH_RADIUS = 128.0;
    private static final double BOUNDS_EPSILON = 1.0E-7;

    private ShipEntityBlockEffects() {
    }

    /**
     * Проверяет блоки кораблей, внутри которых находится сущность.
     *
     * Вызывается после стандартной ванильной проверки блоков.
     */
    public static void checkInsideBlocks(
            Entity entity,
            Level level,
            Consumer<BlockState> onInsideBlock
    ) {
        // Сам корабль не должен взаимодействовать со своими блоками.
        if (entity instanceof ShipEntity || entity.isRemoved()) {
            return;
        }

        AABB entityBounds = entity.getBoundingBox();

        // Ищем корабли поблизости.
        List<ShipEntity> ships = ShipRegistry.intersecting(
                level,
                entityBounds.inflate(0.001)
        );

        for (ShipEntity ship : ships) {

            if (!entity.isAlive()) {
                return;
            }

            ShipPlot plot = ship.getPlot();

            if (plot == null) {
                continue;
            }

            // Переводим bounding box сущности в локальные координаты корабля.
            AABB localBounds = toLocalBounds(ship, entityBounds);

            BlockPos minLocal = BlockPos.containing(
                    localBounds.minX + BOUNDS_EPSILON,
                    localBounds.minY + BOUNDS_EPSILON,
                    localBounds.minZ + BOUNDS_EPSILON
            );

            BlockPos maxLocal = BlockPos.containing(
                    localBounds.maxX - BOUNDS_EPSILON,
                    localBounds.maxY - BOUNDS_EPSILON,
                    localBounds.maxZ - BOUNDS_EPSILON
            );

            if (maxLocal.getX() < minLocal.getX()
                    || maxLocal.getY() < minLocal.getY()
                    || maxLocal.getZ() < minLocal.getZ()) {
                continue;
            }

            BlockPos.MutableBlockPos mutableLocal = new BlockPos.MutableBlockPos();

            for (int x = minLocal.getX(); x <= maxLocal.getX(); x++) {
                for (int y = minLocal.getY(); y <= maxLocal.getY(); y++) {
                    for (int z = minLocal.getZ(); z <= maxLocal.getZ(); z++) {

                        if (!entity.isAlive()) {
                            return;
                        }

                        mutableLocal.set(x, y, z);

                        if (!plot.canHold(mutableLocal)) {
                            continue;
                        }

                        BlockPos localPos = mutableLocal.immutable();

                        // Индекс корабля позволяет быстро пропустить пустые позиции.
                        BlockState indexedState = ship.getShipBlockState(localPos);

                        if (indexedState.isAir()) {
                            continue;
                        }

                        // Получаем фактическое состояние из настоящего ShipPlotChunk.
                        BlockPos plotPos = plot.toPlot(localPos);
                        BlockState state = level.getBlockState(plotPos);

                        if (state.isAir()) {
                            continue;
                        }

                        try {
                            // Оригинальная обработка блока Minecraft.
                            state.entityInside(level, plotPos, entity);

                            // Дополнительная ванильная обработка Entity.
                            onInsideBlock.accept(state);

                        } catch (Throwable throwable) {

                            CrashReport report = CrashReport.forThrowable(
                                    throwable,
                                    "Colliding entity with ship block"
                            );

                            CrashReportCategory category = report.addCategory(
                                    "Ship block being collided with"
                            );

                            CrashReportCategory.populateBlockDetails(
                                    category,
                                    level,
                                    plotPos,
                                    state
                            );

                            throw new ReportedException(report);
                        }
                    }
                }
            }
        }
    }

    /**
     * Преобразует все 8 углов мирового AABB в локальные координаты корабля.
     * Это важно: корабль может иметь произвольный yaw.
     */
    private static AABB toLocalBounds(ShipEntity ship, AABB worldBounds) {

        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;

        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;

        for (int x = 0; x <= 1; x++) {
            for (int y = 0; y <= 1; y++) {
                for (int z = 0; z <= 1; z++) {

                    Vec3 worldCorner = new Vec3(
                            x == 0 ? worldBounds.minX : worldBounds.maxX,
                            y == 0 ? worldBounds.minY : worldBounds.maxY,
                            z == 0 ? worldBounds.minZ : worldBounds.maxZ
                    );

                    Vec3 local = ship.worldToLocal(worldCorner);

                    minX = Math.min(minX, local.x);
                    minY = Math.min(minY, local.y);
                    minZ = Math.min(minZ, local.z);

                    maxX = Math.max(maxX, local.x);
                    maxY = Math.max(maxY, local.y);
                    maxZ = Math.max(maxZ, local.z);
                }
            }
        }

        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }
}