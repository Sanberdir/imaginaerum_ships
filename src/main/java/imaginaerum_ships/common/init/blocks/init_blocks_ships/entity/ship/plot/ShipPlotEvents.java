
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public final class ShipPlotEvents {

    private static final boolean DEBUG = true;

    private ShipPlotEvents() {
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();

        if (entity instanceof ItemEntity item) {
            System.out.println(
                    "[SHIP ITEM JOIN]"
                            + " side=" + event.getLevel().isClientSide()
                            + " id=" + item.getId()
                            + " pos=" + item.position()
                            + " removed=" + item.isRemoved()
            );
        }
    }
    @SubscribeEvent
    public static void onItemTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ItemEntity item)) {
            return;
        }

        // Логируем только первые 5 тиков жизни предмета,
        // чтобы не заспамить лог.
        if (item.tickCount <= 5) {
            System.out.println("[SHIP ITEM TICK]"
                    + " id=" + item.getId()
                    + " tick=" + item.tickCount
                    + " pos=" + item.position()
                    + " delta=" + item.getDeltaMovement()
                    + " onGround=" + item.onGround()
                    + " hasPickUpDelay=" + item.hasPickUpDelay()
                    + " removed=" + item.isRemoved()
                    + " stack=" + item.getItem());
        }
    }

    /**
     * Перенос сущности из координат plot в мировые координаты корабля.
     * Логика преобразования основана на EntitySubLevelUtil.kickEntity из Sable.
     */
    private static void kickEntity(ShipEntity ship, Entity entity) {

        // Сохраняем исходные параметры до преобразования.
        Vec3 plotPosition = entity.position();
        Vec3 localVelocity = entity.getDeltaMovement();
        Vec3 localLook = entity.getLookAngle();

        double yawRadians = Math.toRadians(ship.getShipYaw());

        // FallingBlockEntity позиционируется с учётом центра.
        Vec3 anchor = Vec3.ZERO;

        if (entity instanceof FallingBlockEntity) {
            anchor = new Vec3(
                    0.0,
                    entity.getBbHeight() / 2.0,
                    0.0
            );
        }

        // Преобразуем позицию с учётом точки привязки.
        Vec3 worldPosition = ship.plotToWorld(
                plotPosition.add(anchor)
        ).subtract(anchor);

        /*
         * ВАЖНО:
         * moveTo вместо setPos.
         * Аналогично Sable, обновляем позицию сущности
         * через полноценный метод перемещения.
         */
        entity.moveTo(
                worldPosition.x,
                worldPosition.y,
                worldPosition.z
        );

        // Преобразуем относительную скорость поворотом корабля.
        Vec3 worldVelocity = rotateY(localVelocity, yawRadians);

        // Сохраняем наследование линейной скорости корабля.
        worldVelocity = worldVelocity.add(ship.getDeltaMovement());

        entity.setDeltaMovement(worldVelocity);

        // Преобразуем направление взгляда.
        Vec3 worldLook = rotateY(localLook, yawRadians);

        if (worldLook.lengthSqr() > 1.0E-8) {
            entity.lookAt(
                    EntityAnchorArgument.Anchor.FEET,
                    entity.position().add(worldLook)
            );
        }

        // Стрелы требуют отдельного пересчёта ориентации.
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

        if (DEBUG) {
            System.out.println(
                    "[SHIP ENTITY KICK]"
                            + " type=" + entity.getType()
                            + " id=" + entity.getId()
                            + " plot=" + plotPosition
                            + " world=" + entity.position()
                            + " velocity=" + entity.getDeltaMovement()
                            + " added=" + entity.isAddedToLevel()
            );
        }
    }

    /**
     * Поворот направления вокруг вертикальной оси.
     */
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
