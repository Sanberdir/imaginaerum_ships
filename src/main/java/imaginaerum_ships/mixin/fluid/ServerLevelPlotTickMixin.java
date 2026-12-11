package imaginaerum_ships.mixin.fluid;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ServerLevelPlotTickMixin {

    @Inject(method = "isPositionTickingWithEntitiesLoaded", at = @At("HEAD"), cancellable = true)
    private void ship$tickPlots(long chunkPos, CallbackInfoReturnable<Boolean> cir) {
        int cx = net.minecraft.world.level.ChunkPos.getX(chunkPos);
        int cz = net.minecraft.world.level.ChunkPos.getZ(chunkPos);
        if (!ShipPlotManager.inRegion(cx, cz)) return;

        ServerLevel level = (ServerLevel) (Object) this;
        if (ShipPlotManager.get(level).plotAtChunk(cx, cz) != null) {
            cir.setReturnValue(true);
        }
    }
}
