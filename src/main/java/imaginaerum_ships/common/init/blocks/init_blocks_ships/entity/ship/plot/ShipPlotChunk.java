package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.LevelChunkTicks;
import org.jetbrains.annotations.Nullable;

public final class ShipPlotChunk extends LevelChunk {

    private final ShipPlot plot;

    /**
     * Последнее игровое время, когда обновлялись BlockEntity.
     * Защищает от повторного тика.
     */

    ShipPlotChunk(
            Level level,
            ChunkPos pos,
            ShipPlot plot,
            LevelChunkSection[] sections
    ) {
        super(
                level,
                pos,
                UpgradeData.EMPTY,
                new LevelChunkTicks<Block>(),
                new LevelChunkTicks<Fluid>(),
                0L,
                sections,
                null,
                null
        );

        this.plot = plot;
    }

    @Nullable
    @Override
    public BlockState setBlockState(
            BlockPos pos,
            BlockState state,
            boolean isMoving
    ) {
        BlockState old = super.setBlockState(pos, state, isMoving);

        if (old != null) {
            BlockState actual = getBlockState(pos);

            plot.onBlockChanged(pos, actual);
        }

        return old;
    }



}