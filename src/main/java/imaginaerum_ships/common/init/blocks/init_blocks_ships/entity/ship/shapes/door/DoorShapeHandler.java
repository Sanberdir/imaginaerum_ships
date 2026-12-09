package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.door;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.ShipShapeHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

public final class DoorShapeHandler implements ShipShapeHandler {

    public static final DoorShapeHandler INSTANCE = new DoorShapeHandler();

    private DoorShapeHandler() {}

    @Override
    public boolean matches(BlockState state) {
        return state.getBlock() instanceof DoorBlock;
    }

    @Override
    public void onPlaced(ShipEntity ship, BlockPos pos, BlockState state) {
        if (state.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) return;

        BlockPos abovePos = pos.above();
        BlockState above = ship.getShipBlockState(abovePos);

        // Верх уже есть (открытие двери, повторная синхронизация на клиенте).
        if (above.is(state.getBlock()) && above.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
            return;
        }

        if (above.isAir()) {
            ship.setShipBlock(abovePos, state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        } else {
            // Над дверью занято — как ванильный getStateForPlacement, дверь не ставится.
            ship.setShipBlock(pos, Blocks.AIR.defaultBlockState());
        }
    }

    @Override
    public BlockState update(BlockState state, BlockGetter level, BlockPos pos, Direction from) {
        // null — изменилась сама дверь, горизонтальные соседи двери не интересуют.
        if (from == null || from.getAxis() != Direction.Axis.Y) return state;

        DoubleBlockHalf half = state.getValue(DoorBlock.HALF);

        // Нижняя половина смотрит вверх, верхняя — вниз (как в ванильном updateShape).
        if ((half == DoubleBlockHalf.LOWER) != (from == Direction.UP)) return state;

        BlockState other = level.getBlockState(pos.relative(from));

        if (!other.is(state.getBlock()) || other.getValue(DoorBlock.HALF) == half) {
            return Blocks.AIR.defaultBlockState();
        }

        return state
                .setValue(DoorBlock.FACING, other.getValue(DoorBlock.FACING))
                .setValue(DoorBlock.OPEN, other.getValue(DoorBlock.OPEN))
                .setValue(DoorBlock.HINGE, other.getValue(DoorBlock.HINGE))
                .setValue(DoorBlock.POWERED, other.getValue(DoorBlock.POWERED));
    }
}