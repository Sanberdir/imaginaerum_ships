package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import imaginaerum_ships.mixin.LevelChunkInvoker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.ScheduledTick;
import org.jetbrains.annotations.Nullable;

/**
 * Настоящий LevelChunk, лежащий в plot'е корабля.
 *
 * Любое изменение блока (Level.setBlock, ванильные двери, ступеньки, наш код) проходит
 * через setBlockState — здесь мы сообщаем кораблю, чтобы он обновил индекс, границы,
 * коллизию и разослал изменение клиентам.
 *
 * Дополнительно: после изменения блока проверяем, появился ли Block Entity с тикером,
 * и регистрируем его в Level.blockEntityTickers, иначе время на корабле не идёт.
 */
public final class ShipPlotChunk extends LevelChunk {

    private final ShipPlot plot;
    /** Своя ссылка: LevelChunk.level имеет default-доступ и снаружи пакета не виден. */
    private final Level shipLevel;

    ShipPlotChunk(Level level, ChunkPos pos, ShipPlot plot, LevelChunkSection[] sections) {
        super(level, pos, UpgradeData.EMPTY,
                new LevelChunkTicks<Block>(), new LevelChunkTicks<Fluid>(),
                0L, sections, null, null);
        this.plot = plot;
        this.shipLevel = level;
    }

    @Nullable
    @Override
    public BlockState setBlockState(BlockPos pos, BlockState state, boolean isMoving) {
        BlockState old = super.setBlockState(pos, state, isMoving);

        if (old != null) {
            // onPlace мог заменить блок (лава + вода -> обсидиан),
            // поэтому берём то, что реально лежит в чанке.
            BlockState actual = getBlockState(pos);

            plot.onBlockChanged(pos, actual);
            imaginaerum$registerBlockEntityTicker(pos, actual);
        }

        return old;
    }
    /**
     * Если новый блок имеет Block Entity с тикером, создаём TickingBlockEntity
     * и добавляем в Level.blockEntityTickers (через pendingBlockEntityTickers,
     * если сейчас идёт тик — это безопасно).
     *
     * Ванильный LevelChunk делает это в updateBlockEntityTicker, но у нас
     * чанк не проходит через стандартный путь загрузки/регистрации.
     */
    private void imaginaerum$registerBlockEntityTicker(BlockPos pos, BlockState state) {
        BlockEntity blockEntity = getBlockEntity(pos);
        if (blockEntity == null) return;

        @SuppressWarnings("unchecked")
        BlockEntityTicker<BlockEntity> ticker =
                (BlockEntityTicker<BlockEntity>) state.getTicker(shipLevel, blockEntity.getType());

        if (ticker == null) return;

        TickingBlockEntity ticking = ((LevelChunkInvoker) (Object) this)
                .imaginaerum$createTicker(blockEntity, ticker);

        shipLevel.addBlockEntityTicker(ticking);
    }
}