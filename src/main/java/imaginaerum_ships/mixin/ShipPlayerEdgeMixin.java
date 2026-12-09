
package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ShipCollision;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class ShipPlayerEdgeMixin {

    @Inject(
            method = "maybeBackOffFromEdge",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$backOffFromShipEdge(
            Vec3 movement,
            MoverType moverType,
            CallbackInfoReturnable<Vec3> cir
    ) {
        Player player = (Player) (Object) this;

        Vec3 adjusted = ShipCollision.maybeBackOffFromEdge(
                player,
                movement,
                moverType
        );

        if (adjusted != null) {
            cir.setReturnValue(adjusted);
        }
    }
}
