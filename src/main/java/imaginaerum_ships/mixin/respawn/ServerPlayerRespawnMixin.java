
package imaginaerum_ships.mixin.respawn;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.respawn.ShipRespawnExtension;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerRespawnMixin implements ShipRespawnExtension {

    @Unique
    private static final String imaginaerum$RESPAWN_SHIP_TAG =
            "ImaginaerumRespawnShip";

    @Shadow
    @Final
    public MinecraftServer server;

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
    public abstract void sendSystemMessage(Component component);

    @Unique
    @Nullable
    private UUID imaginaerum$respawnShipUuid;

    // ------------------------------------------------------------
    // ACCESSOR
    // ------------------------------------------------------------

    @Override
    public UUID imaginaerum$getRespawnShipUuid() {
        return imaginaerum$respawnShipUuid;
    }

    // ------------------------------------------------------------
    // УСТАНОВКА ТОЧКИ ВОЗРОЖДЕНИЯ
    // ------------------------------------------------------------

    @Inject(
            method = "setRespawnPosition",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$setRespawnPosition(
            ResourceKey<Level> dimension,
            @Nullable BlockPos pos,
            float angle,
            boolean forced,
            boolean sendMessage,
            CallbackInfo ci
    ) {
        // Сброс точки возрождения.
        if (pos == null) {
            imaginaerum$respawnShipUuid = null;
            return;
        }

        ServerLevel targetLevel = server.getLevel(dimension);

        if (targetLevel == null) {
            return;
        }

        boolean samePosition =
                pos.equals(respawnPosition)
                        && dimension.equals(respawnDimension);

        // Ищем Plot по координатам кровати.
        ShipPlot plot = ShipPlotManager.get(targetLevel).plotAtChunk(
                pos.getX() >> 4,
                pos.getZ() >> 4
        );

        // Если это не Plot корабля, оставляем ванильную логику.
        if (plot == null) {
            if (!samePosition) {
                imaginaerum$respawnShipUuid = null;
            }
            return;
        }

        ShipEntity ship = plot.getShip();

        if (ship == null || ship.isRemoved() || ship.getPlot() != plot) {
            if (!samePosition) {
                imaginaerum$respawnShipUuid = null;
            }
            return;
        }

        BlockPos localPos = plot.toLocal(pos);

        if (!plot.canHold(localPos)) {
            if (!samePosition) {
                imaginaerum$respawnShipUuid = null;
            }
            return;
        }

        BlockState state = ship.getShipBlockState(localPos);

        if (!state.is(BlockTags.BEDS)) {
            if (!samePosition) {
                imaginaerum$respawnShipUuid = null;
            }
            return;
        }

        // Сохраняем UUID корабля.
        imaginaerum$respawnShipUuid = ship.getUUID();

        // Сохраняем стандартные данные Minecraft.
        respawnPosition = pos.immutable();
        respawnDimension = dimension;
        respawnAngle = angle;
        respawnForced = forced;

        if (sendMessage && !samePosition) {
            sendSystemMessage(
                    Component.translatable("block.minecraft.set_spawn")
            );
        }

        // Не даём ванильной логике проверять координаты Plot
        // как координаты обычного мира.
        ci.cancel();
    }

    // ------------------------------------------------------------
    // СОХРАНЕНИЕ UUID В NBT
    // ------------------------------------------------------------

    @Inject(
            method = "addAdditionalSaveData",
            at = @At("TAIL")
    )
    private void imaginaerum$saveRespawnShip(
            CompoundTag tag,
            CallbackInfo ci
    ) {
        if (imaginaerum$respawnShipUuid != null) {
            tag.putUUID(
                    imaginaerum$RESPAWN_SHIP_TAG,
                    imaginaerum$respawnShipUuid
            );
        } else {
            tag.remove(imaginaerum$RESPAWN_SHIP_TAG);
        }
    }

    @Inject(
            method = "readAdditionalSaveData",
            at = @At("TAIL")
    )
    private void imaginaerum$loadRespawnShip(
            CompoundTag tag,
            CallbackInfo ci
    ) {
        imaginaerum$respawnShipUuid =
                tag.hasUUID(imaginaerum$RESPAWN_SHIP_TAG)
                        ? tag.getUUID(imaginaerum$RESPAWN_SHIP_TAG)
                        : null;
    }

    // ------------------------------------------------------------
    // ПЕРЕНОС ДАННЫХ ПРИ СМЕРТИ
    // ------------------------------------------------------------

    @Inject(
            method = "copyRespawnPosition",
            at = @At("TAIL")
    )
    private void imaginaerum$copyRespawnShip(
            ServerPlayer oldPlayer,
            CallbackInfo ci
    ) {
        ShipRespawnExtension oldExtension =
                (ShipRespawnExtension) oldPlayer;

        imaginaerum$respawnShipUuid =
                oldExtension.imaginaerum$getRespawnShipUuid();
    }

    // ------------------------------------------------------------
    // ВОЗРОЖДЕНИЕ НА КОРАБЛЕ
    // ------------------------------------------------------------

    @Inject(
            method = "findRespawnPositionAndUseSpawnBlock",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$respawnOnShip(
            boolean alive,
            DimensionTransition.PostDimensionTransition postTransition,
            CallbackInfoReturnable<DimensionTransition> cir
    ) {
        UUID shipUuid = imaginaerum$respawnShipUuid;

        if (shipUuid == null || respawnPosition == null) {
            return;
        }

        ServerLevel level = server.getLevel(respawnDimension);

        if (level == null) {
            return;
        }

        // Ищем корабль через реестр, а не только через Level.getEntity.
        ShipEntity ship = ShipRegistry.findByUUID(level, shipUuid);

        if (ship == null || ship.isRemoved()) {
            // Не удаляем UUID: корабль может временно отсутствовать
            // в доступных сущностях уровня.
            return;
        }

        ShipPlot plot = ship.getPlot();

        if (plot == null || plot.getShip() != ship) {
            return;
        }

        // respawnPosition хранится в координатах Plot.
        BlockPos localBedPos = plot.toLocal(respawnPosition);

        if (!plot.canHold(localBedPos)) {
            imaginaerum$respawnShipUuid = null;
            return;
        }

        BlockState bedState = ship.getShipBlockState(localBedPos);

        // Кровать действительно уничтожена.
        if (!bedState.is(BlockTags.BEDS)) {
            imaginaerum$respawnShipUuid = null;
            return;
        }

        // Локальная позиция над кроватью.
        Vec3 localSpawn = new Vec3(
                localBedPos.getX() + 0.5,
                localBedPos.getY() + 9.0 / 16.0,
                localBedPos.getZ() + 0.5
        );

        // Переводим позицию в мировой мир с учётом поворота корабля.
        Vec3 worldSpawn = ship.localToWorld(localSpawn);

        float worldYaw = Mth.wrapDegrees(
                respawnAngle + ship.getShipYaw()
        );

        DimensionTransition transition = new DimensionTransition(
                level,
                worldSpawn,
                Vec3.ZERO,
                worldYaw,
                0.0F,
                postTransition
        );

        cir.setReturnValue(transition);
    }
}
