package imaginaerum_ships.mixin.level;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotChunk;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ванильная проверка LevelChunk.isTicking (приватная) требует статус чанка BLOCK_TICKING
 * и «загруженные сущности», чего у plot-чанков нет. Block entity корабля должны тикать всегда.
 */
@Mixin(LevelChunk.class)
public abstract class LevelChunkMixin {

    @Inject(method = "isTicking(Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
    private void imaginaerum$plotChunksAlwaysTick(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ShipPlotChunk) {
            cir.setReturnValue(true);
        }
    }
}