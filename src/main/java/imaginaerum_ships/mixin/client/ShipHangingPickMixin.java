package imaginaerum_ships.mixin.client;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging.ShipHangingPicking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class ShipHangingPickMixin {

    @Inject(method = "pick", at = @At("TAIL"))
    private void imaginaerum$pickShipHanging(float partialTick, CallbackInfo ci) {
        ShipHangingPicking.pick(Minecraft.getInstance(), partialTick);
    }
}
