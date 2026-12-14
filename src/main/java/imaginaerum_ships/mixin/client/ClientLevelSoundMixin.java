
package imaginaerum_ships.mixin.client;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientLevel.class)
public abstract class ClientLevelSoundMixin {

    @Redirect(
            method = "playSound",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/phys/Vec3;distanceToSqr(DDD)D"
            )
    )
    private double imaginaerum$shipSoundDistance(
            Vec3 source,
            double x,
            double y,
            double z
    ) {
        ClientLevel level = Minecraft.getInstance().level;

        if (level != null) {
            Vec3 worldSource = ShipPlotManager.plotToWorld(
                    level,
                    source.x,
                    source.y,
                    source.z
            );

            if (worldSource != null) {
                return worldSource.distanceToSqr(x, y, z);
            }
        }

        return source.distanceToSqr(x, y, z);
    }
}
