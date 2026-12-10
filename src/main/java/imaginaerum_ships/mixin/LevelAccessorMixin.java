package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.ticks.TickPriority;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelAccessor.class)
public interface LevelAccessorMixin {
    @Inject(
            method = "scheduleTick(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;ILnet/minecraft/world/ticks/TickPriority;)V",
            at = @At("HEAD"),
            require = 0
    )
    private void imaginaerum$logScheduleTick(BlockPos pos, Block block, int delay, TickPriority priority, CallbackInfo ci) {
        if (ShipPlotManager.inRegion(pos.getX() >> 4, pos.getZ() >> 4)) {
            System.out.println("[ShipPlot] scheduleTick at " + pos + " block=" + block + " delay=" + delay);
        }
    }
}