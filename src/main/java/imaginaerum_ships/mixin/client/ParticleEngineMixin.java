package imaginaerum_ships.mixin.client;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.particle.ShipParticles;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * destroy/crack создают частицы напрямую (мимо Level.addParticle), поэтому их перехватываем отдельно:
 * если позиция лежит в plot'е корабля, рисуем осколки на самом корабле.
 */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {

    @Inject(method = "destroy", at = @At("HEAD"), cancellable = true)
    private void imaginaerum$shipDestroy(BlockPos pos, BlockState state, CallbackInfo ci) {
        ShipEntity ship = ShipParticles.findShip(pos.getX() + 0.5, pos.getZ() + 0.5);
        if (ship == null) return;

        ShipParticles.spawnDestroy(ship, ship.getPlot().toLocal(pos), state);
        ci.cancel();
    }

    @Inject(method = "crack", at = @At("HEAD"), cancellable = true)
    private void imaginaerum$shipCrack(BlockPos pos, Direction side, CallbackInfo ci) {
        ShipEntity ship = ShipParticles.findShip(pos.getX() + 0.5, pos.getZ() + 0.5);
        if (ship == null) return;

        ShipParticles.spawnCrack(ship, ship.getPlot().toLocal(pos), side);
        ci.cancel();
    }
}