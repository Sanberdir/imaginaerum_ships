
package imaginaerum_ships.mixin.client;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {

    @Unique
    private boolean imaginaerum$redirectingShipSound;

    @Inject(
            method = "playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$redirectShipLocalSound(
            double x,
            double y,
            double z,
            SoundEvent sound,
            SoundSource source,
            float volume,
            float pitch,
            boolean distanceDelay,
            CallbackInfo ci
    ) {
        if (imaginaerum$redirectingShipSound) {
            return;
        }

        ClientLevel level = (ClientLevel) (Object) this;

        Vec3 worldPos = ShipPlotManager.plotToWorld(level, x, y, z);

        if (worldPos == null) {
            return;
        }

        // Отменяем воспроизведение на удалённых координатах plot.
        ci.cancel();

        // Повторно вызываем оригинальный метод,
        // но уже с мировыми координатами корабля.
        imaginaerum$redirectingShipSound = true;

        try {
            level.playLocalSound(
                    worldPos.x,
                    worldPos.y,
                    worldPos.z,
                    sound,
                    source,
                    volume,
                    pitch,
                    distanceDelay
            );
        } finally {
            imaginaerum$redirectingShipSound = false;
        }
    }
}
