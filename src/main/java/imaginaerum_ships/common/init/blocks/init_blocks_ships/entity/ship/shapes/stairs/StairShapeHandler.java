package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.stairs;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.ShipShapeHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;

/**
 * Форма ступенек (прямая, внутренний и внешний угол).
 * Логика повторяет ванильный StairBlock.getStairsShape, но читает соседей из корабля.
 */
public final class StairShapeHandler implements ShipShapeHandler {

    public static final StairShapeHandler INSTANCE = new StairShapeHandler();

    private StairShapeHandler() {}

    @Override
    public boolean matches(BlockState state) {
        return isStairs(state);
    }

    @Override
    public BlockState update(BlockState state, BlockGetter level, BlockPos pos, Direction from) {
        return state.setValue(StairBlock.SHAPE, getStairsShape(state, level, pos));
    }

    private static boolean isStairs(BlockState state) {
        return state.getBlock() instanceof StairBlock;
    }

    private static StairsShape getStairsShape(BlockState state, BlockGetter level, BlockPos pos) {
        Direction facing = state.getValue(StairBlock.FACING);
        Half half = state.getValue(StairBlock.HALF);

        // Ступенька спереди, повёрнутая поперёк -> внешний угол.
        BlockState front = level.getBlockState(pos.relative(facing));

        if (isStairs(front) && half == front.getValue(StairBlock.HALF)) {
            Direction frontFacing = front.getValue(StairBlock.FACING);

            if (frontFacing.getAxis() != facing.getAxis()
                    && canTakeShape(state, level, pos, frontFacing.getOpposite())) {
                return frontFacing == facing.getCounterClockWise()
                        ? StairsShape.OUTER_LEFT
                        : StairsShape.OUTER_RIGHT;
            }
        }

        // Ступенька сзади, повёрнутая поперёк -> внутренний угол.
        BlockState back = level.getBlockState(pos.relative(facing.getOpposite()));

        if (isStairs(back) && half == back.getValue(StairBlock.HALF)) {
            Direction backFacing = back.getValue(StairBlock.FACING);

            if (backFacing.getAxis() != facing.getAxis()
                    && canTakeShape(state, level, pos, backFacing)) {
                return backFacing == facing.getCounterClockWise()
                        ? StairsShape.INNER_LEFT
                        : StairsShape.INNER_RIGHT;
            }
        }

        return StairsShape.STRAIGHT;
    }

    private static boolean canTakeShape(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        BlockState neighbour = level.getBlockState(pos.relative(face));

        return !isStairs(neighbour)
                || neighbour.getValue(StairBlock.FACING) != state.getValue(StairBlock.FACING)
                || neighbour.getValue(StairBlock.HALF) != state.getValue(StairBlock.HALF);
    }
}