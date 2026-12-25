package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.MastBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.PulleyBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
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
    private static final double MIN_SUSPENDED_PULLEY_SPACING =
            9.0 / 16.0;
    private static final SavedData.Factory<RopeConnectionsSavedData> FACTORY =
            new SavedData.Factory<>(
                    RopeConnectionsSavedData::new,
                    RopeConnectionsSavedData::load
            );
    private final Map<UUID, StoredPulley> pulleyAttachments =
            new LinkedHashMap<>();

    private record StoredPulley(
            UUID id,
            UUID carrierLinkId,
            float parameter
    ) {}
    public record SuspendedPulleyEntry(
            UUID id,
            UUID carrierLinkId,
            float parameter
    ) {}
    public record LinkEntry(
            UUID id,
            RopeSyncPayload.Link link
    ) {}
    private final Map<UUID, RopeSyncPayload.Link> links =
            new LinkedHashMap<>();


    private final Map<BlockPos, LinkedHashSet<UUID>> endpointToLinks =
            new HashMap<>();
    public List<SuspendedPulleyEntry> getSuspendedPulleyEntriesSnapshot() {
        List<SuspendedPulleyEntry> result = new ArrayList<>();

        for (StoredPulley pulley : pulleyAttachments.values()) {
            result.add(new SuspendedPulleyEntry(
                    pulley.id(),
                    pulley.carrierLinkId(),
                    pulley.parameter()
            ));
        }

        return List.copyOf(result);
    }

    public RopeSyncPayload.Link getLink(UUID id) {
        return links.get(id);
    }

    public RopeSyncPayload.Endpoint createBlockEndpoint(
            ServerLevel level,
            BlockPos pos
    ) {
        return createEndpoint(level, pos.immutable());
    }

    public RopeSyncPayload.Endpoint createSuspendedPulleyEndpoint(UUID pulleyId) {
        if (!pulleyAttachments.containsKey(pulleyId)) {
            return null;
        }

        return new RopeSyncPayload.Endpoint(
                BlockPos.ZERO,
                null,
                BlockPos.ZERO,
                pulleyId
        );
    }

    public boolean canAcceptConnection(
            ServerLevel level,
            RopeSyncPayload.Endpoint endpoint
    ) {
        if (endpoint == null) {
            return false;
        }

        if (endpoint.isSuspendedPulley()) {
            return resolveSuspendedPulleyPosition(
                    level,
                    endpoint.pulleyId()
            ) != null;
        }

        return canAcceptConnection(
                endpoint,
                getEndpointState(level, endpoint)
        );
    }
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

    public List<LinkEntry> getLinkEntriesSnapshot() {
        List<LinkEntry> result = new ArrayList<>();

        for (Map.Entry<UUID, RopeSyncPayload.Link> entry : links.entrySet()) {
            result.add(new LinkEntry(entry.getKey(), entry.getValue()));
        }

        return List.copyOf(result);
    }
    public boolean addSuspendedPulley(
            ServerLevel level,
            UUID carrierLinkId,
            float parameter
    ) {
        RopeSyncPayload.Link carrier = links.get(carrierLinkId);

        if (carrier == null || !Float.isFinite(parameter)) {
            return false;
        }

        parameter = Math.max(
                0.01f,
                Math.min(0.99f, parameter)
        );

        // -----------------------------------------------------
        // СТРОИМ РЕАЛЬНУЮ КРИВУЮ НЕСУЩЕГО КАНАТА
        // -----------------------------------------------------

        RopeCurve curve = buildSuspendedPulleyCurve(
                level,
                carrier
        );

        if (curve == null) {
            return false;
        }

        double newDistance = curve.distanceAtParameter(parameter);

        double totalLength = curve.distanceAtParameter(1.0);

        // -----------------------------------------------------
        // ПРОВЕРЯЕМ РАССТОЯНИЕ ДО КОНЦЕВ КАНАТА
        // -----------------------------------------------------

        BlockState firstState = getEndpointState(
                level,
                carrier.first()
        );

        BlockState secondState = getEndpointState(
                level,
                carrier.second()
        );

        // Не допускаем пересечения с обычным PulleyBlock,
        // если он является одним из концов каната.
        if (firstState == null || secondState == null) {
            return false;
        }

        if (firstState.getBlock() instanceof PulleyBlock
                && newDistance < MIN_SUSPENDED_PULLEY_SPACING) {

            System.out.println(
                    "[ROPE PULLEY] Too close to first pulley endpoint"
                            + " distance=" + newDistance
            );

            return false;
        }

        if (secondState.getBlock() instanceof PulleyBlock
                && totalLength - newDistance
                < MIN_SUSPENDED_PULLEY_SPACING) {

            System.out.println(
                    "[ROPE PULLEY] Too close to second pulley endpoint"
                            + " distance=" + (totalLength - newDistance)
            );

            return false;
        }

        // -----------------------------------------------------
        // ПРОВЕРЯЕМ ДРУГИЕ ПОДВЕСНЫЕ ШКИВЫ
        // -----------------------------------------------------

        for (StoredPulley existing : pulleyAttachments.values()) {

            // Учитываем только шкивы на этом же соединении.
            if (!existing.carrierLinkId().equals(carrierLinkId)) {
                continue;
            }

            double existingDistance = curve.distanceAtParameter(
                    existing.parameter()
            );

            double separation = Math.abs(
                    newDistance - existingDistance
            );

            if (separation < MIN_SUSPENDED_PULLEY_SPACING) {

                System.out.println(
                        "[ROPE PULLEY] Placement rejected: too close"
                                + " carrier=" + carrierLinkId
                                + " existing=" + existing.id()
                                + " separation=" + separation
                                + " minimum=" + MIN_SUSPENDED_PULLEY_SPACING
                );

                return false;
            }
        }

        // -----------------------------------------------------
        // СОХРАНЯЕМ ШКИВ
        // -----------------------------------------------------

        UUID id = UUID.randomUUID();

        pulleyAttachments.put(
                id,
                new StoredPulley(
                        id,
                        carrierLinkId,
                        parameter
                )
        );

        setDirty();

        syncPulleyAttachments(level);

        System.out.println(
                "[ROPE PULLEY] Attached"
                        + " pulley=" + id
                        + " carrier=" + carrierLinkId
                        + " parameter=" + parameter
                        + " distance=" + newDistance
        );

        return true;
    }
    private static RopeCurve buildSuspendedPulleyCurve(
            ServerLevel level,
            RopeSyncPayload.Link link
    ) {
        RopeSyncPayload.Endpoint first = link.first();
        RopeSyncPayload.Endpoint second = link.second();

        ShipEntity firstShip = findEndpointShip(level, first);
        ShipEntity secondShip = findEndpointShip(level, second);

        if (first.shipUuid() != null && firstShip == null) {
            return null;
        }

        if (second.shipUuid() != null && secondShip == null) {
            return null;
        }

        BlockState firstState = getEndpointState(level, first);
        BlockState secondState = getEndpointState(level, second);

        if (!isRopeAnchor(firstState)
                || !isRopeAnchor(secondState)) {
            return null;
        }

        boolean sameShip =
                first.shipUuid() != null
                        && first.shipUuid().equals(second.shipUuid());

        Vec3 start;
        Vec3 end;

        ShipEntity renderShip = null;
        BlockGetter collisionBlocks = null;

        // -----------------------------------------------------
        // ОБА КОНЦА НА ОДНОМ КОРАБЛЕ
        // -----------------------------------------------------

        if (sameShip) {

            if (firstShip == null) {
                return null;
            }

            renderShip = firstShip;

            Vec3 firstLocal = Vec3.atCenterOf(first.localPos());
            Vec3 secondLocal = Vec3.atCenterOf(second.localPos());

            Vec3 direction = secondLocal.subtract(firstLocal);

            start = firstLocal.add(
                    getSuspendedPulleyAttachmentOffset(
                            firstState,
                            direction
                    )
            );

            end = secondLocal.add(
                    getSuspendedPulleyAttachmentOffset(
                            secondState,
                            direction.scale(-1.0)
                    )
            );

            if (link.slack() > 0.001f) {
                collisionBlocks = new ShipBlockGetter(firstShip);
            }
        }

        // -----------------------------------------------------
        // МИРОВЫЕ КООРДИНАТЫ
        // -----------------------------------------------------

        else {

            Vec3 firstCenter = resolveWorldPosition(level, first);
            Vec3 secondCenter = resolveWorldPosition(level, second);

            if (firstCenter == null || secondCenter == null) {
                return null;
            }

            Vec3 worldDirection = secondCenter.subtract(firstCenter);

            Vec3 firstDirection = firstShip == null
                    ? worldDirection
                    : firstShip.worldToLocal(secondCenter)
                    .subtract(firstShip.worldToLocal(firstCenter));

            Vec3 secondDirection = secondShip == null
                    ? worldDirection.scale(-1.0)
                    : secondShip.worldToLocal(firstCenter)
                    .subtract(secondShip.worldToLocal(secondCenter));

            start = resolveWorldPosition(
                    level,
                    first,
                    getSuspendedPulleyAttachmentOffset(
                            firstState,
                            firstDirection
                    )
            );

            end = resolveWorldPosition(
                    level,
                    second,
                    getSuspendedPulleyAttachmentOffset(
                            secondState,
                            secondDirection
                    )
            );

            if (first.shipUuid() == null
                    && second.shipUuid() == null
                    && link.slack() > 0.001f) {

                collisionBlocks = level;
            }
        }

        // -----------------------------------------------------
        // ПРОВЕРКА ДЛИНЫ
        // -----------------------------------------------------

        Vec3 line = end.subtract(start);

        double distance = line.length();

        if (distance < 0.001) {
            return null;
        }

        double sag = Math.min(
                1.25,
                distance * 0.16
        ) * link.slack();

        Vec3 sagDirection = getSuspendedPulleySagDirection(line);

        return new RopeCurve(
                start,
                end,
                sag,
                sagDirection,
                collisionBlocks,
                renderShip,
                1.0f
        );
    }
    private static Vec3 resolveWorldPosition(
            ServerLevel level,
            RopeSyncPayload.Endpoint endpoint,
            Vec3 offset
    ) {
        // Обычный мир.
        if (endpoint.shipUuid() == null) {
            return Vec3.atCenterOf(endpoint.storagePos()).add(offset);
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

        // Смещение добавляем в локальных координатах корабля
        // до преобразования в мировые.
        return ship.localToWorld(
                Vec3.atCenterOf(endpoint.localPos()).add(offset)
        );
    }
    private RopePulleySyncPayload createPulleySnapshot() {
        List<RopePulleySyncPayload.Attachment> result =
                new ArrayList<>();

        for (StoredPulley pulley : pulleyAttachments.values()) {

            RopeSyncPayload.Link carrier =
                    links.get(pulley.carrierLinkId());

            if (carrier == null) {
                continue;
            }

            result.add(
                    new RopePulleySyncPayload.Attachment(
                            pulley.id(),
                            carrier.first(),
                            carrier.second(),
                            pulley.parameter()
                    )
            );
        }

        return new RopePulleySyncPayload(result);
    }
    private static Vec3 getSuspendedPulleyAttachmentOffset(
            BlockState state,
            Vec3 direction
    ) {
        if (state.getBlock() instanceof KxentBlock) {

            Direction facing = state.getValue(KxentBlock.FACING);

            return new Vec3(
                    facing.getStepX(),
                    facing.getStepY(),
                    facing.getStepZ()
            ).scale(0.025);
        }

        if (state.getBlock() instanceof PulleyBlock) {

            Direction facing = state.getValue(PulleyBlock.FACING);

            return new Vec3(
                    -facing.getStepX(),
                    -facing.getStepY(),
                    -facing.getStepZ()
            ).scale(3.5 / 16.0);
        }

        if (state.getBlock() instanceof MastBlock) {

            Direction.Axis axis =
                    state.getValue(RotatedPillarBlock.AXIS);

            double x = direction.x;
            double y = direction.y;
            double z = direction.z;

            return switch (axis) {

                case X -> {
                    if (Math.abs(y) >= Math.abs(z)) {
                        yield new Vec3(0, y >= 0 ? 0.25 : -0.25, 0);
                    }

                    yield new Vec3(0, 0, z >= 0 ? 0.25 : -0.25);
                }

                case Y -> {
                    if (Math.abs(x) >= Math.abs(z)) {
                        yield new Vec3(x >= 0 ? 0.25 : -0.25, 0, 0);
                    }

                    yield new Vec3(0, 0, z >= 0 ? 0.25 : -0.25);
                }

                case Z -> {
                    if (Math.abs(x) >= Math.abs(y)) {
                        yield new Vec3(x >= 0 ? 0.25 : -0.25, 0, 0);
                    }

                    yield new Vec3(0, y >= 0 ? 0.25 : -0.25, 0);
                }
            };
        }

        return Vec3.ZERO;
    }


    private static Vec3 getSuspendedPulleySagDirection(Vec3 line) {

        if (line.lengthSqr() < 0.000001) {
            return new Vec3(0, -1, 0);
        }

        Vec3 axis = line.normalize();

        Vec3 gravity = new Vec3(0, -1, 0);

        Vec3 perpendicular = gravity.subtract(
                axis.scale(gravity.dot(axis))
        );

        if (perpendicular.lengthSqr() > 0.0001) {
            return perpendicular.normalize();
        }

        Vec3 reference = Math.abs(axis.x) < 0.9
                ? new Vec3(1, 0, 0)
                : new Vec3(0, 0, 1);

        return reference.subtract(
                axis.scale(reference.dot(axis))
        ).normalize();
    }
    private void syncPulleyAttachments(ServerLevel level) {
        RopePulleySyncPayload payload = createPulleySnapshot();

        for (ServerPlayer player : level.players()) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(
                    player,
                    payload
            );
        }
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

            if (first.equals(second)) {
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

            data.indexEndpoint(first.storagePos(), id);
            data.indexEndpoint(second.storagePos(), id);
        }
        ListTag pulleyList = tag.getList(
                "PulleyAttachments",
                Tag.TAG_COMPOUND
        );

        for (int i = 0; i < pulleyList.size(); i++) {

            CompoundTag entry = pulleyList.getCompound(i);

            if (!entry.hasUUID("Id")
                    || !entry.hasUUID("Carrier")) {
                continue;
            }

            UUID id = entry.getUUID("Id");
            UUID carrierId = entry.getUUID("Carrier");

            if (!data.links.containsKey(carrierId)) {
                continue;
            }

            float parameter = entry.getFloat("Parameter");

            if (!Float.isFinite(parameter)) {
                continue;
            }

            parameter = Math.max(
                    0.01f,
                    Math.min(0.99f, parameter)
            );

            data.pulleyAttachments.put(
                    id,
                    new StoredPulley(
                            id,
                            carrierId,
                            parameter
                    )
            );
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

        UUID pulleyId = tag.hasUUID("PulleyId")
                ? tag.getUUID("PulleyId")
                : null;

        return new RopeSyncPayload.Endpoint(
                storagePos,
                shipUuid,
                localPos,
                pulleyId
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
        if (endpoint.pulleyId() != null) {
            tag.putUUID("PulleyId", endpoint.pulleyId());
        }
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
        ListTag pulleyList = new ListTag();

        for (StoredPulley pulley : pulleyAttachments.values()) {

            CompoundTag entry = new CompoundTag();

            entry.putUUID("Id", pulley.id());
            entry.putUUID("Carrier", pulley.carrierLinkId());
            entry.putFloat("Parameter", pulley.parameter());

            pulleyList.add(entry);
        }

        tag.put("PulleyAttachments", pulleyList);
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
        if (endpoint.isSuspendedPulley()
                || endpoint.shipUuid() != null) {
            return endpoint;
        }

        return createEndpoint(level, endpoint.storagePos());
    }

    // ---------------------------------------------------------
    // CONNECTIONS
    // ---------------------------------------------------------

    private void indexEndpoint(BlockPos pos, UUID id) {
        endpointToLinks.computeIfAbsent(
                pos,
                ignored -> new LinkedHashSet<>()
        ).add(id);
    }

    private void unindexEndpoint(BlockPos pos, UUID id) {
        LinkedHashSet<UUID> ids = endpointToLinks.get(pos);

        if (ids == null) {
            return;
        }

        ids.remove(id);

        if (ids.isEmpty()) {
            endpointToLinks.remove(pos);
        }
    }

    private UUID getFirstConnectionId(BlockPos pos) {
        LinkedHashSet<UUID> ids = endpointToLinks.get(pos);

        if (ids == null) {
            return null;
        }

        for (UUID id : ids) {
            if (links.containsKey(id)) {
                return id;
            }
        }

        return null;
    }

    public int getConnectionCount(BlockPos pos) {
        LinkedHashSet<UUID> ids = endpointToLinks.get(pos);

        if (ids == null) {
            return 0;
        }

        int count = 0;

        for (UUID id : ids) {
            if (links.containsKey(id)) {
                count++;
            }
        }

        return count;
    }

    public boolean isConnected(BlockPos pos) {
        return getConnectionCount(pos) > 0;
    }

    /**
     * Проверяет, может ли якорь принять ещё один канат.
     */
    public boolean canAcceptConnection(
            ServerLevel level,
            BlockPos pos
    ) {
        RopeSyncPayload.Endpoint endpoint =
                createEndpoint(level, pos.immutable());

        BlockState state = getEndpointState(level, endpoint);

        return canAcceptConnection(endpoint, state);
    }

    private boolean canAcceptConnection(
            RopeSyncPayload.Endpoint endpoint,
            BlockState state
    ) {
        if (!isRopeAnchor(state)) {
            return false;
        }

        // Шкив может принимать неограниченное количество канатов.
        if (state.getBlock() instanceof PulleyBlock) {
            return true;
        }

        // Кнехт и мачта — только одно соединение.
        return getConnectionCount(endpoint.storagePos()) == 0;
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
        // 1. ПОИСК ПО ИНДЕКСУ КОНЕЧНЫХ ТОЧЕК
        // -----------------------------------------------------

        LinkedHashSet<UUID> indexedIds =
                endpointToLinks.get(expectedStoragePos);

        if (indexedIds != null) {

            for (UUID id : new ArrayList<>(indexedIds)) {

                RopeSyncPayload.Link link = links.get(id);

                if (link == null) {
                    continue;
                }

                boolean matches =
                        matchesShipEndpointForRemoval(
                                link.first(),
                                shipUuid,
                                localPos,
                                expectedStoragePos
                        )
                                || matchesShipEndpointForRemoval(
                                link.second(),
                                shipUuid,
                                localPos,
                                expectedStoragePos
                        );

                if (matches) {

                    System.out.println(
                            "[ROPE REMOVE SHIP] Found through endpoint index"
                                    + " ship=" + shipUuid
                                    + " local=" + localPos
                                    + " storage=" + expectedStoragePos
                                    + " id=" + id
                    );

                    return removeConnectionById(level, id);
                }
            }
        }

        // -----------------------------------------------------
        // 2. РЕЗЕРВНЫЙ ПОИСК ПО ВСЕМ СОЕДИНЕНИЯМ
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

                UUID connectionId = entry.getKey();


                return removeConnectionById(level, connectionId);
            }
        }

        // -----------------------------------------------------
        // 3. СОЕДИНЕНИЕ НЕ НАЙДЕНО
        // -----------------------------------------------------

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
        pulleyAttachments.values().removeIf(
                pulley -> pulley.carrierLinkId().equals(id)
        );
        if (link == null) {
            return false;
        }

        BlockPos firstPos = link.first().storagePos();
        BlockPos secondPos = link.second().storagePos();

        // Удаляем только конкретное соединение из индексов.
        unindexEndpoint(firstPos, id);
        unindexEndpoint(secondPos, id);
        boolean removedPulleys = pulleyAttachments.values().removeIf(
                pulley -> pulley.carrierLinkId().equals(id)
        );
        // Сбрасываем ROPE только тогда, когда соединений больше нет.
        if (!isConnected(firstPos)) {
            setRopeFlag(level, firstPos, false);
        }

        if (!isConnected(secondPos)) {
            setRopeFlag(level, secondPos, false);
        }

        setDirty();

        RopeCollisionManager.invalidate(level);

        sync(level);

        System.out.println(
                "[ROPE REMOVE] Removed connection " + id
                        + " firstRemaining=" + getConnectionCount(firstPos)
                        + " secondRemaining=" + getConnectionCount(secondPos)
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

        LinkedHashSet<UUID> ids =
                endpointToLinks.get(expectedStoragePos);

        if (ids != null) {

            for (UUID id : ids) {

                RopeSyncPayload.Link link = links.get(id);

                if (link == null) {
                    continue;
                }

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
        }

        // Резервный поиск.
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
        return addConnection(
                level,
                createEndpoint(level, firstPos.immutable()),
                createEndpoint(level, secondPos.immutable())
        );
    }

    public boolean addConnection(
            ServerLevel level,
            RopeSyncPayload.Endpoint firstEndpoint,
            RopeSyncPayload.Endpoint secondEndpoint
    ) {
        if (firstEndpoint == null
                || secondEndpoint == null
                || firstEndpoint.equals(secondEndpoint)) {
            return false;
        }

        boolean firstPulley = firstEndpoint.isSuspendedPulley();
        boolean secondPulley = secondEndpoint.isSuspendedPulley();

        if (!canAcceptConnection(level, firstEndpoint)) {
            return false;
        }

        if (!canAcceptConnection(level, secondEndpoint)) {
            return false;
        }

        // Обычные блочные шкивы сохраняют проверку направления.
        if (!firstPulley && !isPulleyConnectionAllowed(
                level, firstEndpoint, secondEndpoint
        )) {
            return false;
        }

        if (!secondPulley && !isPulleyConnectionAllowed(
                level, secondEndpoint, firstEndpoint
        )) {
            return false;
        }

        double distance = distanceBetween(
                level,
                firstEndpoint,
                secondEndpoint
        );

        if (!Double.isFinite(distance)
                || distance > MAX_TAUT_LENGTH) {
            return false;
        }

        UUID id = UUID.randomUUID();

        RopeSyncPayload.Link link = new RopeSyncPayload.Link(
                firstEndpoint,
                secondEndpoint
        );

        links.put(id, link);

        // Виртуальная точка не должна попадать в индекс BlockPos.
        if (!firstPulley) {
            indexEndpoint(firstEndpoint.storagePos(), id);
            setRopeFlag(level, firstEndpoint.storagePos(), true);
        }

        if (!secondPulley) {
            indexEndpoint(secondEndpoint.storagePos(), id);
            setRopeFlag(level, secondEndpoint.storagePos(), true);
        }

        setDirty();

        RopeCollisionManager.invalidate(level);

        sync(level);

        System.out.println(
                "[ROPE] Connection created"
                        + " id=" + id
                        + " first=" + firstEndpoint
                        + " second=" + secondEndpoint
                        + " distance=" + distance
        );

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
        UUID id = getFirstConnectionId(endpoint);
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
    // ---------------------------------------------------------
// ENDPOINT STATE
// ---------------------------------------------------------

    private static BlockState getEndpointState(
            ServerLevel level,
            RopeSyncPayload.Endpoint endpoint
    ) {
        if (endpoint.isSuspendedPulley()) {
            return null;
        }
        if (endpoint.shipUuid() == null) {
            return level.getBlockState(endpoint.storagePos());
        }

        ShipEntity ship = findEndpointShip(level, endpoint);

        if (ship == null) {
            return null;
        }

        return ship.getShipBlockState(endpoint.localPos());
    }


// ---------------------------------------------------------
// FIND ENDPOINT SHIP
// ---------------------------------------------------------

    private static ShipEntity findEndpointShip(
            ServerLevel level,
            RopeSyncPayload.Endpoint endpoint
    ) {
        if (endpoint.shipUuid() == null) {
            return null;
        }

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
                || ship.getPlot() != plot
                || !ship.getUUID().equals(endpoint.shipUuid())) {
            return null;
        }

        return ship;
    }

    private static boolean isPulleyConnectionAllowed(
            ServerLevel level,
            RopeSyncPayload.Endpoint pulleyEndpoint,
            RopeSyncPayload.Endpoint otherEndpoint
    ) {
        BlockState state = getEndpointState(
                level,
                pulleyEndpoint
        );

        if (state == null) {
            return false;
        }

        if (!(state.getBlock() instanceof PulleyBlock)) {
            return true;
        }

        Vec3 direction = getDirectionBetweenEndpoints(
                level,
                pulleyEndpoint,
                otherEndpoint
        );

        if (direction == null || direction.lengthSqr() < 0.000001) {
            return false;
        }

        direction = direction.normalize();

        // Горизонтальное направление внутри плоскости ролика.
        Vec3 ropeAxis = getPulleyRopeAxis(state);

        // Вертикальное направление внутри плоскости ролика.
        Vec3 verticalAxis = new Vec3(0, 1, 0);

        // Нормаль к плоскости ролика.
        // Это и есть запрещённое боковое направление.
        Vec3 sideAxis = ropeAxis.cross(verticalAxis);

        if (sideAxis.lengthSqr() < 0.000001) {
            return false;
        }

        sideAxis = sideAxis.normalize();

        // Насколько канат отклоняется от плоскости ролика.
        double sideAlignment = Math.abs(
                direction.dot(sideAxis)
        );

        // Допускаем отклонение максимум 30 градусов
        // ОТ ПЛОСКОСТИ, а не от отдельных направлений.
        boolean allowed = sideAlignment <= 0.5;

        System.out.println(
                "[ROPE PULLEY CHECK]"
                        + " pos=" + pulleyEndpoint.storagePos()
                        + " facing=" + state.getValue(PulleyBlock.FACING)
                        + " rotation=" + state.getValue(PulleyBlock.ROTATION)
                        + " ropeAxis=" + ropeAxis
                        + " sideAxis=" + sideAxis
                        + " direction=" + direction
                        + " sideAlignment=" + sideAlignment
                        + " allowed=" + allowed
        );

        return allowed;
    }

    private static Vec3 getPulleyRopeAxis(BlockState state) {
        Direction facing = state.getValue(PulleyBlock.FACING);

        // Пол и потолок.
        if (facing.getAxis() == Direction.Axis.Y) {

            int rotation = state.getValue(PulleyBlock.ROTATION);

            if ((rotation & 1) == 0) {
                return new Vec3(0, 0, 1);
            }

            return new Vec3(1, 0, 0);
        }

        // Крепление к северной или южной стене.
        if (facing.getAxis() == Direction.Axis.Z) {
            return new Vec3(0, 0, 1);
        }

        // Крепление к восточной или западной стене.
        return new Vec3(1, 0, 0);
    }
// ---------------------------------------------------------
// DIRECTION BETWEEN ENDPOINTS
// ---------------------------------------------------------

    private static Vec3 getDirectionBetweenEndpoints(
            ServerLevel level,
            RopeSyncPayload.Endpoint first,
            RopeSyncPayload.Endpoint second
    ) {
        // Оба якоря находятся на одном корабле.
        // Используем локальные координаты.
        if (first.shipUuid() != null
                && first.shipUuid().equals(second.shipUuid())) {

            return Vec3.atCenterOf(second.localPos())
                    .subtract(
                            Vec3.atCenterOf(first.localPos())
                    );
        }

        Vec3 firstWorld = resolveWorldPosition(level, first);
        Vec3 secondWorld = resolveWorldPosition(level, second);

        if (firstWorld == null || secondWorld == null) {
            return null;
        }

        // Если первый якорь находится на корабле,
        // переводим направление в его локальные координаты.
        if (first.shipUuid() != null) {

            ShipEntity ship = findEndpointShip(level, first);

            if (ship == null) {
                return null;
            }

            return ship.worldToLocal(secondWorld)
                    .subtract(
                            ship.worldToLocal(firstWorld)
                    );
        }

        // Обычный мировой якорь.
        return secondWorld.subtract(firstWorld);
    }
    private static double distanceBetween(
            ServerLevel level,
            RopeSyncPayload.Endpoint first,
            RopeSyncPayload.Endpoint second
    ) {
        // Оба конца находятся на одном корабле.
        // Достаточно локальных координат: поворот корабля
        // не меняет расстояние между этими точками.
        if (!first.isSuspendedPulley()
                && !second.isSuspendedPulley()
                && first.shipUuid() != null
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
        if (endpoint.isSuspendedPulley()) {
            return resolveSuspendedPulleyPosition(
                    level,
                    endpoint.pulleyId()
            );
        }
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
    private static Vec3 resolveSuspendedPulleyPosition(
            ServerLevel level,
            UUID pulleyId
    ) {
        RopeConnectionsSavedData data = get(level);

        StoredPulley pulley = data.pulleyAttachments.get(pulleyId);

        if (pulley == null) {
            return null;
        }

        RopeSyncPayload.Link carrier = data.links.get(
                pulley.carrierLinkId()
        );

        if (carrier == null) {
            return null;
        }

        RopeCurve curve = buildSuspendedPulleyCurve(
                level,
                carrier
        );

        if (curve == null) {
            return null;
        }

        return curve.pointAtParameter(pulley.parameter());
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
        UUID id = getFirstConnectionId(endpoint);

        if (id == null) {
            return;
        }

        removeConnectionById(level, id);
    }
    public int removeAllConnections(
            ServerLevel level,
            BlockPos endpoint
    ) {
        LinkedHashSet<UUID> ids = endpointToLinks.get(endpoint);

        if (ids == null || ids.isEmpty()) {
            return 0;
        }

        List<UUID> copy = new ArrayList<>(ids);

        int removed = 0;

        for (UUID id : copy) {
            if (removeConnectionById(level, id)) {
                removed++;
            }
        }

        return removed;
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

        RopeSyncPayload ropePayload = createSnapshot();

        RopePulleySyncPayload pulleyPayload =
                createPulleySnapshot();

        for (ServerPlayer player : level.players()) {

            PacketDistributor.sendToPlayer(
                    player,
                    ropePayload
            );

            PacketDistributor.sendToPlayer(
                    player,
                    pulleyPayload
            );
        }
    }

    public void syncTo(ServerPlayer player) {

        PacketDistributor.sendToPlayer(
                player,
                createSnapshot()
        );

        PacketDistributor.sendToPlayer(
                player,
                createPulleySnapshot()
        );
    }
}
