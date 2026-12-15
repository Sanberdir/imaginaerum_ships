package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipInclusiveLevelEntityGetter;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.LevelEntityGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
public abstract class ClientLevelEntityGetterMixin {

    @Unique
    private LevelEntityGetter<Entity> imaginaerum$shipEntityGetter;

    @Inject(
            method = "getEntities()Lnet/minecraft/world/level/entity/LevelEntityGetter;",
            at = @At("RETURN"),
            cancellable = true
    )
    private void imaginaerum$wrapEntityGetter(
            CallbackInfoReturnable<LevelEntityGetter<Entity>> cir
    ) {
        if (imaginaerum$shipEntityGetter == null) {
            imaginaerum$shipEntityGetter =
                    new ShipInclusiveLevelEntityGetter<>(
                            (Level) (Object) this,
                            cir.getReturnValue()
                    );
        }

        cir.setReturnValue(imaginaerum$shipEntityGetter);
    }
}