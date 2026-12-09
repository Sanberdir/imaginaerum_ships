package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.door.DoorShapeHandler;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.fence.FenceShapeHandler;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.fence_gate.FenceGateShapeHandler;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.stairs.StairShapeHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Пересчёт формы и связей блоков корабля, зависящих от соседей.
 *
 * Блоки корабля лежат в Map, а не в мире, поэтому ванильный updateShape
 * (он требует LevelAccessor) здесь не вызывается. Вместо этого для каждого типа
 * блоков есть свой {@link ShipShapeHandler}.
 *
 * Расчёт детерминирован, поэтому одинаково выполняется на сервере и на клиенте
 * (из ShipEntity.setShipBlock) — отдельные пакеты синхронизации не нужны.
 */
public final class ShipBlockShapes {

    /** Порядок важен: берётся первый подходящий обработчик. */
    private static final List<ShipShapeHandler> HANDLERS = List.of(
            StairShapeHandler.INSTANCE,
            FenceShapeHandler.INSTANCE,
            FenceGateShapeHandler.INSTANCE,
            DoorShapeHandler.INSTANCE
    );

    private ShipBlockShapes() {}

    /**
     * Вызывается после изменения блока в localPos (установка, поломка, замена).
     * Как ванильный updateNeighbourShapes — по всем 6 соседям (двери зависят
     * от вертикальных). Каскада нет, кроме удаления второй половины двери.
     */
    public static void updateAround(ShipEntity ship, BlockPos localPos) {
        BlockGetter level = new ShipBlockGetter(ship);

        // 1. Сам блок: достройка (верх двери) и форма.
        ShipShapeHandler selfHandler = findHandler(level.getBlockState(localPos));

        if (selfHandler != null) {
            selfHandler.onPlaced(ship, localPos, level.getBlockState(localPos));
            refresh(ship, level, localPos, null);
        }

        // 2. Соседи.
        for (Direction direction : Direction.values()) {
            refresh(ship, level, localPos.relative(direction), direction.getOpposite());
        }
    }

    private static ShipShapeHandler findHandler(BlockState state) {
        if (state.isAir()) return null;

        for (ShipShapeHandler handler : HANDLERS) {
            if (handler.matches(state)) return handler;
        }

        return null;
    }

    private static void refresh(ShipEntity ship, BlockGetter level, BlockPos pos, Direction from) {
        BlockState state = level.getBlockState(pos);
        ShipShapeHandler handler = findHandler(state);

        if (handler == null) return;

        BlockState updated = handler.update(state, level, pos, from);

        if (updated == state) return;

        if (updated.isAir()) {
            ship.setShipBlock(pos, updated);
        } else {
            ship.replaceShipBlockState(pos, updated);
        }
    }
}