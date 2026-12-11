package imaginaerum_ships.mixin.fluid;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FlowingFluid.class)
public abstract class FlowingFluidShipMixin {

    @Inject(method = "canSpreadTo", at = @At("HEAD"), cancellable = true)
    private void ship$limit(BlockGetter getter, BlockPos from, BlockState fromState, Direction dir,
                            BlockPos to, BlockState toState, FluidState toFluid, Fluid fluid,
                            CallbackInfoReturnable<Boolean> cir) {
        if (!(getter instanceof Level level)) return;
        if (!ShipPlotManager.inRegion(to.getX() >> 4, to.getZ() >> 4)) return;

        ShipPlot plot = ShipPlotManager.findPlot(level, to.getX(), to.getZ());
        if (plot == null) { cir.setReturnValue(false); return; }

        ShipEntity ship = plot.getShip();
        BlockPos l = plot.toLocal(to);
        BlockPos min = ship.getMinBlock();
        BlockPos max = ship.getMaxBlock();

        if (l.getX() < min.getX() || l.getX() > max.getX()
                || l.getY() < min.getY() || l.getY() > max.getY()
                || l.getZ() < min.getZ() || l.getZ() > max.getZ()) {
            cir.setReturnValue(false);
        }
    }
}