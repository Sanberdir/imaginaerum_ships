package imaginaerum_ships.mixin.entity;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision.ShipCollisionSupport;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @Inject(
            method = "onClimbable",
            at = @At("RETURN"),
            cancellable = true
    )
    private void imaginaerum$checkShipClimbable(
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (cir.getReturnValue()) return;

        if (ShipCollisionSupport.isOnClimbableShip((LivingEntity) (Object) this)) {
            cir.setReturnValue(true);
        }
    }
}