
package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ShipCollision;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class ShipEntityMovementMixin {

    @Shadow
    protected abstract Vec3 collide(Vec3 movement);

    @Inject(
            method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At("HEAD")
    )
    private void imaginaerum$beforeShipMove(
            MoverType moverType,
            Vec3 movement,
            CallbackInfo ci
    ) {
        ShipCollision.beforeMove((Entity) (Object) this);
    }

    @Redirect(
            method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"
            )
    )
    private Vec3 imaginaerum$collideWithShips(
            Entity entity,
            Vec3 movement
    ) {
        Vec3 shipMotion = ShipCollision.collide(entity, movement);

        // После корабельной коллизии запускаем настоящую
        // ванильную коллизию с обычными блоками мира.
        return this.collide(shipMotion);
    }

    @Inject(
            method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At("TAIL")
    )
    private void imaginaerum$afterShipMove(
            MoverType moverType,
            Vec3 movement,
            CallbackInfo ci
    ) {
        ShipCollision.afterMove((Entity) (Object) this);
    }
}
