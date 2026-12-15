package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Обработка приседания у края палубы (vanilla-style edge back-off). */
public final class ShipCollisionEdgeHandler {

    private static final double STEP = 0.05;

    private ShipCollisionEdgeHandler() {}

    public static Vec3 maybeBackOffFromEdge(
            Player player,
            Vec3 movement,
            MoverType moverType
    ) {
        if (!player.isShiftKeyDown()) return null;
        if (player.getAbilities().flying) return null;
        if (movement.y > 0.0) return null;

        if (moverType != MoverType.SELF && moverType != MoverType.PLAYER) {
            return null;
        }

        ShipCollisionState.TrackingState state = ShipCollisionState.get(player);
        ShipEntity ship = ShipCollisionState.getShip(player, state);
        if (ship == null) return null;

        float maxUpStep = player.maxUpStep();
        AABB bounds = player.getBoundingBox();

        if (wouldSlideOff(player, ship, bounds, 0.0, 0.0, maxUpStep)) {
            return null;
        }

        Vec3 localMovement = ShipCollisionGeometry.worldVectorToLocal(ship, movement);
        double xMovement = localMovement.x;
        double zMovement = localMovement.z;

        double signedStepX = Math.signum(xMovement) * STEP;
        double signedStepZ = Math.signum(zMovement) * STEP;

        int guard = 0;
        while (xMovement != 0.0
                && wouldSlideOff(player, ship, bounds, xMovement, 0.0, maxUpStep)
                && guard++ < 128) {
            if (Math.abs(xMovement) <= STEP) {
                xMovement = 0.0;
                break;
            }
            xMovement -= signedStepX;
        }

        guard = 0;
        while (zMovement != 0.0
                && wouldSlideOff(player, ship, bounds, 0.0, zMovement, maxUpStep)
                && guard++ < 128) {
            if (Math.abs(zMovement) <= STEP) {
                zMovement = 0.0;
                break;
            }
            zMovement -= signedStepZ;
        }

        guard = 0;
        while (xMovement != 0.0
                && zMovement != 0.0
                && wouldSlideOff(player, ship, bounds, xMovement, zMovement, maxUpStep)
                && guard++ < 128) {
            if (Math.abs(xMovement) <= STEP) {
                xMovement = 0.0;
            } else {
                xMovement -= signedStepX;
            }

            if (Math.abs(zMovement) <= STEP) {
                zMovement = 0.0;
            } else {
                zMovement -= signedStepZ;
            }
        }

        return ShipCollisionGeometry.localVectorToWorld(
                ship,
                new Vec3(xMovement, movement.y, zMovement)
        );
    }

    private static boolean wouldSlideOff(
            Player player,
            ShipEntity ship,
            AABB bounds,
            double localXMovement,
            double localZMovement,
            float fallDistance
    ) {
        Vec3 worldMovement = ShipCollisionGeometry.localVectorToWorld(
                ship,
                new Vec3(localXMovement, 0.0, localZMovement)
        );

        AABB boundsToCheck = new AABB(
                bounds.minX + worldMovement.x,
                bounds.minY - fallDistance - 1.0E-5,
                bounds.minZ + worldMovement.z,
                bounds.maxX + worldMovement.x,
                bounds.minY,
                bounds.maxZ + worldMovement.z
        );

        return !ShipCollisionPushOut.intersectsShipCollision(player, boundsToCheck);
    }
}
