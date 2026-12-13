package imaginaerum_ships.mixin.level;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipServerParticles;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Базовые (пустые) реализации Level.addParticle выполняются только там, где их не переопределили,
 * то есть на ServerLevel. ClientLevel переопределяет их и сюда не попадает.
 */
@Mixin(Level.class)
public abstract class LevelParticleMixin {

    @Inject(method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V",
            at = @At("HEAD"), require = 0)
    private void imaginaerum$addParticle(ParticleOptions options, double x, double y, double z,
                                         double xd, double yd, double zd, CallbackInfo ci) {
        ShipServerParticles.relay((Level) (Object) this, options, x, y, z, xd, yd, zd);
    }

    @Inject(method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;ZDDDDDD)V",
            at = @At("HEAD"), require = 0)
    private void imaginaerum$addParticleForced(ParticleOptions options, boolean force, double x, double y, double z,
                                               double xd, double yd, double zd, CallbackInfo ci) {
        ShipServerParticles.relay((Level) (Object) this, options, x, y, z, xd, yd, zd);
    }

    @Inject(method = "addAlwaysVisibleParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V",
            at = @At("HEAD"), require = 0)
    private void imaginaerum$addAlwaysVisibleParticle(ParticleOptions options, double x, double y, double z,
                                                      double xd, double yd, double zd, CallbackInfo ci) {
        ShipServerParticles.relay((Level) (Object) this, options, x, y, z, xd, yd, zd);
    }

    @Inject(method = "addAlwaysVisibleParticle(Lnet/minecraft/core/particles/ParticleOptions;ZDDDDDD)V",
            at = @At("HEAD"), require = 0)
    private void imaginaerum$addAlwaysVisibleParticleForced(ParticleOptions options, boolean force,
                                                            double x, double y, double z,
                                                            double xd, double yd, double zd, CallbackInfo ci) {
        ShipServerParticles.relay((Level) (Object) this, options, x, y, z, xd, yd, zd);
    }
}