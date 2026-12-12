package imaginaerum_ships.mixin.fluid;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.fluid.ShipFluids;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityShipEyeFluidMixin {

    @Inject(method = "isEyeInFluid", at = @At("HEAD"), cancellable = true)
    private void ship$isEyeInFluid(TagKey<Fluid> tag, CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (self instanceof ShipEntity) return;

        Vec3 eye = self.getEyePosition();
        double y = eye.y - 0.11111111;
        AABB probe = new AABB(
                eye.x - 0.001, y, eye.z - 0.001,
                eye.x + 0.001, y + 0.001, eye.z + 0.001);

        if (ShipFluids.depthInShips(self.level(), probe, tag) >= 0.0) {
            cir.setReturnValue(true);
        }
    }
}