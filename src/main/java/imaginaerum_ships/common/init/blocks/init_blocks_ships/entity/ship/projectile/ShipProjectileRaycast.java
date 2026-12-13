package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.projectile;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.mixin.projectile.ClipContextAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class ShipProjectileRaycast {

    private ShipProjectileRaycast() {
    }

    /**
     * hit — полностью в координатах plot.
     * worldLocation — та же точка в мировых координатах,
     * только для сравнения расстояний.
     */
    public record ShipHit(BlockHitResult hit, Vec3 worldLocation) {
    }

    @Nullable
    public static ShipHit clipShips(Level level, ClipContext context) {

        Vec3 worldStart = context.getFrom();
        Vec3 worldEnd = context.getTo();

        ClipContextAccessor accessor = (ClipContextAccessor) (Object) context;

        ShipHit closest = null;
        double closestDistance = Double.POSITIVE_INFINITY;

        for (ShipEntity ship : ShipProjectileRegistry.getShips(level)) {

            if (ship.isRemoved()
                    || ship.getBlockCount() <= 0
                    || ship.getPlot() == null) {
                continue;
            }

            AABB worldBounds = ship.getWorldShipBounds().inflate(0.01);

            if (!worldBounds.contains(
                    worldStart.x, worldStart.y, worldStart.z
            ) && worldBounds.clip(worldStart, worldEnd).isEmpty()) {
                continue;
            }

            // Мировой луч -> локальный луч корабля.
            Vec3 localStart = ship.worldToLocal(worldStart);
            Vec3 localEnd = ship.worldToLocal(worldEnd);

            ClipContext localContext = new ClipContext(
                    localStart,
                    localEnd,
                    accessor.imaginaerum$getBlock(),
                    accessor.imaginaerum$getFluid(),
                    accessor.imaginaerum$getCollisionContext()
            );

            BlockHitResult localHit =
                    new ShipBlockGetter(ship).clip(localContext);

            if (localHit.getType() == HitResult.Type.MISS) {
                continue;
            }

            // Координаты точки попадания для сравнения с миром.
            // Точка попадания в мировых координатах.
            Vec3 worldLocation = ship.localToWorld(
                    localHit.getLocation()
            );

// Позиция блока в plot-координатах.
            BlockPos plotPos = ship.toPlotPos(
                    localHit.getBlockPos()
            );

// Переводим направление нормали из локальной системы в мировую.
            Direction localDirection = localHit.getDirection();

            double radians = Math.toRadians(ship.getShipYaw());
            double cos = Math.cos(radians);
            double sin = Math.sin(radians);

            double nx = localDirection.getStepX();
            double ny = localDirection.getStepY();
            double nz = localDirection.getStepZ();

            double worldNx = nx * cos - nz * sin;
            double worldNz = nx * sin + nz * cos;

            Direction worldDirection = Direction.getNearest(
                    worldNx,
                    ny,
                    worldNz
            );

// ВАЖНО:
// location — мировые координаты.
// blockPos — координаты plot.
            BlockHitResult worldHit = new BlockHitResult(
                    worldLocation,
                    worldDirection,
                    plotPos,
                    localHit.isInside()
            );

            double distance = worldStart.distanceToSqr(worldLocation);

            if (distance < closestDistance) {
                closestDistance = distance;
                closest = new ShipHit(worldHit, worldLocation);
            }
        }

        return closest;
    }
}