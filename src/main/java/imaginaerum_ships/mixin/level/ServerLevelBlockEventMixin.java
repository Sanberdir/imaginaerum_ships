package imaginaerum_ships.mixin.level;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ServerLevelBlockEventMixin {

    @Inject(method = "doBlockEvent", at = @At("RETURN"))
    private void ship$forwardBlockEvent(BlockEventData event, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue()) return;

        var pos = event.pos();
        if (!ShipPlotManager.inRegion(pos.getX() >> 4, pos.getZ() >> 4)) return;

        ServerLevel level = (ServerLevel) (Object) this;

        ShipPlot plot = ShipPlotManager.findPlot(level, pos.getX(), pos.getZ());
        if (plot == null) return;

        ShipEntity ship = plot.getShip();
        if (ship.isRemoved()) return;

        Vec3 world = ship.plotToWorld(Vec3.atCenterOf(pos));

        ClientboundBlockEventPacket packet = new ClientboundBlockEventPacket(
                pos, event.block(), event.paramA(), event.paramB());

        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(world) < 64.0 * 64.0) {
                player.connection.send(packet);
            }
        }
    }
}