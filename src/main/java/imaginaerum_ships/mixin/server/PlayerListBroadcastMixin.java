package imaginaerum_ships.mixin.server;

import com.mojang.logging.LogUtils;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Единая воронка, через которую ваниль рассылает всё, что привязано к позиции:
 * Level.levelEvent (снятие/нанесение воска, костная мука, компостер, ломание...),
 * blockEvent (крышка сундука, нота, колокол) и звуки.
 * Игроки выбираются по расстоянию до позиции, а блок корабля лежит в plot'е очень далеко от них.
 *
 * Если позиция в plot'е корабля, расстояние считается от реальной позиции блока в мире.
 * Пакет остаётся с plot-координатами: клиент сам переводит их в мир (LevelRendererMixin).
 *
 * Параметр except игнорируется: ваниль исключает инициатора, потому что его клиент якобы уже
 * показал эффект сам. Для блоков корабля клиент этого не делает, поэтому инициатор должен получить пакет.
 *
 * Отладка: запуск с -Dimaginaerum.ships.debug=true пишет в лог каждую перехваченную рассылку.
 */
@Mixin(PlayerList.class)
public abstract class PlayerListBroadcastMixin {

    @Inject(
            method = "broadcast(Lnet/minecraft/world/entity/player/Player;DDDDLnet/minecraft/resources/ResourceKey;Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$projectBroadcast(
            @Nullable Player except,
            double x, double y, double z,
            double radius,
            ResourceKey<Level> dimension,
            Packet<?> packet,
            CallbackInfo ci
    ) {
        PlayerList self = (PlayerList) (Object) this;


        ServerLevel level = self.getServer().getLevel(dimension);
        if (level == null) {
            return;
        }

        ShipEntity ship = ShipRegistry.findByPlotPos(level, x, z);


        if (ship == null) return;

        Vec3 world = ship.plotToWorld(new Vec3(x, y, z));
        double radiusSqr = radius * radius;
        int sent = 0;

        for (ServerPlayer player : self.getPlayers()) {
            if (player.level().dimension() != dimension) continue;

            if (player.distanceToSqr(world) < radiusSqr) {
                player.connection.send(packet);
                sent++;
            }
        }


        ci.cancel();
    }
}