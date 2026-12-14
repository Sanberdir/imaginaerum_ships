package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ShipCollision;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class ShipLivingEntityAnimationMixin {

    @Inject(
            method = "calculateEntityAnimation(Z)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$calculateShipWalkAnimation(
            boolean includeY,
            CallbackInfo ci
    ) {
        LivingEntity entity = (LivingEntity) (Object) this;

        if (!(entity instanceof Player)) {
            return;
        }

        double distance =
                ShipCollision.getShipAnimationDistance(entity);

        // Не стоим на корабле — оставляем ванильную анимацию.
        if (distance < 0.0) {
            return;
        }

        float speed = (float) Math.min(1.0, distance * 4.0);

        entity.walkAnimation.update(speed, 0.4F);

        // Не даём ванильному расчёту повторно учитывать
        // мировое перемещение вместе с кораблём.
        ci.cancel();
    }
}