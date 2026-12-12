package imaginaerum_ships.mixin.level;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.world.level.chunk.ChunkSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkSource.class)
public abstract class ChunkSourceMixin {
    @Inject(method = "hasChunk(II)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void imaginaerum$hasPlotChunk(int chunkX, int chunkZ, CallbackInfoReturnable<Boolean> cir) {
        if (ShipPlotManager.inRegion(chunkX, chunkZ)) {
            cir.setReturnValue(true);
        }
    }
}