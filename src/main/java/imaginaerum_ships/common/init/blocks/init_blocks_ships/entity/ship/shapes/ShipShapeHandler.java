package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Обработчик блоков, форма или связи которых зависят от соседей
 * (ступеньки, заборы, двери, ...).
 *
 * Аналог ванильного Block.updateShape, но работает с блоками корабля,
 * а не с миром. Чтобы добавить новый тип блоков, достаточно написать
 * реализацию и зарегистрировать её в {@link ShipBlockShapes}.
 */
public interface ShipShapeHandler {

    /** Относится ли этот блок к данному обработчику. */
    boolean matches(BlockState state);

    /**
     * Возвращает состояние блока, подогнанное под соседей.
     * Если ничего не изменилось — должен вернуть тот же state.
     * Если блок должен исчезнуть (как ванильный updateShape, вернувший воздух) — AIR.
     *
     * @param level блоки корабля в локальных координатах
     * @param pos   локальная позиция блока
     * @param from  направление от этого блока на изменившегося соседа
     *              (как direction в ванильном updateShape);
     *              null — изменился сам этот блок
     */
    BlockState update(BlockState state, BlockGetter level, BlockPos pos, Direction from);

    /**
     * Вызывается после установки или замены этого блока в корабле.
     * Здесь достраивается вторая половина (верх двери). Должен быть идемпотентным:
     * вызывается и при открытии двери, и на клиенте при получении пакета.
     */
    default void onPlaced(ShipEntity ship, BlockPos pos, BlockState state) {}
}
