package imaginaerum_ships.mixin.entity;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.effects.ShipEntityBlockEffects;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityInsideShipBlocksMixin {

    @Shadow
    private Level level;

    @Shadow
    protected abstract void onInsideBlock(BlockState state);

    @Inject(
            method = "checkInsideBlocks",
            at = @At("TAIL")
    )
    private void imaginaerum$checkShipBlocks(CallbackInfo ci) {

        Entity entity = (Entity) (Object) this;

        ShipEntityBlockEffects.checkInsideBlocks(
                entity,
                this.level,
                this::onInsideBlock
        );
    }
}