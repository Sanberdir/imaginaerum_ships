package imaginaerum_ships.mixin.level;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.particle.ShipParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * ServerLevel.sendParticles проверяет «игрок в 32 блоках» по позиции частицы. Для блока корабля это
 * plot-координаты, поэтому пакет не получал никто. Расстояние считаем от реальной позиции в мире.
 * Сам пакет остаётся с plot-координатами: клиент переводит их в мир (LevelRendererMixin).
 *
 * (События и звуки обрабатывает PlayerListBroadcastMixin.)
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelParticleMixin {

    @Inject(method = "sendParticles(Lnet/minecraft/server/level/ServerPlayer;ZDDDLnet/minecraft/network/protocol/Packet;)Z",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void imaginaerum$projectParticles(ServerPlayer player, boolean longDistance,
                                              double x, double y, double z, Packet<?> packet,
                                              CallbackInfoReturnable<Boolean> cir) {
        ServerLevel self = (ServerLevel) (Object) this;

        ShipEntity ship = ShipRegistry.findByPlotPos(self, x, z);
        if (ship == null) return;

        Vec3 world = ship.plotToWorld(new Vec3(x, y, z));
        boolean near = player.level() == self
                && player.blockPosition().closerToCenterThan(world, longDistance ? 512.0 : 32.0);

        if (near) player.connection.send(packet);
        cir.setReturnValue(near);
    }
}