package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.MastBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.PulleyBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

public final class RopeConnectionsSavedData extends SavedData {

    private static final String DATA_NAME =
            "imaginaerum_ship_rope_connections";
    public static final double MAX_TAUT_LENGTH = 13.0;
    public static final double MAX_SLACK_LENGTH = 15.0;
    private static final SavedData.Factory<RopeConnectionsSavedData> FACTORY =
            new SavedData.Factory<>(
                    RopeConnectionsSavedData::new,
                    RopeConnectionsSavedData::load
            );

    private final Map<UUID, RopeSyncPayload.Link> links =
            new LinkedHashMap<>();

    private final Map<BlockPos, UUID> endpointToLink =
            new HashMap<>();

    private RopeConnectionsSavedData() {}

    public static RopeConnectionsSavedData get(ServerLevel level) {

        RopeConnectionsSavedData data =
                level.getDataStorage().computeIfAbsent(
                        FACTORY,
                        DATA_NAME
                );

        data.upgradeShipEndpoints(level);

        return data;
    }

    // ---------------------------------------------------------
    // LOAD / SAVE
    // ---------------------------------------------------------

    private static RopeConnectionsSavedData load(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {

        RopeConnectionsSavedData data =
                new RopeConnectionsSavedData();

        ListTag list = tag.getList(
                "Links",
                Tag.TAG_COMPOUND
        );

        for (int i = 0; i < list.size(); i++) {

            CompoundTag entry = list.getCompound(i);

            if (!entry.hasUUID("Id")) {
                continue;
            }

            UUID id = entry.getUUID("Id");

            RopeSyncPayload.Endpoint first;
            RopeSyncPayload.Endpoint second;

            // Новый формат.
            if (entry.contains("First", Tag.TAG_COMPOUND)
                    && entry.contains("Second", Tag.TAG_COMPOUND)) {

                first = readEndpoint(entry.getCompound("First"));
                second = readEndpoint(entry.getCompound("Second"));

            } else {

                // Совместимость с предыдущей версией SavedData.
                first = readLegacyEndpoint(entry, "First");
                second = readLegacyEndpoint(entry, "Second");
            }

            if (first == null || second == null) {
                continue;
            }

            if (first.storagePos().equals(second.storagePos())) {
                continue;
            }

            if (data.endpointToLink.containsKey(first.storagePos())
                    || data.endpointToLink.containsKey(second.storagePos())) {
                continue;
            }

            // Читаем новое значение float или старое boolean.
            float slack;

            if (entry.contains("Slack", Tag.TAG_FLOAT)) {
                slack = entry.getFloat("Slack");
            } else {
                slack = entry.getBoolean("Slack")
                        ? 1.0f
                        : 0.0f;
            }

            // Защита от некорректных значений.
            slack = Float.isFinite(slack)
                    ? Math.max(0.0f, Math.min(1.0f, slack))
                    : 0.0f;

            RopeSyncPayload.Link link =
                    new RopeSyncPayload.Link(
                            first,
                            second,
                            slack
                    );

            data.links.put(id, link);

            data.endpointToLink.put(first.storagePos(), id);
            data.endpointToLink.put(second.storagePos(), id);
        }

        return data;
    }

    private static RopeSyncPayload.Endpoint readEndpoint(
            CompoundTag tag
    ) {

        BlockPos storagePos = new BlockPos(
                tag.getInt("X"),
                tag.getInt("Y"),
                tag.getInt("Z")
        );

        UUID shipUuid = tag.hasUUID("Ship")
                ? tag.getUUID("Ship")
                : null;

        BlockPos localPos = new BlockPos(
                tag.getInt("LocalX"),
                tag.getInt("LocalY"),
                tag.getInt("LocalZ")
        );

        return new RopeSyncPayload.Endpoint(
                storagePos,
                shipUuid,
                localPos
        );
    }

    private static RopeSyncPayload.Endpoint readLegacyEndpoint(
            CompoundTag tag,
            String prefix
    ) {

        String x = prefix + "X";
        String y = prefix + "Y";
        String z = prefix + "Z";

        if (!tag.contains(x, Tag.TAG_INT)
                || !tag.contains(y, Tag.TAG_INT)
                || !tag.contains(z, Tag.TAG_INT)) {
            return null;
        }

        BlockPos pos = new BlockPos(
                tag.getInt(x),
                tag.getInt(y),
                tag.getInt(z)
        );

        return new RopeSyncPayload.Endpoint(
                pos,
                null,
                pos
        );
    }

    private static CompoundTag writeEndpoint(
            RopeSyncPayload.Endpoint endpoint
    ) {

        CompoundTag tag = new CompoundTag();

        BlockPos storage = endpoint.storagePos();
        BlockPos local = endpoint.localPos();

        tag.putInt("X", storage.getX());
        tag.putInt("Y", storage.getY());
        tag.putInt("Z", storage.getZ());

        if (endpoint.shipUuid() != null) {
            tag.putUUID("Ship", endpoint.shipUuid());
        }

        tag.putInt("LocalX", local.getX());
        tag.putInt("LocalY", local.getY());
        tag.putInt("LocalZ", local.getZ());

        return tag;
    }

    @Override
    public CompoundTag save(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {

        ListTag list = new ListTag();

        for (Map.Entry<UUID, RopeSyncPayload.Link> entry
                : links.entrySet()) {

            CompoundTag linkTag = new CompoundTag();

            linkTag.putUUID("Id", entry.getKey());

            linkTag.put(
                    "First",
                    writeEndpoint(entry.getValue().first())
            );

            linkTag.put(
                    "Second",
                    writeEndpoint(entry.getValue().second())
            );
            linkTag.putFloat(
                    "Slack",
                    entry.getValue().slack()
            );
            list.add(linkTag);
        }

        tag.put("Links", list);

        return tag;
    }

    // ---------------------------------------------------------
    // ENDPOINT
    // ---------------------------------------------------------

    private static RopeSyncPayload.Endpoint createEndpoint(
            ServerLevel level,
            BlockPos storagePos
    ) {

        ShipPlot plot = ShipPlotManager.findPlot(
                level,
                storagePos.getX() + 0.5,
                storagePos.getZ() + 0.5
        );

        if (plot != null) {

            ShipEntity ship = plot.getShip();

            if (ship != null
                    && !ship.isRemoved()
                    && ship.getPlot() == plot) {

                BlockPos localPos = plot.toLocal(storagePos);

                if (plot.canHold(localPos)) {

                    return new RopeSyncPayload.Endpoint(
                            storagePos,
                            ship.getUUID(),
                            localPos
                    );
                }
            }
        }

        return new RopeSyncPayload.Endpoint(
                storagePos,
                null,
                storagePos
        );
    }

    private void upgradeShipEndpoints(ServerLevel level) {

        boolean changed = false;

        for (Map.Entry<UUID, RopeSyncPayload.Link> entry
                : links.entrySet()) {

            RopeSyncPayload.Link old = entry.getValue();

            RopeSyncPayload.Endpoint first =
                    upgradeEndpoint(level, old.first());

            RopeSyncPayload.Endpoint second =
                    upgradeEndpoint(level, old.second());

            // Сравниваем содержимое Endpoint, а не ссылки на объекты.
            if (!first.equals(old.first())
                    || !second.equals(old.second())) {

                // Обязательно сохраняем состояние натяжения!
                entry.setValue(
                        new RopeSyncPayload.Link(
                                first,
                                second,
                                old.slack()
                        )
                );

                changed = true;
            }
        }

        if (changed) {
            setDirty();
        }
    }

    private static RopeSyncPayload.Endpoint upgradeEndpoint(
            ServerLevel level,
            RopeSyncPayload.Endpoint endpoint
    ) {

        if (endpoint.shipUuid() != null) {
            return endpoint;
        }

        return createEndpoint(level, endpoint.storagePos());
    }

    // ---------------------------------------------------------
    // CONNECTIONS
    // ---------------------------------------------------------

    public boolean isConnected(BlockPos pos) {
        return endpointToLink.containsKey(pos);
    }
    public boolean removeShipConnection(
            ServerLevel level,
            ShipEntity ship,
            BlockPos localPos
    ) {
        if (ship == null
                || ship.isRemoved()
                || ship.getPlot() == null) {
            return false;
        }

        UUID shipUuid = ship.getUUID();

        BlockPos expectedStoragePos =
                ship.getPlot().toPlot(localPos).immutable();

        // -----------------------------------------------------
        // 1. ОСНОВНОЙ ПОИСК ПО ИНДЕКСУ КОНЕЧНЫХ ТОЧЕК
        // -----------------------------------------------------

        UUID connectionId = endpointToLink.get(expectedStoragePos);

        if (connectionId != null && links.containsKey(connectionId)) {

            System.out.println(
                    "[ROPE REMOVE SHIP] Found through endpoint index"
                            + " ship=" + shipUuid
                            + " local=" + localPos
                            + " storage=" + expectedStoragePos
                            + " id=" + connectionId
            );

            return removeConnectionById(level, connectionId);
        }

        // Удаляем устаревшую запись индекса, если она есть.
        if (connectionId != null) {
            endpointToLink.remove(expectedStoragePos, connectionId);
        }

        // -----------------------------------------------------
        // 2. РЕЗЕРВНЫЙ ПОИСК ПО ДАННЫМ ENDPOINT
        // -----------------------------------------------------

        for (Map.Entry<UUID, RopeSyncPayload.Link> entry
                : links.entrySet()) {

            RopeSyncPayload.Link link = entry.getValue();

            boolean matchesFirst = matchesShipEndpointForRemoval(
                    link.first(),
                    shipUuid,
                    localPos,
                    expectedStoragePos
            );

            boolean matchesSecond = matchesShipEndpointForRemoval(
                    link.second(),
                    shipUuid,
                    localPos,
                    expectedStoragePos
            );

            if (matchesFirst || matchesSecond) {

                connectionId = entry.getKey();

                System.out.println(
                        "[ROPE REMOVE SHIP] Found through endpoint scan"
                                + " ship=" + shipUuid
                                + " local=" + localPos
                                + " storage=" + expectedStoragePos
                                + " id=" + connectionId
                );

                return removeConnectionById(level, connectionId);
            }
        }

        // -----------------------------------------------------
        // 3. СОЕДИНЕНИЕ НЕ НАЙДЕНО
        // -----------------------------------------------------

        System.out.println(
                "[ROPE REMOVE SHIP] CONNECTION NOT FOUND"
                        + " ship=" + shipUuid
                        + " local=" + localPos
                        + " storage=" + expectedStoragePos
                        + " indexContains="
                        + endpointToLink.containsKey(expectedStoragePos)
        );

        return false;
    }

    private static boolean matchesShipEndpointForRemoval(
            RopeSyncPayload.Endpoint endpoint,
            UUID shipUuid,
            BlockPos localPos,
            BlockPos expectedStoragePos
    ) {
        return (
                shipUuid.equals(endpoint.shipUuid())
                        && localPos.equals(endpoint.localPos())
        ) || expectedStoragePos.equals(endpoint.storagePos());
    }

    private boolean removeConnectionById(
            ServerLevel level,
            UUID id
    ) {
        RopeSyncPayload.Link link = links.remove(id);

        if (link == null) {
            return false;
        }

        endpointToLink.remove(link.first().storagePos(), id);
        endpointToLink.remove(link.second().storagePos(), id);

        setRopeFlag(
                level,
                link.first().storagePos(),
                false
        );

        setRopeFlag(
                level,
                link.second().storagePos(),
                false
        );

        setDirty();

        RopeCollisionManager.invalidate(level);

        sync(level);

        System.out.println(
                "[ROPE REMOVE SHIP] Removed connection " + id
        );

        return true;
    }
    public BlockPos findShipEndpointStoragePos(
            ShipEntity ship,
            BlockPos localPos
    ) {
        if (ship == null
                || ship.isRemoved()
                || ship.getPlot() == null) {
            return null;
        }

        UUID shipUuid = ship.getUUID();

        BlockPos expectedStoragePos =
                ship.getPlot().toPlot(localPos).immutable();

        // Сначала проверяем индекс.
        UUID indexedId = endpointToLink.get(expectedStoragePos);

        if (indexedId != null) {

            RopeSyncPayload.Link indexedLink = links.get(indexedId);

            if (indexedLink != null) {

                if (matchesShipEndpoint(
                        indexedLink.first(),
                        shipUuid,
                        localPos,
                        expectedStoragePos
                )) {
                    return indexedLink.first().storagePos();
                }

                if (matchesShipEndpoint(
                        indexedLink.second(),
                        shipUuid,
                        localPos,
                        expectedStoragePos
                )) {
                    return indexedLink.second().storagePos();
                }
            }
        }

        // Если индекс не помог, проверяем все соединения.
        for (RopeSyncPayload.Link link : links.values()) {

            if (matchesShipEndpoint(
                    link.first(),
                    shipUuid,
                    localPos,
                    expectedStoragePos
            )) {
                return link.first().storagePos();
            }

            if (matchesShipEndpoint(
                    link.second(),
                    shipUuid,
                    localPos,
                    expectedStoragePos
            )) {
                return link.second().storagePos();
            }
        }

        return null;
    }

    private static boolean matchesShipEndpoint(
            RopeSyncPayload.Endpoint endpoint,
            UUID shipUuid,
            BlockPos localPos,
            BlockPos expectedStoragePos
    ) {
        // Основная проверка: UUID корабля и локальная позиция.
        if (shipUuid.equals(endpoint.shipUuid())
                && localPos.equals(endpoint.localPos())) {
            return true;
        }

        // Совместимость со старыми сохранёнными соединениями.
        return expectedStoragePos.equals(endpoint.storagePos());
    }
    public boolean addConnection(
            ServerLevel level,
            BlockPos firstPos,
            BlockPos secondPos
    ) {
        BlockPos first = firstPos.immutable();
        BlockPos second = secondPos.immutable();

        if (first.equals(second)) {
            return false;
        }

        if (endpointToLink.containsKey(first)
                || endpointToLink.containsKey(second)) {
            return false;
        }

        if (!isRopeAnchor(level.getBlockState(first))
                || !isRopeAnchor(level.getBlockState(second))) {
            return false;
        }

        RopeSyncPayload.Endpoint firstEndpoint =
                createEndpoint(level, first);

        RopeSyncPayload.Endpoint secondEndpoint =
                createEndpoint(level, second);

        UUID id = UUID.randomUUID();

        RopeSyncPayload.Link link =
                new RopeSyncPayload.Link(
                        firstEndpoint,
                        secondEndpoint
                );
        // Новое соединение всегда натянуто.
// Поэтому расстояние не может превышать 6 блоков.
        double distance = distanceBetween(
                level,
                firstEndpoint,
                secondEndpoint
        );

        if (distance > MAX_TAUT_LENGTH) {
            return false;
        }
        links.put(id, link);

        endpointToLink.put(first, id);
        endpointToLink.put(second, id);

        setRopeFlag(level, first, true);
        setRopeFlag(level, second, true);

        setDirty();
        RopeCollisionManager.invalidate(level);
        // Сразу отправляем новое соединение всем игрокам.
        sync(level);

        return true;
    }
    public List<RopeSyncPayload.Link> getLinksSnapshot() {
        return List.copyOf(links.values());
    }
    @Deprecated
    public boolean setSlack(
            ServerLevel level,
            BlockPos endpoint,
            boolean slack
    ) {
        return false;
    }


    /**
     * Постепенно изменяет натяжение.
     *
     * delta > 0 — ослабление.
     * delta < 0 — натяжение.
     */
    public boolean adjustSlack(
            ServerLevel level,
            BlockPos endpoint,
            float delta
    ) {
        UUID id = endpointToLink.get(endpoint);

        if (id == null) {
            return false;
        }

        RopeSyncPayload.Link oldLink = links.get(id);

        if (oldLink == null) {
            return false;
        }

        double distance = distanceBetween(
                level,
                oldLink.first(),
                oldLink.second()
        );

        if (!Double.isFinite(distance)
                || distance > MAX_SLACK_LENGTH) {
            return false;
        }

        // При расстоянии больше 6 блоков нельзя полностью натянуть канат.
        float minimumSlack = (float) Math.max(
                0.0,
                Math.min(
                        1.0,
                        (distance - MAX_TAUT_LENGTH)
                                / (MAX_SLACK_LENGTH - MAX_TAUT_LENGTH)
                )
        );

        // Четыре одинаковых перехода между минимальным
// допустимым ослаблением и максимальным.
        float usableRange = 1.0f - minimumSlack;

        if (usableRange <= 0.0001f) {
            return false;
        }

        float stageSize = usableRange / 4.0f;

// Текущее значение ограничиваем допустимым диапазоном.
        float currentSlack = Math.max(
                minimumSlack,
                Math.min(1.0f, oldLink.slack())
        );

// Определяем ближайшую ступень.
        int currentStageIndex = Math.round(
                (currentSlack - minimumSlack) / stageSize
        );

        currentStageIndex = Math.max(
                0,
                Math.min(4, currentStageIndex)
        );

// Направление изменения.
        int direction = Float.compare(delta, 0.0f);

        if (direction == 0) {
            return false;
        }

// Переходим ровно на одну ступень.
        int nextStageIndex = Math.max(
                0,
                Math.min(4, currentStageIndex + direction)
        );

        float nextSlack = nextStageIndex == 4
                ? 1.0f
                : minimumSlack + stageSize * nextStageIndex;

        if (Math.abs(nextSlack - oldLink.slack()) < 0.0001f) {
            return false;
        }
        boolean sameShip =
                oldLink.first().shipUuid() != null
                        && oldLink.first().shipUuid().equals(
                        oldLink.second().shipUuid()
                );

        System.out.println(
                "[ROPE DEBUG]"
                        + " shipA=" + oldLink.first().shipUuid()
                        + " shipB=" + oldLink.second().shipUuid()
                        + " sameShip=" + sameShip
                        + " distance=" + distance
                        + " minimum=" + minimumSlack
                        + " old=" + oldLink.slack()
                        + " next=" + nextSlack
        );
        return updateSlack(
                level,
                id,
                oldLink,
                nextSlack
        );
    }


    /**
     * Записывает новое значение и синхронизирует клиентов.
     */
    private boolean updateSlack(
            ServerLevel level,
            UUID id,
            RopeSyncPayload.Link oldLink,
            float amount
    ) {
        links.put(
                id,
                new RopeSyncPayload.Link(
                        oldLink.first(),
                        oldLink.second(),
                        amount
                )
        );

        setDirty();
        RopeCollisionManager.invalidate(level);
        sync(level);

        return true;
    }
    private static double distanceBetween(
            ServerLevel level,
            RopeSyncPayload.Endpoint first,
            RopeSyncPayload.Endpoint second
    ) {
        // Оба конца находятся на одном корабле.
        // Достаточно локальных координат: поворот корабля
        // не меняет расстояние между этими точками.
        if (first.shipUuid() != null
                && first.shipUuid().equals(second.shipUuid())) {

            return Vec3.atCenterOf(first.localPos())
                    .distanceTo(
                            Vec3.atCenterOf(second.localPos())
                    );
        }

        Vec3 firstWorld = resolveWorldPosition(level, first);
        Vec3 secondWorld = resolveWorldPosition(level, second);

        if (firstWorld == null || secondWorld == null) {
            return Double.POSITIVE_INFINITY;
        }

        return firstWorld.distanceTo(secondWorld);
    }


    private static Vec3 resolveWorldPosition(
            ServerLevel level,
            RopeSyncPayload.Endpoint endpoint
    ) {
        // Обычный мир.
        if (endpoint.shipUuid() == null) {
            return Vec3.atCenterOf(endpoint.storagePos());
        }

        // Конец находится на корабле.
        ShipPlot plot = ShipPlotManager.findPlot(
                level,
                endpoint.storagePos().getX() + 0.5,
                endpoint.storagePos().getZ() + 0.5
        );

        if (plot == null) {
            return null;
        }

        ShipEntity ship = plot.getShip();

        if (ship == null
                || ship.isRemoved()
                || !ship.getUUID().equals(endpoint.shipUuid())) {
            return null;
        }

        return ship.localToWorld(
                Vec3.atCenterOf(endpoint.localPos())
        );
    }

    private static boolean isRopeAnchor(BlockState state) {
        return state != null && RopeAnchorSupport.isAnchor(state);
    }
    private static void setRopeFlag(
            ServerLevel level,
            BlockPos pos,
            boolean connected
    ) {
        // =====================================================
        // 1. ПРОВЕРЯЕМ, НЕ НАХОДИТСЯ ЛИ БЛОК НА КОРАБЛЕ
        // =====================================================

        ShipPlot plot = ShipPlotManager.findPlot(
                level,
                pos.getX() + 0.5,
                pos.getZ() + 0.5
        );

        if (plot != null) {

            ShipEntity ship = plot.getShip();

            if (ship != null
                    && !ship.isRemoved()
                    && ship.getPlot() == plot) {

                BlockPos localPos = plot.toLocal(pos);

                BlockState state = ship.getShipBlockState(localPos);

                if (state == null) {
                    System.out.println(
                            "[ROPE FLAG] Missing ship block state"
                                    + " ship=" + ship.getUUID()
                                    + " storage=" + pos
                                    + " local=" + localPos
                    );
                    return;
                }

                BlockState newState = getStateWithRopeFlag(
                        state,
                        connected
                );

                if (newState != null && !newState.equals(state)) {

                    boolean updated = ship.setShipBlock(
                            localPos,
                            newState
                    );

                    System.out.println(
                            "[ROPE FLAG] Ship block updated="
                                    + updated
                                    + " block=" + state.getBlock()
                                    + " connected=" + connected
                                    + " local=" + localPos
                    );
                }

                return;
            }
        }

        // =====================================================
        // 2. ОБЫЧНЫЙ МИР
        // =====================================================

        BlockState state = level.getBlockState(pos);

        BlockState newState = getStateWithRopeFlag(
                state,
                connected
        );

        if (newState != null && !newState.equals(state)) {

            level.setBlock(
                    pos,
                    newState,
                    Block.UPDATE_ALL
            );
        }
    }
    private static BlockState getStateWithRopeFlag(
            BlockState state,
            boolean connected
    ) {
        if (state == null) {
            return null;
        }

        if (state.getBlock() instanceof KxentBlock) {
            return state.setValue(
                    KxentBlock.ROPE,
                    connected
            );
        }

        if (state.getBlock() instanceof PulleyBlock) {
            return state.setValue(
                    PulleyBlock.ROPE,
                    connected
            );
        }

        if (state.getBlock() instanceof MastBlock) {
            return state.setValue(
                    MastBlock.ROPE,
                    connected
            );
        }

        return null;
    }
    // ---------------------------------------------------------
    // REMOVAL
    // ---------------------------------------------------------

    public void removeConnection(
            ServerLevel level,
            BlockPos endpoint
    ) {
        UUID id = endpointToLink.get(endpoint);

        if (id == null) {
            return;
        }

        removeConnectionById(level, id);
    }

    // ---------------------------------------------------------
    // CLIENT SYNC
    // ---------------------------------------------------------

    private RopeSyncPayload createSnapshot() {
        return new RopeSyncPayload(
                List.copyOf(links.values())
        );
    }

    public void sync(ServerLevel level) {

        RopeSyncPayload payload = createSnapshot();

        for (ServerPlayer player : level.players()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    public void syncTo(ServerPlayer player) {

        PacketDistributor.sendToPlayer(
                player,
                createSnapshot()
        );
    }
}
