package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.VibrationParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gameevent.BlockPositionSource;
import net.minecraft.world.level.gameevent.PositionSource;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(ServerLevel.class)
public abstract class ServerLevelParticleMixin {

    @Inject(
            method = "sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I",
            at = @At("HEAD"),
            cancellable = true
    )
    private <T extends ParticleOptions> void ships$redirectVibrationParticle(
            T type, double x, double y, double z, int count,
            double dx, double dy, double dz, double speed,
            CallbackInfoReturnable<Integer> cir
    ) {
        if (!(type instanceof VibrationParticleOption vibration)) return;

        ServerLevel self = (ServerLevel) (Object) this;

        ShipPlot plot = ShipPlotManager.findPlot(self, x, z);
        if (plot == null) return;

        ShipEntity ship = plot.getShip();
        if (ship == null || ship.isRemoved()) return;

        Vec3 worldOrigin = ship.plotToWorld(new Vec3(x, y, z));

        PositionSource destination = vibration.getDestination();
        Optional<Vec3> plotTarget = destination.getPosition(self);
        if (plotTarget.isPresent()) {
            Vec3 worldTarget = ship.plotToWorld(plotTarget.get());
            destination = new BlockPositionSource(BlockPos.containing(worldTarget));
        }

        VibrationParticleOption worldOption =
                new VibrationParticleOption(destination, vibration.getArrivalInTicks());

        cir.setReturnValue(self.sendParticles(
                worldOption,
                worldOrigin.x, worldOrigin.y, worldOrigin.z,
                count, dx, dy, dz, speed
        ));
    }
}