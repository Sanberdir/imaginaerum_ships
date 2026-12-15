package imaginaerum_ships.mixin.entity.sleep;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ShipCollision;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityShipSleepMixin extends Entity {

    @Unique
    private BlockPos imaginaerum$shipBedPosition;

    @Unique
    private Vec3 imaginaerum$lastWorldSleepPosition;

    public LivingEntityShipSleepMixin(EntityType<?> entityType, Level level) {
        super(entityType, level);
    }

    /**
     * Перемещаем спящего из координат plot
     * в физические координаты кровати на корабле.
     *
     * Аналог Sable LivingEntityMixin#setPosToBed.
     */
    @Inject(
            method = "setPosToBed",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$setPositionToShipBed(
            BlockPos bedPos,
            CallbackInfo ci
    ) {
        ShipPlot plot = ShipPlotManager.findPlot(
                level(),
                bedPos.getX(),
                bedPos.getZ()
        );

        if (plot == null) return;

        if (plot.getShip().isRemoved()) return;

        imaginaerum$shipBedPosition = bedPos.immutable();
        imaginaerum$lastWorldSleepPosition = position();

        // Ванильное положение игрока над кроватью.
        Vec3 plotPosition = new Vec3(
                bedPos.getX() + 0.5,
                bedPos.getY() + 0.6875,
                bedPos.getZ() + 0.5
        );

        Vec3 worldPosition = plot.getShip().plotToWorld(plotPosition);

        setPos(
                worldPosition.x,
                worldPosition.y,
                worldPosition.z
        );

        ci.cancel();
    }

    /**
     * После начала сна обновляем привязку сущности к кораблю.
     * Иначе ShipCollision может продолжить использовать старую точку.
     */
    @Inject(
            method = "startSleeping",
            at = @At("TAIL")
    )
    private void imaginaerum$afterStartSleeping(
            BlockPos bedPos,
            CallbackInfo ci
    ) {
        ShipPlot plot = ShipPlotManager.findPlot(
                level(),
                bedPos.getX(),
                bedPos.getZ()
        );

        if (plot == null || plot.getShip().isRemoved()) return;

        imaginaerum$shipBedPosition = bedPos.immutable();

        ShipCollision.afterMove(this, Vec3.ZERO);
    }

    /**
     * Запоминаем кровать до того, как ваниль очистит sleepingPos.
     */
    @Inject(
            method = "stopSleeping",
            at = @At("HEAD")
    )
    private void imaginaerum$beforeStopSleeping(CallbackInfo ci) {
        if (imaginaerum$shipBedPosition == null) {
            imaginaerum$shipBedPosition =
                    ((LivingEntity) (Object) this)
                            .getSleepingPos()
                            .orElse(null);
        }
    }

    /**
     * Возвращаем игрока из координат plot
     * на физическую позицию корабля.
     */
    @Inject(
            method = "stopSleeping",
            at = @At("TAIL")
    )
    private void imaginaerum$afterStopSleeping(CallbackInfo ci) {
        BlockPos bedPos = imaginaerum$shipBedPosition;

        imaginaerum$shipBedPosition = null;

        if (bedPos == null) return;

        ShipPlot plot = ShipPlotManager.findPlot(
                level(),
                bedPos.getX(),
                bedPos.getZ()
        );

        if (plot == null || plot.getShip().isRemoved()) {
            // Не оставляем сущность в удалённых plot-координатах.
            if (imaginaerum$lastWorldSleepPosition != null) {
                setPos(
                        imaginaerum$lastWorldSleepPosition.x,
                        imaginaerum$lastWorldSleepPosition.y,
                        imaginaerum$lastWorldSleepPosition.z
                );
            }

            imaginaerum$lastWorldSleepPosition = null;
            return;
        }

        Vec3 worldPosition = plot.getShip().plotToWorld(position());

        setPos(
                worldPosition.x,
                worldPosition.y,
                worldPosition.z
        );

        imaginaerum$lastWorldSleepPosition = null;

        ShipCollision.afterMove(this, Vec3.ZERO);
    }

    /**
     * Обновляем запасную физическую позицию, пока игрок спит.
     */
    @Inject(
            method = "tick",
            at = @At("TAIL")
    )
    private void imaginaerum$updateSleepPosition(CallbackInfo ci) {
        if (((LivingEntity) (Object) this).isSleeping()) {
            imaginaerum$lastWorldSleepPosition = position();
        }
    }
}