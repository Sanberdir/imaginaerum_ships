
package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship.breaking;

import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship.ShipEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ShipPicker {

    // Максимальное расстояние от луча до позиции сущности корабля.
    private static final double SEARCH_RADIUS = 128.0;

    public record Hit(
            ShipEntity ship,
            BlockPos pos,
            Direction face,
            Vec3 localHit,
            Vec3 worldHit,
            double distSq
    ) {}

    private ShipPicker() {}

    public static Hit pick(Player player, double reach) {

        if (reach <= 0.0) {
            return null;
        }

        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(
                player.getViewVector(1.0F).scale(reach)
        );

        // Область, пересекаемая лучом.
        AABB rayBounds = new AABB(eye, end).inflate(0.25);

        // Расширенная область для поиска сущностей кораблей.
        AABB searchArea = rayBounds.inflate(SEARCH_RADIUS);

        Hit best = null;

        for (ShipEntity ship :
                player.level().getEntitiesOfClass(
                        ShipEntity.class,
                        searchArea
                )) {

            if (ship.isRemoved()) {
                continue;
            }

            // Проверяем реальные границы корабля,
            // а не маленькую AABB самой сущности.
            AABB shipBounds = ship.getWorldShipBounds();

            if (!shipBounds.inflate(0.001).intersects(rayBounds)) {
                continue;
            }

            // Переводим луч игрока в локальные координаты корабля.
            Vec3 localEye = ship.worldToLocal(eye);
            Vec3 localEnd = ship.worldToLocal(end);

            BlockHitResult result = new ShipBlockGetter(ship).clip(
                    new ClipContext(
                            localEye,
                            localEnd,
                            ClipContext.Block.OUTLINE,
                            ClipContext.Fluid.NONE,
                            player
                    )
            );
            System.out.println(
                    "[SHIP PICK RESULT] " +
                            "ship=" + ship.getId() +
                            " block=" + result.getBlockPos() +
                            " localHit=" + result.getLocation()
            );
            System.out.println(
                    "[SHIP PICK TRACE] " +
                            "ship=" + ship.getId() +
                            " playerPos=" + player.position() +
                            " eye=" + eye +
                            " view=" + player.getViewVector(1.0F) +
                            " playerYaw=" + player.getYRot() +
                            " playerPitch=" + player.getXRot() +
                            " shipPos=" + ship.position() +
                            " shipYaw=" + ship.getShipYaw() +
                            " pivot=" + ship.getPivot() +
                            " localEye=" + localEye +
                            " localEnd=" + localEnd
            );
            if (result.getType() != HitResult.Type.BLOCK) {
                continue;
            }

            // Возвращаем точку попадания в мировые координаты.
            Vec3 worldHit = ship.localToWorld(
                    result.getLocation()
            );

            double distanceSq = eye.distanceToSqr(worldHit);

            if (distanceSq > reach * reach + 0.001) {
                continue;
            }

            if (best == null || distanceSq < best.distSq()) {
                best = new Hit(
                        ship,
                        result.getBlockPos(),
                        result.getDirection(),
                        result.getLocation(),
                        worldHit,
                        distanceSq
                );
            }
        }

        return best;
    }
}
