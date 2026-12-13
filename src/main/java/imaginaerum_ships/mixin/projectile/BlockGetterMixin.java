package imaginaerum_ships.mixin.projectile;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.projectile.ShipProjectileRaycast;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockGetter.class)
public interface BlockGetterMixin {

    @Inject(
            method = "clip",
            at = @At("RETURN"),
            cancellable = true
    )
    default void imaginaerum$clipAgainstShips(
            ClipContext context,
            CallbackInfoReturnable<BlockHitResult> cir
    ) {

        if (!((Object) this instanceof Level level)) {
            return;
        }

        BlockHitResult vanillaHit = cir.getReturnValue();

        ShipProjectileRaycast.ShipHit shipResult =
                ShipProjectileRaycast.clipShips(level, context);

        if (shipResult == null) {
            return;
        }

        double shipDistance = context.getFrom()
                .distanceToSqr(shipResult.worldLocation());

        double vanillaDistance = context.getFrom()
                .distanceToSqr(vanillaHit.getLocation());

        if (vanillaHit.getType() == HitResult.Type.MISS
                || shipDistance < vanillaDistance) {

            cir.setReturnValue(shipResult.hit());
        }
    }
}