package imaginaerum_ships.common.init.blocks.init_blocks_ships.area_ships;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

public final class ShipyardArea {
    public static final int WIDTH = 13, HEIGHT = 7, DEPTH = 7;

    public static AABB getBox(BlockPos pos, Direction facing) {
        Direction back = facing.getOpposite();   // сзади от лицевой стороны
        Direction right = back.getClockWise();

        int leftSide = (WIDTH - 1) / 2;          // 13 -> 6
        int rightSide = WIDTH - 1 - leftSide;    // 13 -> 6

        // глубина 1..DEPTH за блоком, блок по центру по ширине
        BlockPos a = pos.relative(back, 1).relative(right.getOpposite(), leftSide);
        BlockPos b = pos.relative(back, DEPTH).relative(right, rightSide);

        return new AABB(
                Math.min(a.getX(), b.getX()), pos.getY(), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()) + 1, pos.getY() + HEIGHT, Math.max(a.getZ(), b.getZ()) + 1);
    }
}