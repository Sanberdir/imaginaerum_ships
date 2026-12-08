package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ShipEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ShipPicker {
    private static final double SEARCH_RADIUS = 32.0;

    /** pos/face/localHit — в локальных координатах корабля, worldHit — в мире. */
    public record Hit(ShipEntity ship, BlockPos pos, Direction face,
                      Vec3 localHit, Vec3 worldHit, double distSq) {}

    private ShipPicker() {}

    public static Hit pick(Player player, double reach) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(reach));
        AABB area = new AABB(eye, end).inflate(SEARCH_RADIUS);

        Hit best = null;
        for (ShipEntity ship : player.level().getEntitiesOfClass(ShipEntity.class, area)) {
            BlockHitResult r = new ShipBlockGetter(ship).clip(new ClipContext(
                    ship.worldToLocal(eye), ship.worldToLocal(end),
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

            if (r.getType() != HitResult.Type.BLOCK) continue;

            Vec3 world = ship.localToWorld(r.getLocation());
            double d = eye.distanceToSqr(world);
            if (best == null || d < best.distSq()) {
                best = new Hit(ship, r.getBlockPos(), r.getDirection(), r.getLocation(), world, d);
            }
        }
        return best;
    }
}