package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Перенос сущностей вместе с движением и поворотом корабля. */
public final class ShipCollisionTransport {

    private static final double EPS = 1.0E-7;

    private ShipCollisionTransport() {}

    /** Перенос игрока выполняется отдельным вызовом на тике. */
    public static void carryPlayerOnTick(Entity entity) {
        if (!(entity instanceof Player)
                || entity instanceof ShipEntity
                || entity.isRemoved()) {
            return;
        }

        ShipCollisionState.TrackingState state = ShipCollisionState.get(entity);
        if (state == null) return;

        ShipEntity ship = ShipCollisionState.getShip(entity, state);
        if (ship == null || ship.isRemoved()) {
            ShipCollisionState.remove(entity);
            return;
        }

        Vec3 newAnchor = ship.localToWorldPhysics(state.localPosition);
        Vec3 shipDelta = newAnchor.subtract(state.worldAnchor);

        // Добавляем движение корабля, не отменяя собственное движение игрока.
        if (shipDelta.lengthSqr() > EPS) {
            entity.setPos(
                    entity.getX() + shipDelta.x,
                    entity.getY() + shipDelta.y,
                    entity.getZ() + shipDelta.z
            );
        }

        state.worldAnchor = newAnchor;
        state.shipYaw = ship.getShipPhysicsYaw();
    }

    /** Переносит неживые сущности и мобов вместе с кораблём. */
    public static void carryWithShip(Entity entity) {
        if (entity.level().isClientSide) return;

        // Entity.move может вызываться несколько раз за тик.
        // Проверка и отметка тика выполняются атомарно.
        ShipCollisionState.TrackingState state =
                ShipCollisionState.claimCarryTick(entity);
        if (state == null) return;

        ShipEntity ship = ShipCollisionState.getShip(entity, state);
        if (ship == null) {
            ShipCollisionState.remove(entity);
            return;
        }

        Vec3 newAnchor = ship.localToWorldPhysics(state.localPosition);
        Vec3 delta = newAnchor.subtract(state.worldAnchor);

        if (delta.lengthSqr() > EPS) {
            entity.setPos(
                    entity.getX() + delta.x,
                    entity.getY() + delta.y,
                    entity.getZ() + delta.z
            );
        }

        float physicsYaw = ship.getShipPhysicsYaw();
        float deltaYaw = Mth.wrapDegrees(physicsYaw - state.shipYaw);

        if (Math.abs(deltaYaw) > 1.0E-5F) {
            entity.setYRot(Mth.wrapDegrees(entity.getYRot() + deltaYaw));

            if (entity instanceof LivingEntity living) {
                living.yHeadRot = Mth.wrapDegrees(living.yHeadRot + deltaYaw);
                living.yBodyRot = Mth.wrapDegrees(living.yBodyRot + deltaYaw);
            }
        }

        state.worldAnchor = newAnchor;
        state.shipYaw = physicsYaw;
    }
}
