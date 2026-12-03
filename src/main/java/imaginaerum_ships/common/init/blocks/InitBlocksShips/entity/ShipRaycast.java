package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

public final class ShipRaycast {
    public record ShipHit(ShipEntity ship, BlockPos pos, Direction face, Vec3 location) {}

    public static ShipHit cast(Level level, Player player) {
        double reach = player.blockInteractionRange();
        Vec3 from = player.getEyePosition();
        Vec3 to = from.add(player.getViewVector(1.0F).scale(reach));
        AABB search = new AABB(from, to).inflate(ShipEntity.MAX_SIZE);

        ShipHit best = null;
        double bestDist = Double.MAX_VALUE;
        for (ShipEntity ship : level.getEntitiesOfClass(ShipEntity.class, search)) {
            Vec3 origin = ship.position();
            Vec3 lf = from.subtract(origin), lt = to.subtract(origin);   // в системе координат корабля
            for (Map.Entry<BlockPos, BlockState> e : ship.getBlocks().entrySet()) {
                VoxelShape shape = e.getValue().getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                if (shape.isEmpty()) continue;
                BlockHitResult r = shape.clip(lf, lt, e.getKey());
                if (r == null) continue;
                double d = r.getLocation().distanceToSqr(lf);
                if (d < bestDist) {
                    bestDist = d;
                    best = new ShipHit(ship, e.getKey(), r.getDirection(), r.getLocation().add(origin));
                }
            }
        }
        return best;
    }
}