package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ShipCollision;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class ShipLocalPlayerCarryMixin {

    @Inject(method = "tick", at = @At("HEAD"))
    private void imaginaerum$carryOnShip(CallbackInfo ci) {
        ShipCollision.carryPlayerOnTick((Entity) (Object) this);
    }
}