
package imaginaerum_ships.mixin.server;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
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
            method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$redirectShipSounds(
            @Nullable Player player,
            double x,
            double y,
            double z,
            Holder<SoundEvent> sound,
            SoundSource source,
            float volume,
            float pitch,
            long seed,
            CallbackInfo ci
    ) {
        ServerLevel level = (ServerLevel) (Object) this;

        int chunkX = net.minecraft.util.Mth.floor(x) >> 4;
        int chunkZ = net.minecraft.util.Mth.floor(z) >> 4;

        if (!ShipPlotManager.inRegion(chunkX, chunkZ)) {
            return;
        }

        String soundId = sound.unwrapKey()
                .map(key -> key.location().toString())
                .orElse("unknown");

        System.out.println("[SHIP SOUND] Called: " + soundId
                + " at " + x + " " + y + " " + z);

        Vec3 worldPos = ShipPlotManager.plotToWorld(level, x, y, z);

        if (worldPos == null) {
            System.out.println("[SHIP SOUND] ERROR: plotToWorld returned null!");
            return;
        }

        System.out.println("[SHIP SOUND] Redirected to: " + worldPos);

        level.getServer().getPlayerList().broadcast(
                player,
                worldPos.x,
                worldPos.y,
                worldPos.z,
                volume > 1.0F ? 16.0 * volume : 16.0,
                level.dimension(),
                new ClientboundSoundPacket(
                        sound,
                        source,
                        worldPos.x,
                        worldPos.y,
                        worldPos.z,
                        volume,
                        pitch,
                        seed
                )
        );

        ci.cancel();
    }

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
