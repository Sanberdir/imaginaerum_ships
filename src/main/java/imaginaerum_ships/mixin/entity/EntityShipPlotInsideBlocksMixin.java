package imaginaerum_ships.mixin.entity;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.CrashReport;
import net.minecraft.CrashReportCategory;
import net.minecraft.ReportedException;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityShipPlotInsideBlocksMixin {

    private static final double EPSILON = 1.0E-7;

    @Shadow
    private Level level;

    @Shadow
    public abstract boolean isAlive();

    @Shadow
    public abstract AABB getBoundingBox();

    @Shadow
    protected abstract void onInsideBlock(BlockState blockState);

    /**
     * Дополнительно проверяем блоки кораблей,
     * с которыми пересекается физическая AABB сущности.
     *
     * Аналог EntityMixin из Sable.
     */
    @Inject(
            method = "checkInsideBlocks",
            at = @At("TAIL")
    )
    private void imaginaerum$checkInsideShipPlots(CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;

        if (!isAlive()) return;

        AABB worldBounds = getBoundingBox();

        for (ShipPlot plot : ShipPlotManager.get(level).getAllPlots()) {
            ShipEntity ship = plot.getShip();

            if (ship.isRemoved()) continue;

            // Быстрая проверка: пересекается ли сущность с областью корабля.
            if (!ship.getWorldShipBounds()
                    .inflate(1.0E-4)
                    .intersects(worldBounds)) {
                continue;
            }

            // Переводим AABB сущности в координаты plot.
            AABB plotBounds = transformToPlot(worldBounds, ship);

            BlockPos minPos = BlockPos.containing(
                    plotBounds.minX + EPSILON,
                    plotBounds.minY + EPSILON,
                    plotBounds.minZ + EPSILON
            );

            BlockPos maxPos = BlockPos.containing(
                    plotBounds.maxX - EPSILON,
                    plotBounds.maxY - EPSILON,
                    plotBounds.maxZ - EPSILON
            );

            // Ограничиваем поиск фактическими границами структуры корабля.
            BlockPos shipMin = plot.toPlot(ship.getMinBlock());
            BlockPos shipMax = plot.toPlot(ship.getMaxBlock());

            int minX = Math.max(minPos.getX(), shipMin.getX());
            int minY = Math.max(minPos.getY(), shipMin.getY());
            int minZ = Math.max(minPos.getZ(), shipMin.getZ());

            int maxX = Math.min(maxPos.getX(), shipMax.getX());
            int maxY = Math.min(maxPos.getY(), shipMax.getY());
            int maxZ = Math.min(maxPos.getZ(), shipMax.getZ());

            if (minX > maxX || minY > maxY || minZ > maxZ) {
                continue;
            }

            BlockPos min = new BlockPos(minX, minY, minZ);
            BlockPos max = new BlockPos(maxX, maxY, maxZ);

            if (!level.hasChunksAt(min, max)) {
                continue;
            }

            BlockPos.MutableBlockPos mutablePos =
                    new BlockPos.MutableBlockPos();

            for (int x = minX; x <= maxX; x++) {
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) {

                        if (!isAlive()) return;

                        mutablePos.set(x, y, z);

                        BlockState state = level.getBlockState(mutablePos);

                        if (state.isAir()) continue;

                        try {
                            // Вызов штатной логики блока при нахождении сущности внутри него.
                            state.entityInside(level, mutablePos, entity);

                            // Сохраняем ванильные эффекты нахождения внутри блока.
                            onInsideBlock(state);

                        } catch (Throwable throwable) {
                            CrashReport report = CrashReport.forThrowable(
                                    throwable,
                                    "Colliding entity with ship plot block"
                            );

                            CrashReportCategory category =
                                    report.addCategory("Ship plot block");

                            CrashReportCategory.populateBlockDetails(
                                    category,
                                    level,
                                    mutablePos,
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
     * Преобразует все восемь углов мирового AABB
     * в координаты plot и строит новый охватывающий AABB.
     *
     * Учитывает поворот корабля.
     */
    private static AABB transformToPlot(
            AABB worldBounds,
            ShipEntity ship
    ) {
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;

        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;

        for (int x = 0; x <= 1; x++) {
            for (int y = 0; y <= 1; y++) {
                for (int z = 0; z <= 1; z++) {

                    Vec3 corner = new Vec3(
                            x == 0 ? worldBounds.minX : worldBounds.maxX,
                            y == 0 ? worldBounds.minY : worldBounds.maxY,
                            z == 0 ? worldBounds.minZ : worldBounds.maxZ
                    );

                    Vec3 local = ship.worldToPlot(corner);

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