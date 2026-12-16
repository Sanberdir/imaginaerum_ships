package imaginaerum_ships.mixin.entity.sleep;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.respawn.ShipRespawnSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;
import java.util.UUID;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerShipSleepMixin extends Entity {

    public ServerPlayerShipSleepMixin(EntityType<?> entityType, Level level) {
        super(entityType, level);
    }
    @Shadow
    @Nullable
    private BlockPos respawnPosition;

    @Shadow
    private ResourceKey<Level> respawnDimension;

    @Shadow
    private float respawnAngle;

    @Shadow
    private boolean respawnForced;

    @Shadow
    public abstract ServerLevel serverLevel();

    @Unique
    @Nullable
    private UUID imaginaerum$respawnPoint;
    @Shadow
    private static Optional<ServerPlayer.RespawnPosAngle> findRespawnAndUseSpawnBlock(
            ServerLevel level,
            BlockPos pos,
            float spawnAngle,
            boolean forced,
            boolean alive
    ) {
        return Optional.empty();
    }

    @Inject(
            method = "setRespawnPosition",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$setShipRespawn(
            ResourceKey<Level> dimension,
            @Nullable BlockPos bedPos,
            float angle,
            boolean forced,
            boolean sendMessage,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci
    ) {
        UUID playerId = getUUID();

        // Единое хранилище в Overworld.
        ShipRespawnSavedData data = ShipRespawnSavedData.get(serverLevel());

        // Удаляем предыдущую привязку игрока.
        data.remove(playerId);

        // Сброс точки оставляем ванильному Minecraft.
        if (bedPos == null) {
            return;
        }

        // Важно: используем именно измерение переданной точки.
        ServerPlayer player = (ServerPlayer) (Object) this;
        ServerLevel targetLevel = player.server.getLevel(dimension);

        if (targetLevel == null) {
            return;
        }

        ShipPlot plot = ShipPlotManager.findPlot(
                targetLevel,
                bedPos.getX(),
                bedPos.getZ()
        );

        if (plot == null) {
            return;
        }

        ShipEntity ship = plot.getShip();

        if (ship == null
                || ship.isRemoved()
                || ship.getPlot() != plot) {
            return;
        }

        BlockPos localBedPos = plot.toLocal(bedPos);

        if (!plot.canHold(localBedPos)
                || !ship.getShipBlockState(localBedPos).is(BlockTags.BEDS)) {
            return;
        }

        // Ключ — постоянный UUID игрока.
        data.put(
                playerId,
                ship.getUUID(),
                localBedPos.immutable()
        );

        boolean samePosition =
                bedPos.equals(respawnPosition)
                        && dimension.equals(respawnDimension);

        respawnPosition = bedPos.immutable();
        respawnDimension = dimension;
        respawnAngle = angle;
        respawnForced = forced;

        if (sendMessage && !samePosition) {
            player.sendSystemMessage(
                    Component.translatable("block.minecraft.set_spawn")
            );
        }

        ci.cancel();
    }
    @Inject(
            method = "addAdditionalSaveData",
            at = @At("TAIL")
    )
    private void imaginaerum$saveRespawnPoint(
            CompoundTag tag,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci
    ) {
        if (imaginaerum$respawnPoint != null) {
            tag.putUUID("ImaginaerumRespawnPoint", imaginaerum$respawnPoint);
        }
    }
    @Inject(
            method = "readAdditionalSaveData",
            at = @At("TAIL")
    )
    private void imaginaerum$loadRespawnPoint(
            CompoundTag tag,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci
    ) {
        if (tag.hasUUID("ImaginaerumRespawnPoint")) {
            imaginaerum$respawnPoint =
                    tag.getUUID("ImaginaerumRespawnPoint");
        }
    }
    @Inject(
            method = "copyRespawnPosition",
            at = @At("TAIL")
    )
    private void imaginaerum$copyRespawnPoint(
            ServerPlayer oldPlayer,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci
    ) {
        ServerPlayerShipSleepMixin oldMixin =
                (ServerPlayerShipSleepMixin) (Object) oldPlayer;

        imaginaerum$respawnPoint = oldMixin.imaginaerum$respawnPoint;
    }
    @Inject(
            method = "isReachableBedBlock",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$checkShipBedDistance(
            BlockPos bedPos,
            CallbackInfoReturnable<Boolean> cir
    ) {
        ShipPlot plot = ShipPlotManager.findPlot(
                level(),
                bedPos.getX(),
                bedPos.getZ()
        );

        if (plot == null) return;

        ShipEntity ship = plot.getShip();

        if (ship.isRemoved()) return;

        Vec3 playerPlotPosition = ship.worldToPlot(position());
        Vec3 bedPlotPosition = Vec3.atBottomCenterOf(bedPos);

        boolean reachable =
                Math.abs(playerPlotPosition.x - bedPlotPosition.x) <= 3.0
                        && Math.abs(playerPlotPosition.y - bedPlotPosition.y) <= 2.0
                        && Math.abs(playerPlotPosition.z - bedPlotPosition.z) <= 3.0;

        cir.setReturnValue(reachable);
    }

    /**
     * Ваниль сначала вычисляет точку возрождения относительно кровати
     * в plot. После этого переводим результат в мировой мир.
     *
     * Саму проверку наличия кровати и безопасной точки
     * оставляем ванильному методу.
     */
    @Redirect(
            method = "findRespawnPositionAndUseSpawnBlock",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerPlayer;findRespawnAndUseSpawnBlock(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;FZZ)Ljava/util/Optional;"
            ),
            require = 1
    )
    private Optional<ServerPlayer.RespawnPosAngle> imaginaerum$transformShipRespawn(
            ServerLevel level,
            BlockPos respawnPos,
            float spawnAngle,
            boolean forced,
            boolean alive
    ) {
        if (imaginaerum$respawnPoint != null) {
            ShipRespawnSavedData data = ShipRespawnSavedData.get(level);

            ShipRespawnSavedData.RespawnPoint point =
                    data.get(imaginaerum$respawnPoint);

            if (point != null) {
                ShipEntity ship = ShipRegistry.findByUUID(
                        level,
                        point.shipId()
                );

                if (ship != null && !ship.isRemoved()) {
                    ShipPlot plot = ship.getPlot();

                    if (plot != null) {
                        // Получаем актуальную позицию кровати:
                        // корабль мог повернуться или переместиться.
                        BlockPos currentBedPos =
                                plot.toPlot(point.localBedPos());

                        Optional<ServerPlayer.RespawnPosAngle> result =
                                findRespawnAndUseSpawnBlock(
                                        level,
                                        currentBedPos,
                                        spawnAngle,
                                        forced,
                                        alive
                                );

                        if (result.isPresent()) {
                            return result.map(spawn -> {
                                Vec3 worldPosition =
                                        ship.plotToWorld(spawn.position());

                                float worldYaw = Mth.wrapDegrees(
                                        spawn.yaw() + ship.getShipPhysicsYaw()
                                );

                                return new ServerPlayer.RespawnPosAngle(
                                        worldPosition,
                                        worldYaw
                                );
                            });
                        }

                        // Кровать больше не подходит для возрождения.
                        data.remove(imaginaerum$respawnPoint);
                        imaginaerum$respawnPoint = null;
                    }
                }
            }
        }

        // Обычное ванильное возрождение.
        return findRespawnAndUseSpawnBlock(
                level,
                respawnPos,
                spawnAngle,
                forced,
                alive
        );
    }
}