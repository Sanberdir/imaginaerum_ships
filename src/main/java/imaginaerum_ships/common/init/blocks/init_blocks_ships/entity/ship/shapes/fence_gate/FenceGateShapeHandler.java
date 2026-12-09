package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.fence_gate;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.ShipShapeHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

public final class FenceGateShapeHandler implements ShipShapeHandler {

    public static final FenceGateShapeHandler INSTANCE = new FenceGateShapeHandler();

    private FenceGateShapeHandler() {}

    @Override
    public boolean matches(BlockState state) {
        return state.getBlock() instanceof FenceGateBlock;
    }

    /**
     * Обновляет форму калитки в зависимости от соседей.
     * Аналог ванильного getStateForNeighborUpdate, который меняет свойство IN_WALL.
     */
    @Override
    public BlockState update(BlockState state, BlockGetter level, BlockPos pos, Direction from) {
        if (from == null) return state; // изменилась сама калитка, соседи не важны

        // Нас интересуют только соседи, которые могут быть стенами (по горизонтали)
        if (from.getAxis() == Direction.Axis.Y) return state;

        Direction facing = state.getValue(FenceGateBlock.FACING);
        // Стена может влиять на калитку, если она находится сбоку от неё
        if (from.getAxis() != facing.getClockWise().getAxis()) return state;

        BlockState neighbor = level.getBlockState(pos.relative(from));
        boolean isWall = neighbor.getBlock() instanceof net.minecraft.world.level.block.WallBlock;

        boolean currentInWall = state.getValue(FenceGateBlock.IN_WALL);
        if (currentInWall == isWall) return state;

        return state.setValue(FenceGateBlock.IN_WALL, isWall);
    }

    /**
     * Обрабатывает взаимодействие (ПКМ) для открытия/закрытия калитки.
     * Вызывается из ShipEntity.interact().
     */
    public InteractionResult onUse(ShipEntity ship, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockState state = ship.getShipBlockState(pos);
        if (!(state.getBlock() instanceof FenceGateBlock)) {
            return InteractionResult.PASS;
        }

        // Проверяем, может ли игрок взаимодействовать (например, не крадётся)
        if (player != null && player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }

        // Переключаем состояние OPEN
        BlockState newState = state.cycle(FenceGateBlock.OPEN);

        // Воспроизводим звук открытия/закрытия
        boolean isOpening = newState.getValue(FenceGateBlock.OPEN);
        var sound = isOpening ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE;
        float pitch = player != null ? player.level().random.nextFloat() * 0.1F + 0.9F : 1.0F;
        ship.level().playSound(null, ship.blockPosition(), sound, SoundSource.BLOCKS, 1.0F, pitch);

        // Применяем новое состояние (это вызовет updateAround и синхронизацию)
        ship.replaceShipBlockState(pos, newState);

        // Возвращаем успех, чтобы отменить дальнейшую обработку
        return InteractionResult.sidedSuccess(ship.level().isClientSide);
    }
}