
package imaginaerum_ships.mixin.server;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {

    @Inject(
            method = "levelEvent(Lnet/minecraft/world/entity/player/Player;ILnet/minecraft/core/BlockPos;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$redirectShipCopperParticles(
            @Nullable Player player,
            int type,
            BlockPos pos,
            int data,
            CallbackInfo ci
    ) {
        // Только события меди.
        if (type != 3003 && type != 3004 && type != 3005) {
            return;
        }

        ServerLevel level = (ServerLevel) (Object) this;

        // Исходная мировая позиция события.
        Vec3 worldCenter = Vec3.atCenterOf(pos);

        for (ShipEntity ship : ShipRegistry.ships(level)) {
            if (ship.getPlot() == null) {
                continue;
            }

            // Сначала проверяем мировые границы корабля.
            AABB worldBounds = ship.getWorldShipBounds();

            if (!worldBounds.contains(worldCenter)) {
                continue;
            }

            // Переводим мировую позицию в локальную позицию корабля.
            BlockPos localPos = BlockPos.containing(
                    ship.worldToLocal(worldCenter)
            );

            // Защита от ложного совпадения с пустой частью AABB.
            if (ship.getShipBlockState(localPos).isAir()) {
                continue;
            }

            // Получаем координаты того же блока в plot.
            BlockPos plotPos = ship.toPlotPos(localPos);
            // Отправляем стандартное ванильное событие,
            // но уже с plot-координатами.
            level.getServer().getPlayerList().broadcast(
                    player,
                    plotPos.getX(),
                    plotPos.getY(),
                    plotPos.getZ(),
                    64.0,
                    level.dimension(),
                    new ClientboundLevelEventPacket(
                            type,
                            plotPos,
                            data,
                            false
                    )
            );

            // Оригинальное событие с мировыми координатами
            // отправлять нельзя — иначе оно будет продублировано.
            ci.cancel();
            return;
        }
    }
}
