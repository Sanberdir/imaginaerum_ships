package imaginaerum_ships.mixin.entity;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging.ShipPlotHangingServerRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Перенаправляет звуки рамки/картины с координат plot к реальной позиции корабля. */
@Mixin(Entity.class)
public abstract class HangingEntitySoundMixin {

    @Inject(
            method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$playHangingSoundAtShip(
            SoundEvent sound,
            float volume,
            float pitch,
            CallbackInfo ci
    ) {
        Entity self = (Entity) (Object) this;
        if (!(self instanceof HangingEntity hanging)) return;
        if (!(self.level() instanceof ServerLevel level)) return;
        if (self.isSilent()) return;

        ShipEntity ship = ShipPlotHangingServerRegistry.findShipFor(level, hanging);
        if (ship == null || ship.isRemoved()) return;

        Vec3 world = ship.plotToWorld(self.position());
        level.playSound(
                null,
                world.x,
                world.y,
                world.z,
                sound,
                self.getSoundSource(),
                volume,
                pitch
        );
        ci.cancel();
    }
}
