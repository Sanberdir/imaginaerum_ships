package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotHolder;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.ticks.TickPriority;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Единственная «глубокая» правка: чанки региона plot'ов берутся из ShipPlotManager,
 * а не из ChunkSource. Через Level.getChunk проходят getBlockState, setBlock,
 * getBlockEntity и т.д., поэтому ванильный код работает с блоками корабля как обычно —
 * и на сервере, и на клиенте.
 */
@Mixin(Level.class)
public abstract class LevelMixin implements ShipPlotHolder {

    @Unique
    private ShipPlotManager imaginaerum$shipPlots;

    @Override
    public ShipPlotManager imaginaerum$getShipPlots() {
        if (imaginaerum$shipPlots == null) {
            imaginaerum$shipPlots = new ShipPlotManager((Level) (Object) this);
        }

        return imaginaerum$shipPlots;
    }

    @Inject(
            method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$getPlotChunk(int chunkX, int chunkZ, ChunkStatus status, boolean require,
                                          CallbackInfoReturnable<ChunkAccess> cir) {
        if (!ShipPlotManager.inRegion(chunkX, chunkZ)) return;

        cir.setReturnValue(imaginaerum$getShipPlots().getChunkInRegion(chunkX, chunkZ));
    }

    @Inject(method = "isLoaded(Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
    private void imaginaerum$isPlotLoaded(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (ShipPlotManager.inRegion(
                SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ()))) {
            cir.setReturnValue(true);
        }
    }
    /** Level.tickBlockEntities тикает block entity только в «тикающих» позициях. */
    @Inject(method = "shouldTickBlocksAt(Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void imaginaerum$tickPlotBlocks(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (ShipPlotManager.inRegion(pos.getX() >> 4, pos.getZ() >> 4)) cir.setReturnValue(true);
    }
}