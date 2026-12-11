package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerShipReachMixin {

    @Inject(method = "canInteractWithBlock", at = @At("HEAD"), cancellable = true)
    private void ship$reach(BlockPos pos, double distance, CallbackInfoReturnable<Boolean> cir) {
        // Быстрый выход для обычного мира.
        if (!ShipPlotManager.inRegion(pos.getX() >> 4, pos.getZ() >> 4)) return;

        Player self = (Player) (Object) this;

        Vec3 world = ShipPlotManager.plotToWorld(
                self.level(), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        if (world == null) return;

        double range = self.blockInteractionRange() + distance;
        cir.setReturnValue(self.getEyePosition().distanceToSqr(world) < range * range);
    }
}