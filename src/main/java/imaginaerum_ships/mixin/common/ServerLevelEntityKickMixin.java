
package imaginaerum_ships.mixin.common;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ServerLevelEntityKickMixin {

    @Inject(method = "addFreshEntity", at = @At("HEAD"))
    private void imaginaerum$kickEntityBeforeAdd(
            Entity entity,
            CallbackInfoReturnable<Boolean> cir
    ) {
        ServerLevel level = (ServerLevel) (Object) this;

        if (entity.isRemoved()) return;
        if (entity.level() != level) return;

        if (entity instanceof ShipEntity) return;
        if (entity instanceof HangingEntity) return;

        ShipPlot plot = ShipPlotManager.findPlot(
                level,
                entity.getX(),
                entity.getZ()
        );

        if (plot == null) return;

        ShipEntity ship = plot.getShip();

        if (ship == null || ship.isRemoved()) return;

        // Сохраняем исходные координаты и движение сущности.
        Vec3 plotPosition = entity.position();
        Vec3 localVelocity = entity.getDeltaMovement();
        Vec3 localLook = entity.getLookAngle();

        double yawRadians = Math.toRadians(ship.getShipYaw());

        // Как в Sable: учитываем центр FallingBlockEntity.
        Vec3 anchor = Vec3.ZERO;

        if (entity instanceof FallingBlockEntity) {
            anchor = new Vec3(
                    0.0,
                    entity.getBbHeight() / 2.0,
                    0.0
            );
        }

        // Перемещаем сущность до её добавления в EntityManager.
        Vec3 worldPosition = ship.plotToWorld(
                plotPosition.add(anchor)
        ).subtract(anchor);

        entity.moveTo(
                worldPosition.x,
                worldPosition.y,
                worldPosition.z
        );

        // Поворачиваем локальную скорость корабля в мировую.
        Vec3 worldVelocity = rotateY(localVelocity, yawRadians);

        // Сохраняем существующую модель движения корабля.
        worldVelocity = worldVelocity.add(ship.getDeltaMovement());

        entity.setDeltaMovement(worldVelocity);

        Vec3 worldLook = rotateY(localLook, yawRadians);

        if (worldLook.lengthSqr() > 1.0E-8) {
            entity.lookAt(
                    EntityAnchorArgument.Anchor.FEET,
                    entity.position().add(worldLook)
            );
        }

        if (entity instanceof AbstractArrow) {
            Vec3 velocity = entity.getDeltaMovement();
            double horizontal = velocity.horizontalDistance();

            entity.setYRot(
                    (float) (
                            Math.atan2(velocity.x, velocity.z)
                                    * 180.0 / Math.PI
                    )
            );

            entity.setXRot(
                    (float) (
                            Math.atan2(velocity.y, horizontal)
                                    * 180.0 / Math.PI
                    )
            );
        }

        System.out.println(
                "[SHIP ADD HEAD KICK]"
                        + " type=" + entity.getType()
                        + " id=" + entity.getId()
                        + " plot=" + plotPosition
                        + " world=" + entity.position()
                        + " velocity=" + entity.getDeltaMovement()
        );
    }

    private static Vec3 rotateY(Vec3 vector, double radians) {
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);

        return new Vec3(
                vector.x * cos - vector.z * sin,
                vector.y,
                vector.x * sin + vector.z * cos
        );
    }
}
