package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ShipCollision;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Player.class)
public abstract class ShipPlayerCanFallMixin {

    @Redirect(
            method = "canFallAtLeast",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"
            )
    )
    private boolean imaginaerum$checkShipCollision(
            Level level,
            Entity entity,
            AABB box
    ) {
        boolean vanilla = level.noCollision(entity, box);

        if (!vanilla) {
            return false;
        }

        return !ShipCollision.intersectsShipCollision(entity, box);
    }
}