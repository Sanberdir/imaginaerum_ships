package imaginaerum_ships.mixin.client;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.particle.ShipParticles;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Все Level.addParticle(...) приходят сюда. Если точка лежит в plot'е корабля (блок вызвал
 * addParticle в своих plot-координатах), переносим частицу в мир и спавним уже там.
 * Без этого ваниль отбрасывает её по дистанции до камеры (далеко от игрока).
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {

    @Shadow
    public abstract void addParticle(ParticleOptions options, boolean force, boolean decreased,
                                     double x, double y, double z,
                                     double xd, double yd, double zd);

    @Inject(
            method = "addParticle(Lnet/minecraft/core/particles/ParticleOptions;ZZDDDDDD)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$moveShipParticle(
            ParticleOptions options,
            boolean force,
            boolean decreased,
            double x,
            double y,
            double z,
            double xd,
            double yd,
            double zd,
            CallbackInfo ci
    ) {
        ShipEntity ship = ShipParticles.findShip(x, z);
        if (ship == null) return;
        if (options.getType() == ParticleTypes.WAX_ON
                || options.getType() == ParticleTypes.WAX_OFF
                || options.getType() == ParticleTypes.SCRAPE) {


        }
        Vec3 pos = ship.plotToWorld(new Vec3(x, y, z));

        Vec3 vel = options.getType() == ParticleTypes.NOTE
                ? new Vec3(xd, yd, zd)
                : ShipParticles.rotate(ship, xd, yd, zd);

        ci.cancel();

        this.addParticle(
                options,
                force,
                decreased,
                pos.x, pos.y, pos.z,
                vel.x, vel.y, vel.z
        );
    }
}