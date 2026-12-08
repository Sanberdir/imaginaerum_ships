package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship.breaking;

import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship.ShipBlockUpdatePayload;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship.ShipEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ShipBreaking {

    private static final Map<UUID, MiningSession> MINING =
            new HashMap<>();

    private static final long HEARTBEAT_TIMEOUT = 10L;

    private ShipBreaking() {}

    /**
     * Получение команды от клиента.
     */

    public static void handle(
            ServerPlayer player,
            ShipBreakPayload payload
    ) {
        if (!payload.active()) {
            stop(player);
            return;
        }

        if (!canMine(player)) {
            stop(player);
            return;
        }

        Entity entity = player.serverLevel().getEntity(payload.shipId());

        if (!(entity instanceof ShipEntity ship)) {
            stop(player);
            return;
        }

        ShipPicker.Hit hit = ShipPicker.pick(
                player,
                player.blockInteractionRange()
        );

        if (hit == null) {
            System.out.println("[SHIP MINING TICK STOP] hit null");
            stop(player);
            return;
        }

        if (hit.ship() != ship) {
            System.out.println("[SHIP MINING TICK STOP] wrong ship");
            stop(player);
            return;
        }

        if (!hit.pos().equals(payload.pos())) {
            System.out.println(
                    "[SHIP MINING HANDLE STOP] position mismatch: " +
                            "server=" + hit.pos() +
                            " client=" + payload.pos()
            );
            stop(player);
            return;
        }
        System.out.println(
                "[SHIP MINING HANDLE OK] ship=" + ship.getId() +
                        " pos=" + payload.pos() +
                        " state=" + ship.getShipBlockState(payload.pos())
        );
        BlockState state = ship.getShipBlockState(payload.pos());
        System.out.println(
                "[SHIP MINING SERVER RECEIVE] shipId=" + payload.shipId() +
                        " pos=" + payload.pos() +
                        " active=" + payload.active()
        );
        if (state.isAir()) {
            stop(player);
            return;
        }

        if (state.getDestroySpeed(
                new ShipBlockGetter(ship),
                payload.pos()
        ) < 0.0F) {
            stop(player);
            return;
        }

        // Креатив: мгновенное разрушение без прогресса.
        if (player.isCreative()) {
            destroyBlock(player, ship, payload.pos());
            return;
        }

        // Выживание: обычная система накопления прогресса.
        UUID uuid = player.getUUID();

        MiningSession session = MINING.get(uuid);

        if (session == null
                || session.shipId != ship.getId()
                || !session.pos.equals(payload.pos())) {

            // Сбрасываем трещины предыдущего блока.
            if (session != null) {
                stop(player);
            }

            session = new MiningSession(
                    ship.getId(),
                    payload.pos()
            );

            MINING.put(uuid, session);
        }

        session.lastHeartbeat = player.serverLevel().getGameTime();
    }


    /**
     * Серверный тик добычи.
     */

    public static void tick(ServerPlayer player) {
        MiningSession session = MINING.get(player.getUUID());

        System.out.println(
                "[SHIP MINING TICK ENTER] player=" +
                        player.getName().getString() +
                        " session=" + (session != null)
        );

        if (session == null) {
            return;
        }

        long gameTime = player.serverLevel().getGameTime();

        if (gameTime - session.lastHeartbeat > HEARTBEAT_TIMEOUT) {
            System.out.println("[SHIP MINING TICK STOP] heartbeat timeout");
            stop(player);
            return;
        }

        if (!canMine(player)) {
            System.out.println("[SHIP MINING TICK STOP] cannot mine");
            stop(player);
            return;
        }
        Entity entity = player.serverLevel().getEntity(session.shipId);

        if (!(entity instanceof ShipEntity ship) || ship.isRemoved()) {
            System.out.println("[SHIP MINING TICK STOP] ship missing");
            stop(player);
            return;
        }

        // Проверяем, что игрок всё ещё смотрит на тот же блок корабля.
        ShipPicker.Hit hit = ShipPicker.pick(
                player,
                player.blockInteractionRange()
        );

        if (hit == null) {
            System.out.println("[SHIP MINING TICK STOP] hit is null");
            stop(player);
            return;
        }

        if (hit.ship() != ship) {
            System.out.println(
                    "[SHIP MINING TICK STOP] wrong ship: expected=" +
                            ship.getId() + " actual=" + hit.ship().getId()
            );
            stop(player);
            return;
        }

        if (!hit.pos().equals(session.pos)) {
            System.out.println(
                    "[SHIP MINING TICK STOP] position mismatch: " +
                            "picked=" + hit.pos() +
                            " session=" + session.pos
            );
            stop(player);
            return;
        }
        BlockState state = ship.getShipBlockState(session.pos);

        if (state.isAir()) {
            stop(player);
            return;
        }

        // Звук ударов по блоку во время добычи.
        session.soundTicks++;

        if (session.soundTicks >= 4) {
            session.soundTicks = 0;

            var sound = state.getSoundType();

            Vec3 soundPoint = ship.localToWorld(
                    Vec3.atCenterOf(session.pos)
            );

            BlockPos soundPos = BlockPos.containing(soundPoint);

            player.serverLevel().playSound(
                    null,
                    soundPos,
                    sound.getHitSound(),
                    SoundSource.BLOCKS,
                    (sound.getVolume() + 1.0F) / 8.0F,
                    sound.getPitch() * 0.5F
            );
        }

        // Прогресс разрушения за один тик.
        float progress = ShipMining.getDestroyProgress(
                player,
                ship,
                session.pos
        );

        if (!Float.isFinite(progress) || progress <= 0.0F) {
            stop(player);
            return;
        }

        session.progress += progress;
        System.out.println(
                "[SHIP MINING TICK] player=" + player.getName().getString() +
                        " pos=" + session.pos +
                        " progress=" + progress
        );
        // Завершаем разрушение до отправки последней стадии трещин.
        if (session.progress >= 1.0F) {
            System.out.println(
                    "[SHIP MINING DESTROY] ship=" + ship.getId() +
                            " pos=" + session.pos
            );
            destroyBlock(player, ship, session.pos);
            stop(player);
            return;
        }

        // Стадия трещин: 0–9.
        int stage = Math.min(
                9,
                (int) (session.progress * 10.0F)
        );

        // Отправляем обновление только при изменении стадии.
        if (stage != session.lastStage) {
            session.lastStage = stage;

            PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                    ship,
                    new ShipMiningProgressPayload(
                            ship.getId(),
                            session.pos,
                            stage
                    )
            );
        }
    }



    private static void destroyBlock(
            ServerPlayer player,
            ShipEntity ship,
            BlockPos localPos
    ) {
        ServerLevel level = player.serverLevel();

        BlockState state = ship.getShipBlockState(localPos);

        if (state.isAir() || !canMine(player)) {
            return;
        }

        // Локальные координаты корабля -> мировые.
        Vec3 worldPoint = ship.localToWorld(
                Vec3.atCenterOf(localPos)
        );

        BlockPos worldPos = BlockPos.containing(worldPoint);

        boolean creative = player.isCreative();

        GameType gameType = creative
                ? GameType.CREATIVE
                : GameType.SURVIVAL;

        // Событие NeoForge с правильным игровым режимом.
        var breakEvent = CommonHooks.fireBlockBreak(
                level,
                gameType,
                player,
                worldPos,
                state
        );

        if (breakEvent.isCanceled()) {
            return;
        }

        ItemStack tool = player.getMainHandItem();

        // В креативе не выдаём дроп.
        boolean canHarvest = !creative
                && ShipMining.canHarvest(player, ship, localPos);

        int experience = canHarvest
                ? state.getExpDrop(
                level,
                worldPos,
                null,
                player,
                tool
        )
                : 0;

        // Удаляем блок из структуры корабля.
        ship.setShipBlock(
                localPos,
                Blocks.AIR.defaultBlockState()
        );
// Звук разрушения виртуального блока корабля.
        var sound = state.getSoundType();

        level.playSound(
                null,
                worldPos,
                sound.getBreakSound(),
                SoundSource.BLOCKS,
                (sound.getVolume() + 1.0F) / 2.0F,
                sound.getPitch() * 0.8F
        );
        // Обработка разрушения блока.
        state.getBlock().destroy(
                level,
                worldPos,
                state
        );

        // Дроп только в выживании.
        if (canHarvest) {
            state.getBlock().playerDestroy(
                    level,
                    player,
                    worldPos,
                    state,
                    null,
                    tool
            );
        }

        // Износ инструмента только в выживании.
        if (!creative && !tool.isEmpty()) {
            tool.mineBlock(
                    level,
                    state,
                    worldPos,
                    player
            );
        }

        // Опыт.
        if (experience > 0) {
            state.getBlock().popExperience(
                    level,
                    worldPos,
                    experience
            );
        }

        // Частицы разрушения.
        level.levelEvent(
                2001,
                worldPos,
                Block.getId(state)
        );

        // Удаляем корабль, если больше нет блоков.
        if (ship.getBlockCount() <= 0) {
            ship.discard();
            return;
        }

        // Синхронизируем изменение со всеми клиентами.
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                ship,
                new ShipBlockUpdatePayload(
                        ship.getId(),
                        localPos,
                        Blocks.AIR.defaultBlockState()
                )
        );
    }


    private static boolean canMine(Player player) {
        return player.isAlive()
                && !player.isSpectator()
                && player.getAbilities().mayBuild;
    }

    public static void stop(ServerPlayer player) {
        System.out.println(
                "[SHIP MINING STOP CALLED] player=" +
                        player.getName().getString()
        );

        MiningSession session = MINING.remove(player.getUUID());

        if (session == null || session.lastStage < 0) {
            return;
        }

        Entity entity = player.serverLevel().getEntity(
                session.shipId
        );

        if (entity instanceof ShipEntity ship) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                    ship,
                    new ShipMiningProgressPayload(
                            ship.getId(),
                            session.pos,
                            -1
                    )
            );
        }
    }
    private static class MiningSession {
        private int lastStage = -1;
        private final int shipId;
        private final BlockPos pos;
        private int soundTicks;
        private float progress;
        private long lastHeartbeat;

        private MiningSession(int shipId, BlockPos pos) {
            this.shipId = shipId;
            this.pos = pos.immutable();
        }
    }
}