package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopeCollisionManager;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityRopeClimbMixin {

    /**
     * Делаем вертикальный канат пригодным для лазания.
     */
    @Inject(
            method = "onClimbable",
            at = @At("RETURN"),
            cancellable = true
    )
    private void imaginaerum$onRopeClimbable(
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (cir.getReturnValue()) {
            return;
        }

        LivingEntity entity =
                (LivingEntity) (Object) this;

        if (RopeCollisionManager.isOnVerticalRope(entity)) {
            cir.setReturnValue(true);
        }
    }

    /**
     * Управление подъёмом и спуском по канату.
     */
    @Inject(
            method = "travel",
            at = @At("HEAD")
    )
    private void imaginaerum$climbVerticalRope(
            Vec3 travelVector,
            CallbackInfo ci
    ) {
        LivingEntity entity =
                (LivingEntity) (Object) this;

        if (!RopeCollisionManager.isOnVerticalRope(entity)) {
            return;
        }

        Vec3 motion = entity.getDeltaMovement();

        double verticalSpeed;

        if (entity.isShiftKeyDown()
                || travelVector.z < -0.01) {

            // Спуск.
            verticalSpeed = -0.12;

        } else if (travelVector.z > 0.01) {

            // Подъём.
            verticalSpeed = 0.12;

        } else {

            // Удержание на канате.
            verticalSpeed = 0.0;
        }

        entity.setDeltaMovement(
                motion.x,
                verticalSpeed,
                motion.z
        );

        entity.resetFallDistance();
    }
}