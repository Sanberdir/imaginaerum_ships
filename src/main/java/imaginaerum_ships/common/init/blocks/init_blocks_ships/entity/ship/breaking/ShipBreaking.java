package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockUpdatePayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopeConnectionsSavedData;
import imaginaerum_ships.common.init.item.InitItemsShips;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ShipBreaking {

    private static final Map<UUID, MiningSession> MINING = new HashMap<>();

    // 40 тиков = 2 секунды. Клиент шлёт heartbeat чаще, но с запасом на лаг/потери.
    private static final long HEARTBEAT_TIMEOUT = 10L;

    private ShipBreaking() {}

    /**
     * Получение команды от клиента.
     */
    public static void handle(ServerPlayer player, ShipBreakPayload payload) {
        if (!payload.active()) {
            stop(player);
            return;
        }

        if (!canMine(player)) {
            stop(player);
            return;
        }

        Entity entity = player.serverLevel().getEntity(payload.shipId());

        if (!(entity instanceof ShipEntity ship) || ship.isRemoved()) {
            stop(player);
            return;
        }

        BlockPos pos = payload.pos();
        BlockState state = ship.getShipBlockState(pos);

        if (state.isAir()) {
            stop(player);
            return;
        }

        if (state.getDestroySpeed(new ShipBlockGetter(ship), pos) < 0.0F) {
            stop(player);
            return;
        }

        // Проверка дистанции: центр блока в мире не дальше reach + запас.
        Vec3 worldCenter = ship.localToWorld(Vec3.atCenterOf(pos));
        double reach = player.blockInteractionRange() + 1.0;
        if (player.getEyePosition().distanceToSqr(worldCenter) > reach * reach) {
            stop(player);
            return;
        }
// Shift + ЛКМ пустой рукой по кнехту — снять канат.
        if (handleRopeShears(player, ship, pos, state)) {
            return;
        }
        // Креатив: мгновенное разрушение без прогресса.
        if (player.isCreative()) {
            destroyBlock(player, ship, pos);
            return;
        }

        UUID uuid = player.getUUID();
        MiningSession session = MINING.get(uuid);

        if (session == null
                || session.shipId != ship.getId()
                || !session.pos.equals(pos)) {

            if (session != null) {
                stop(player);
            }

            session = new MiningSession(ship.getId(), pos);
            MINING.put(uuid, session);
        }

        session.lastHeartbeat = player.serverLevel().getGameTime();
    }

    /**
     * Серверный тик добычи.
     */
    public static void tick(ServerPlayer player) {
        MiningSession session = MINING.get(player.getUUID());

        if (session == null) {
            return;
        }

        long gameTime = player.serverLevel().getGameTime();

        if (gameTime - session.lastHeartbeat > HEARTBEAT_TIMEOUT) {
            stop(player);
            return;
        }

        if (!canMine(player)) {
            stop(player);
            return;
        }

        Entity entity = player.serverLevel().getEntity(session.shipId);

        if (!(entity instanceof ShipEntity ship) || ship.isRemoved()) {
            stop(player);
            return;
        }

        BlockState state = ship.getShipBlockState(session.pos);

        if (state.isAir()) {
            stop(player);
            return;
        }

        // Проверка дистанции (серверная позиция уже скорректирована carry-логикой
        // в ShipCollision.process, поэтому она близка к клиентской).
        Vec3 worldCenter = ship.localToWorld(Vec3.atCenterOf(session.pos));
        double reach = player.blockInteractionRange() + 1.0;
        if (player.getEyePosition().distanceToSqr(worldCenter) > reach * reach) {
            stop(player);
            return;
        }

        // Звук ударов по блоку во время добычи.
        session.soundTicks++;
        if (session.soundTicks >= 4) {
            session.soundTicks = 0;

            var sound = state.getSoundType();
            Vec3 soundPoint = ship.localToWorld(Vec3.atCenterOf(session.pos));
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

        float progress = ShipMining.getDestroyProgress(player, ship, session.pos);

        if (!Float.isFinite(progress) || progress <= 0.0F) {
            stop(player);
            return;
        }

        session.progress += progress;

        if (session.progress >= 1.0F) {
            destroyBlock(player, ship, session.pos);
            stop(player);
            return;
        }

        int stage = Math.min(9, (int) (session.progress * 10.0F));

        if (stage != session.lastStage) {
            session.lastStage = stage;

            PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                    ship,
                    new ShipMiningProgressPayload(ship.getId(), session.pos, stage)
            );
        }
    }
    /**
     * Рассоединение кнехтов на корабле.
     *
     * Shift + ЛКМ пустой рукой.
     */
    private static boolean handleRopeShears(
            ServerPlayer player,
            ShipEntity ship,
            BlockPos localPos,
            BlockState state
    ) {
        if (!player.isShiftKeyDown()) {
            return false;
        }

        if (!player.getMainHandItem().isEmpty()
                || !player.getOffhandItem().isEmpty()) {
            return false;
        }

        if (!(state.getBlock() instanceof KxentBlock)) {
            return false;
        }

        ServerLevel level = player.serverLevel();

        // Координаты кнехта внутри ShipPlot.
        BlockPos plotPos = ship.toPlotPos(localPos);

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        if (connections.isConnected(plotPos)) {

            // Удаляем соединение и сбрасываем ROPE на обоих кнехтах.
            connections.removeConnection(level, plotPos);

            giveRopeToPlayer(player);

            System.out.println(
                    "[SHIP ROPE] Unlinked on ship: local="
                            + localPos + ", plot=" + plotPos
            );
        }

        // Не продолжаем обычное разрушение кнехта.
        // Это также не позволяет последующим heartbeat-пакетам
        // начать ломать блок после снятия каната.
        stop(player);

        return true;
    }


    /**
     * Возвращает предмет каната игроку.
     */
    private static void giveRopeToPlayer(ServerPlayer player) {

        ItemStack rope = new ItemStack(
                InitItemsShips.HELM_ROPE.get()
        );

        if (!player.getInventory().add(rope)) {
            player.drop(rope, false);
        }
    }
    private static void destroyBlock(ServerPlayer player, ShipEntity ship, BlockPos localPos) {
        ServerLevel level = player.serverLevel();

        // Получаем состояние блока.
        BlockState state = ship.getShipBlockState(localPos);

        // Если попали в верхнюю половину двери — ломаем нижнюю.
        if (state.getBlock() instanceof DoorBlock
                && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {

            BlockPos lowerPos = localPos.below();
            BlockState lower = ship.getShipBlockState(lowerPos);

            if (lower.is(state.getBlock())
                    && lower.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                localPos = lowerPos;
                state = lower;
            }
        }

        if (state.isAir() || !canMine(player)) {
            return;
        }

        // Координаты блока в реальном мире.
        Vec3 worldPoint = ship.localToWorld(Vec3.atCenterOf(localPos));
        BlockPos worldPos = BlockPos.containing(worldPoint);

        // Координаты блока внутри участка корабля.
        BlockPos plotPos = ship.toPlotPos(localPos);

        boolean creative = player.isCreative();
        GameType gameType = creative ? GameType.CREATIVE : GameType.SURVIVAL;

        // Проверяем событие разрушения NeoForge.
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

        // Сохраняем данные до удаления блока.
        ItemStack tool = player.getMainHandItem().copy();

        var blockEntity = ship.getShipBlockEntity(localPos);

        boolean canHarvest = !creative
                && ShipMining.canHarvest(player, ship, localPos);

        // Опыт рассчитываем до удаления.
        int experience = canHarvest
                ? state.getExpDrop(level, worldPos, null, player, tool)
                : 0;

// Если разрушаем соединённый кнехт — сначала возвращаем канат.
        if (state.getBlock() instanceof KxentBlock) {

            // Координаты в ShipPlot, а не физические координаты корабля.
            BlockPos ropePlotPos = ship.toPlotPos(localPos);

            RopeConnectionsSavedData connections =
                    RopeConnectionsSavedData.get(level);

            if (connections.isConnected(ropePlotPos)) {

                connections.removeConnection(level, ropePlotPos);

                giveRopeToPlayer(player);

                System.out.println(
                        "[SHIP ROPE] Returned after ship block break: "
                                + "local=" + localPos
                                + ", plot=" + ropePlotPos
                );
            }
        }

// Удаляем блок из корабля.
        ship.setShipBlock(localPos, Blocks.AIR.defaultBlockState());

        // Звук разрушения.
        var sound = state.getSoundType();

        level.playSound(
                null,
                worldPos,
                sound.getBreakSound(),
                SoundSource.BLOCKS,
                (sound.getVolume() + 1.0F) / 2.0F,
                sound.getPitch() * 0.8F
        );

        // Обрабатываем разрушение блока.
        state.getBlock().destroy(level, worldPos, state);

        // Выдаём дроп только при корректном инструменте.
        if (canHarvest) {
            Block.dropResources(
                    state,
                    level,
                    worldPos,
                    blockEntity,
                    player,
                    tool
            );
        }

        // Изнашиваем инструмент.
        if (!creative && !tool.isEmpty()) {
            player.getMainHandItem().mineBlock(
                    level,
                    state,
                    worldPos,
                    player
            );
        }

        // Выдаём опыт.
        if (experience > 0) {
            state.getBlock().popExperience(level, worldPos, experience);
        }

        // Эффект разрушения блока.
        level.levelEvent(2001, worldPos, Block.getId(state));

        // Если блоков больше нет — удаляем корабль.
        if (ship.getBlockCount() <= 0) {
            ship.discard();
            return;
        }

        // Синхронизируем удаление блока клиентам.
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
        MiningSession session = MINING.remove(player.getUUID());

        if (session == null || session.lastStage < 0) {
            return;
        }

        Entity entity = player.serverLevel().getEntity(session.shipId);

        if (entity instanceof ShipEntity ship) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                    ship,
                    new ShipMiningProgressPayload(ship.getId(), session.pos, -1)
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