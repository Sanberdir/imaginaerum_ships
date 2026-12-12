package imaginaerum_ships.mixin.fluid;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.fluid.ShipFluids;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class CameraShipFogMixin {

    @Inject(method = "getFluidInCamera", at = @At("RETURN"), cancellable = true)
    private void ship$shipFluidFog(CallbackInfoReturnable<FogType> cir) {
        if (cir.getReturnValue() != FogType.NONE) return;

        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        Camera self = (Camera) (Object) this;
        Vec3 eye = self.getPosition();

        AABB probe = new AABB(
                eye.x - 0.001, eye.y, eye.z - 0.001,
                eye.x + 0.001, eye.y + 0.001, eye.z + 0.001);

        if (ShipFluids.depthInShips(level, probe, FluidTags.WATER) >= 0.0) {
            cir.setReturnValue(FogType.WATER);
        } else if (ShipFluids.depthInShips(level, probe, FluidTags.LAVA) >= 0.0) {
            cir.setReturnValue(FogType.LAVA);
        }
    }
}