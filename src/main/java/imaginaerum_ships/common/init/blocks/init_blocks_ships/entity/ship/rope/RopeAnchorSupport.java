package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.MastBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.PulleyBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class RopeAnchorSupport {

    private RopeAnchorSupport() {
    }

    /**
     * Все блоки, к которым разрешено крепить канат.
     */
    public static boolean isAnchor(BlockState state) {
        if (state == null) {
            return false;
        }

        return state.getBlock() instanceof KxentBlock
                || state.getBlock() instanceof MastBlock
                || state.getBlock() instanceof PulleyBlock;
    }

    /**
     * Смещение точки крепления относительно центра блока.
     * Для PulleyBlock точка крепления находится со стороны,
     * противоположной FACING, на расстоянии 3.5/16 блока.
     */
    public static Vec3 getPulleyOffset(BlockState state) {
        if (state == null || !(state.getBlock() instanceof PulleyBlock)) {
            return Vec3.ZERO;
        }

        Direction facing = state.getValue(PulleyBlock.FACING);

        return new Vec3(
                -facing.getStepX(),
                -facing.getStepY(),
                -facing.getStepZ()
        ).scale(3.5 / 16.0);
    }

    /**
     * Позиция точки крепления в координатах блока.
     * Работает как для обычного мира, так и для локальных координат корабля.
     */
    public static Vec3 getAnchorPosition(BlockPos pos, BlockState state) {
        return Vec3.atCenterOf(pos).add(getPulleyOffset(state));
    }
}