package imaginaerum_ships.mixin.level;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.LevelChunkTicks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * LevelChunk.createTicker является private, а нам нужно создавать ticker
 * для Block Entity внутри ShipPlotChunk, чтобы добавить его в Level.blockEntityTickers.
 */
@Mixin(LevelChunk.class)
public interface LevelChunkInvoker {

    @Invoker("createTicker")
    <T extends BlockEntity> TickingBlockEntity imaginaerum$createTicker(T blockEntity, BlockEntityTicker<T> ticker);
    @Accessor("blockTicks")
    LevelChunkTicks<Block> imaginaerum$getBlockTicksInternal();

    @Accessor("fluidTicks")
    LevelChunkTicks<Fluid> imaginaerum$getFluidTicksInternal();
}