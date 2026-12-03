package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ShipCollision {

    /** Один куб (или форма блока) на каждый блок корабля. Локальные координаты. */
    public static List<AABB> boxes(Map<BlockPos, BlockState> blocks) {
        List<AABB> out = new ArrayList<>();

        for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
            BlockPos pos = e.getKey();
            VoxelShape shape = e.getValue().getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (shape.isEmpty()) continue;
            if (isBuried(blocks, pos)) continue;   // до этого блока не добраться, коллизия не нужна

            for (AABB b : shape.toAabbs()) {
                out.add(b.move(pos));
            }
        }
        return out;
    }

    /** Блок со всех шести сторон закрыт полными блоками. Его куб никто не заденет. */
    private static boolean isBuried(Map<BlockPos, BlockState> blocks, BlockPos pos) {
        for (Direction d : Direction.values()) {
            BlockState n = blocks.get(pos.relative(d));
            if (n == null || !n.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
                return false;
            }
        }
        return true;
    }
}