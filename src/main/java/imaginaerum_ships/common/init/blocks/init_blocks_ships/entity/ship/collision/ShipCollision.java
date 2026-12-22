package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision.ShipCollisionEdgeHandler;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision.ShipCollisionMovement;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision.ShipCollisionPushOut;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision.ShipCollisionStepHandler;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision.ShipCollisionSupport;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision.ShipCollisionTransport;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopeCollisionManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Публичный фасад системы коллизий корабля.
 * Реализация разделена на специализированные классы в пакете ship_colision.
 * Существующие вызовы ShipCollision.* остаются без изменений.
 */
public final class ShipCollision {

    private ShipCollision() {}

    /** Вызывается непосредственно перед Entity.move(). */
    public static void beforeMove(Entity entity, Vec3 movement) {
        if (entity instanceof ShipEntity || entity.isRemoved()) return;

        if (!(entity instanceof Player)) {
            ShipCollisionTransport.carryWithShip(entity);
            ShipCollisionPushOut.pushOutOfShips(entity);
        }

        // Переносим сущность вместе с поднимающимся канатом.
        RopeCollisionManager.carryWithRopes(entity);

        // Исправляем проникновение каната в хитбокс сущности.
        RopeCollisionManager.resolveRopePenetration(entity);

        ShipCollisionSupport.updateGroundSupport(entity, movement);
    }

    /** Переносит игрока вместе с кораблём на отдельном этапе тика. */
    public static void carryPlayerOnTick(Entity entity) {
        ShipCollisionTransport.carryPlayerOnTick(entity);
    }

    public static void afterMove(Entity entity, Vec3 movement) {
        ShipCollisionStepHandler.afterMove(entity, movement);

        if (!(entity instanceof ShipEntity) && !entity.isRemoved()) {
            RopeCollisionManager.updateSupportSample(entity);
        }
    }

    public static double getShipAnimationDistance(Entity entity) {
        return ShipCollisionStepHandler.getShipAnimationDistance(entity);
    }

    public static ShipEntity getTrackingShip(Entity entity) {
        return ShipCollisionSupport.getTrackingShip(entity);
    }

    public static boolean intersectsShipCollision(Entity entity, AABB worldBox) {
        return ShipCollisionPushOut.intersectsShipCollision(entity, worldBox);
    }

    /** Возвращает разрешённое перемещение с учётом коллизий кораблей. */
    public static Vec3 collide(Entity entity, Vec3 movement) {
        return ShipCollisionMovement.collide(entity, movement);
    }

    /** Обрабатывает удержание игрока на краю палубы при зажатом Shift. */
    public static Vec3 maybeBackOffFromEdge(
            Player player,
            Vec3 movement,
            MoverType moverType
    ) {
        return ShipCollisionEdgeHandler.maybeBackOffFromEdge(
                player,
                movement,
                moverType
        );
    }
}
