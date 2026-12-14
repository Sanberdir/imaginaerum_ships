
package imaginaerum_ships.mixin.client;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.sound.ShipSoundInstanceDelegate;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.sound.SoundInstanceDelegated;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {

    @ModifyVariable(
            method = "play",
            at = @At("HEAD"),
            argsOnly = true
    )
    private SoundInstance imaginaerum$wrapShipSound(
            SoundInstance instance
    ) {
        ClientLevel level = Minecraft.getInstance().level;

        if (level == null) {
            return instance;
        }

        if (ShipPlotManager.findPlot(
                level,
                instance.getX(),
                instance.getZ()
        ) == null) {
            return instance;
        }

        return new ShipSoundInstanceDelegate(instance, level);
    }

    @ModifyVariable(
            method = "stop(Lnet/minecraft/client/resources/sounds/SoundInstance;)V",
            at = @At("HEAD"),
            argsOnly = true
    )
    private SoundInstance imaginaerum$unwrapShipSound(
            SoundInstance instance
    ) {
        if (instance instanceof SoundInstanceDelegated delegated) {
            ShipSoundInstanceDelegate delegate = delegated.getDelegate();

            if (delegate != null) {
                return delegate;
            }
        }

        return instance;
    }
}
