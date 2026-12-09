package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.fence;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.ShipShapeHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Соединение заборов с соседями (другие заборы, калитки, цельные грани блоков).
 * Логика повторяет ванильный FenceBlock.updateShape: используется публичный
 * FenceBlock.connectsTo, соседи читаются из корабля.
 */
public final class FenceShapeHandler implements ShipShapeHandler {

    public static final FenceShapeHandler INSTANCE = new FenceShapeHandler();

    private static final Direction[] HORIZONTAL = {
            Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };

    private FenceShapeHandler() {}

    @Override
    public boolean matches(BlockState state) {
        return state.getBlock() instanceof FenceBlock;
    }

    @Override
    public BlockState update(BlockState state, BlockGetter level, BlockPos pos, Direction from) {
        FenceBlock fence = (FenceBlock) state.getBlock();
        BlockState result = state;

        for (Direction direction : HORIZONTAL) {
            BlockPos neighbourPos = pos.relative(direction);
            BlockState neighbour = level.getBlockState(neighbourPos);

            // Грань соседа, обращённая к забору, должна быть цельной.
            boolean sturdy = neighbour.isFaceSturdy(level, neighbourPos, direction.getOpposite());

            result = result.setValue(
                    property(direction),
                    fence.connectsTo(neighbour, sturdy, direction.getOpposite())
            );
        }

        return result;
    }

    private static BooleanProperty property(Direction direction) {
        return switch (direction) {
            case NORTH -> FenceBlock.NORTH;
            case EAST -> FenceBlock.EAST;
            case SOUTH -> FenceBlock.SOUTH;
            default -> FenceBlock.WEST;
        };
    }
}