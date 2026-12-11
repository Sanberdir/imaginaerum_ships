package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(ContainerOpenersCounter.class)
public abstract class ContainerOpenersCounterMixin {

    @Shadow
    protected abstract boolean isOwnContainer(Player player);

    @Inject(method = "getPlayersWithContainerOpen", at = @At("HEAD"), cancellable = true)
    private void ship$findPlayers(Level level, BlockPos pos,
                                  CallbackInfoReturnable<List<Player>> cir) {
        if (!ShipPlotManager.inRegion(pos.getX() >> 4, pos.getZ() >> 4)) return;

        Vec3 world = ShipPlotManager.plotToWorld(
                level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        if (world == null) return;

        AABB box = new AABB(
                world.x - 5.0, world.y - 5.0, world.z - 5.0,
                world.x + 5.0, world.y + 5.0, world.z + 5.0);

        cir.setReturnValue(level.getEntitiesOfClass(Player.class, box, this::isOwnContainer));
    }
}