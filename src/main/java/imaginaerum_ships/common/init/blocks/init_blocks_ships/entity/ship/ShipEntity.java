package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ShipOrientedBox;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.interaction.ShipInteractionHandler;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.*;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.shipyard.ShipyardStructure;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gameevent.GameEventListener;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Sub-level корабля.
 *
 * Блоки хранятся в настоящих чанках (см. {@link ShipPlot}) далеко от обычного мира, а сам
 * ShipEntity — это «поза» (позиция + yaw) и физика (плавучесть). Map blocks — лишь индекс
 * для рендерера, границ и коллизии; источник истины — чанки plot'а. Все изменения блоков
 * (в том числе ванильные: двери, ступеньки, котлы) попадают в индекс через
 * {@link ShipPlotChunk#setBlockState}.
 *
 * Публичный API (локальные координаты, localToWorld, getCollisionBoxes...) сохранён.
 */
public class ShipEntity extends Entity implements IEntityWithComplexSpawn {

    private static final EntityDataAccessor<Float> YAW =
            SynchedEntityData.defineId(ShipEntity.class, EntityDataSerializers.FLOAT);
    // Локальный хитбокс размеров корабля.

    private static final EntityDataAccessor<BlockPos> HELM_WHEEL =
            SynchedEntityData.defineId(
                    ShipEntity.class,
                    EntityDataSerializers.BLOCK_POS
            );

    private static final EntityDataAccessor<Optional<UUID>> PILOT_UUID =
            SynchedEntityData.defineId(
                    ShipEntity.class,
                    EntityDataSerializers.OPTIONAL_UUID
            );

    private static final double PILOT_ACCELERATION = 0.0025;
    private static final double PILOT_MAX_SPEED = 0.035;

    private static final float PILOT_TURN_SPEED = 0.8F;
    private static final int BLOCK_ENTITY_SYNC_INTERVAL = 2;

    private final Map<BlockPos, CompoundTag> lastSyncedBlockEntities =
            new HashMap<>();
    private static final long PILOT_INPUT_TIMEOUT = 5L;

    private float pilotForwardInput;
    private long lastHelmInputGameTime = Long.MIN_VALUE;
    // Размер корабля в локальных координатах.
    private AABB localShipBounds = new AABB(0, 0, 0, 0, 0, 0);

    // Текущий мировой AABB, охватывающий вращающийся корабль.
    private AABB worldShipBounds = new AABB(0, 0, 0, 0, 0, 0);

    // Мировой AABB предыдущего обновления.
    private AABB lastWorldShipBounds = new AABB(0, 0, 0, 0, 0, 0);

    // Объединение предыдущего и текущего AABB.
    private AABB sweptWorldShipBounds = new AABB(0, 0, 0, 0, 0, 0);

    // Геометрия вращающегося хитбокса.
    private ShipOrientedBox orientedShipBounds;

    private boolean shipBoundsInitialized;
    private static final double SUBMERGE_DEPTH = 0.25;
    private static final double GRAVITY = 0.04;
    private static final double FLOAT_STRENGTH = 0.08;
    private static final double VERTICAL_DAMPING = 0.20;
    private static final double MAX_VERTICAL_ACCELERATION = 0.08;
    private static final double HORIZONTAL_DAMPING = 0.90;
    private static final double MIN_WATER_COVERAGE = 0.25;
    /** Блочный свет корабля в локальных координатах (ключ — BlockPos.asLong()). */
    private final Long2ByteOpenHashMap blockLight = new Long2ByteOpenHashMap();
    private boolean lightDirty = true;
    private static final Direction[] DIRECTIONS = Direction.values();
    /** Индекс блоков в локальных координатах (blockEntityData здесь всегда null). */
    private final Map<BlockPos, ShipBlock> blocks = new LinkedHashMap<>();
    private List<AABB> collisionBoxes;          // кэш, в локальных координатах
    private final ShipSkyLight skyLight = new ShipSkyLight();
    private ShipPlot plot;
    private boolean bulkEditing;

    private BlockPos minBlock = BlockPos.ZERO;
    private BlockPos maxBlock = BlockPos.ZERO;
    private Vec3 pivot = Vec3.ZERO;
    private int blockCount;

    // Поворот корабля (градусы, как у ванильного yaw: положительный — по часовой сверху)
    private float yaw, yawO;
    private float turnSpeed;                    // градусов за тик, только сервер
    private double lerpX, lerpY, lerpZ;
    private int lerpSteps;
    private float yawTarget;
    private int yawSteps;


    public ShipEntity(EntityType<?> entityType, Level level) {
        super(entityType, level);
        rebuildShipBounds();
    }
// ------------------------------------------------------------
// ШТУРВАЛ
// ------------------------------------------------------------

    /**
     * Посадить игрока за штурвал.
     *
     * wheelLocal — локальная позиция штурвала внутри корабля.
     */
    public boolean startPiloting(ServerPlayer player, BlockPos wheelLocal) {
        if (level().isClientSide ||
                player.level() != level() ||
                !player.isAlive() ||
                player.isSpectator()) {
            return false;
        }

        Optional<UUID> currentPilot = entityData.get(PILOT_UUID);

        // Другой игрок уже управляет кораблём.
        if (currentPilot.isPresent() && !isPilot(player)) {
            return false;
        }

        BlockState wheelState = getShipBlockState(wheelLocal);

        if (!wheelState.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return false;
        }

        entityData.set(HELM_WHEEL, wheelLocal.immutable());
        entityData.set(PILOT_UUID, Optional.of(player.getUUID()));

        pilotForwardInput = 0.0F;
        lastHelmInputGameTime = level().getGameTime();

        turnSpeed = 0.0F;

        updatePilotPosition(player);

        return true;
    }

    private void flushBlockEntitySync() {
        if (level().isClientSide || plot == null) {
            return;
        }

        // Проверяем содержимое BlockEntity раз в два игровых тика.
        if (tickCount % BLOCK_ENTITY_SYNC_INTERVAL != 0) {
            return;
        }

        Set<BlockPos> currentPositions = new HashSet<>();

        for (ShipBlock block : blocks.values()) {
            BlockPos localPos = block.pos();

            if (!block.state().hasBlockEntity()) {
                continue;
            }

            BlockEntity be = getShipBlockEntity(localPos);

            if (be == null || be.isRemoved()) {
                continue;
            }

            currentPositions.add(localPos);

            CompoundTag currentTag =
                    be.saveWithFullMetadata(level().registryAccess());

            CompoundTag previousTag =
                    lastSyncedBlockEntities.get(localPos);

            // Не отправляем пакет, если данные не изменились.
            if (previousTag != null && previousTag.equals(currentTag)) {
                continue;
            }

            CompoundTag snapshot = currentTag.copy();

            lastSyncedBlockEntities.put(
                    localPos.immutable(),
                    snapshot
            );

            ShipInteractionHandler.broadcastBlockEntity(
                    this,
                    localPos,
                    snapshot
            );
        }

        // Удаляем записи о BlockEntity, которых больше нет.
        lastSyncedBlockEntities.keySet().removeIf(
                pos -> !currentPositions.contains(pos)
        );
    }

    public void updatePilotPosition(Player player) {
        if (!isPilot(player)) return;

        BlockPos wheelPos = entityData.get(HELM_WHEEL);
        BlockState wheelState = getShipBlockState(wheelPos);

        if (!wheelState.hasProperty(HorizontalDirectionalBlock.FACING)) return;

        Direction facing = wheelState.getValue(HorizontalDirectionalBlock.FACING);

        // Игрок стоит за штурвалом, со стороны его FACING.
        Vec3 localPosition = new Vec3(
                wheelPos.getX() + 0.5 + facing.getStepX() * 0.65,
                wheelPos.getY(),
                wheelPos.getZ() + 0.5 + facing.getStepZ() * 0.65
        );

        Vec3 worldPosition = localToWorld(localPosition);

        player.setPos(
                worldPosition.x,
                worldPosition.y,
                worldPosition.z
        );

        player.setDeltaMovement(Vec3.ZERO);
    }
    public boolean stopPiloting(Player player) {
        if (!isPilot(player)) {
            return false;
        }

        clearPilot();

        return true;
    }
    private void clearPilot() {
        entityData.set(PILOT_UUID, Optional.empty());
        entityData.set(HELM_WHEEL, BlockPos.ZERO);

        pilotForwardInput = 0.0F;
        lastHelmInputGameTime = Long.MIN_VALUE;

        turnSpeed = 0.0F;
    }
    /**
     * Разрешаем только одного игрока за штурвалом.
     */
    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Player && getPassengers().isEmpty();
    }

    /**
     * Позиция игрока на штурвале.
     */
    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        if (passenger == getFirstPassenger()) {
            BlockPos wheel = entityData.get(HELM_WHEEL);

            Vec3 localPosition = new Vec3(
                    wheel.getX() + 0.5,
                    wheel.getY() + 1.0,
                    wheel.getZ() + 0.5
            );

            return localToWorld(localPosition);
        }

        return super.getPassengerRidingPosition(passenger);
    }

    /**
     * Место, куда игрок спешится.
     */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        if (passenger != getFirstPassenger()) {
            return super.getDismountLocationForPassenger(passenger);
        }

        BlockPos wheel = entityData.get(HELM_WHEEL);
        BlockState wheelState = getShipBlockState(wheel);

        Direction facing = wheelState.hasProperty(HorizontalDirectionalBlock.FACING)
                ? wheelState.getValue(HorizontalDirectionalBlock.FACING)
                : Direction.SOUTH;

        Vec3 localPosition = new Vec3(
                wheel.getX() + 0.5 + facing.getStepX() * 0.9,
                wheel.getY() + 1.0,
                wheel.getZ() + 0.5 + facing.getStepZ() * 0.9
        );

        return localToWorld(localPosition);
    }

    /**
     * Сбрасываем управление при выходе игрока.
     */
    @Override
    protected void removePassenger(Entity passenger) {
        boolean wasPilot = passenger == getFirstPassenger();

        super.removePassenger(passenger);

        if (wasPilot) {
            pilotForwardInput = 0.0F;
            setTurnSpeed(0.0F);
            lastHelmInputGameTime = Long.MIN_VALUE;

            if (!level().isClientSide) {
                entityData.set(HELM_WHEEL, BlockPos.ZERO);
            }
        }
    }

    /**
     * Принимает команды с клиента.
     */
    public void applyHelmInput(
            ServerPlayer player,
            boolean forward,
            byte turn
    ) {
        if (level().isClientSide || !isPilot(player)) {
            return;
        }

        pilotForwardInput = forward ? 1.0F : 0.0F;

        turnSpeed = Mth.clamp((int) turn, -1, 1)
                * PILOT_TURN_SPEED;

        lastHelmInputGameTime = level().getGameTime();
    }

    /**
     * Добавляет движение вперёд в направлении носа корабля.
     */
    private void tickPilotDrive() {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }

        Optional<UUID> pilotId = entityData.get(PILOT_UUID);

        if (pilotId.isEmpty()) {
            pilotForwardInput = 0.0F;
            turnSpeed = 0.0F;
            return;
        }

        ServerPlayer pilot = serverLevel.players().stream()
                .filter(p -> p.getUUID().equals(pilotId.get()))
                .findFirst()
                .orElse(null);

        if (pilot == null ||
                !pilot.isAlive() ||
                pilot.isSpectator()) {
            clearPilot();
            return;
        }

        BlockPos wheelPos = entityData.get(HELM_WHEEL);

        BlockState wheelState = getShipBlockState(wheelPos);

        if (!wheelState.hasProperty(HorizontalDirectionalBlock.FACING)) {
            clearPilot();
            return;
        }

        long now = level().getGameTime();

        if (lastHelmInputGameTime == Long.MIN_VALUE ||
                now - lastHelmInputGameTime > PILOT_INPUT_TIMEOUT) {

            pilotForwardInput = 0.0F;
            turnSpeed = 0.0F;
        }

        if (pilotForwardInput <= 0.0F) {
            return;
        }

        Direction facing = wheelState.getValue(
                HorizontalDirectionalBlock.FACING
        );

        // Локальное направление штурвала.
        double localX = -facing.getStepX();
        double localZ = -facing.getStepZ();

        // Переводим направление в мировое с учётом yaw корабля.
        double radians = Math.toRadians(getShipYaw());

        double cos = Math.cos(radians);
        double sin = Math.sin(radians);

        Vec3 forward = new Vec3(
                localX * cos - localZ * sin,
                0.0,
                localX * sin + localZ * cos
        );

        Vec3 velocity = getDeltaMovement().add(
                forward.scale(PILOT_ACCELERATION)
        );

        double horizontalSpeed = Math.sqrt(
                velocity.x * velocity.x +
                        velocity.z * velocity.z
        );

        if (horizontalSpeed > PILOT_MAX_SPEED) {
            double scale = PILOT_MAX_SPEED / horizontalSpeed;

            velocity = new Vec3(
                    velocity.x * scale,
                    velocity.y,
                    velocity.z * scale
            );
        }

        setDeltaMovement(velocity);
    }
    // ---------------------------------------------------------------- поворот

    public float getShipYaw()  { return yaw; }
    public float getShipPhysicsYaw() {
        return yaw;
    }
    public float getShipYawO() { return yawO; }
    public void setTurnSpeed(float degPerTick) { this.turnSpeed = degPerTick; }

    private void setShipYaw(float value) {
        yawO = yaw;
        yaw = value;
        entityData.set(YAW, value);

        if (shipBoundsInitialized) {
            rebuildShipBounds();
        }
    }
    /**
     * Сохраняет предыдущую мировую границу перед началом нового тика.
     */
    private static AABB union(AABB a, AABB b) {
        return new AABB(
                Math.min(a.minX, b.minX),
                Math.min(a.minY, b.minY),
                Math.min(a.minZ, b.minZ),
                Math.max(a.maxX, b.maxX),
                Math.max(a.maxY, b.maxY),
                Math.max(a.maxZ, b.maxZ)
        );
    }

    /**
     * Вызывается один раз в начале тика.
     */
    private void beginShipBoundsTick() {
        if (!shipBoundsInitialized) {
            rebuildShipBounds();
            return;
        }

        lastWorldShipBounds = worldShipBounds;
        sweptWorldShipBounds = worldShipBounds;
    }

    /**
     * Пересчитывает все границы корабля.
     */
    private void rebuildShipBounds() {
        if (blockCount <= 0) {
            localShipBounds = new AABB(0, 0, 0, 0, 0, 0);
        } else {
            localShipBounds = new AABB(
                    minBlock.getX(),
                    minBlock.getY(),
                    minBlock.getZ(),
                    maxBlock.getX() + 1.0,
                    maxBlock.getY() + 1.0,
                    maxBlock.getZ() + 1.0
            );
        }

        orientedShipBounds = ShipOrientedBox.fromLocalAabb(
                this,
                localShipBounds
        );

        worldShipBounds = orientedShipBounds.getEnclosingAabb();

        if (!shipBoundsInitialized) {
            lastWorldShipBounds = worldShipBounds;
            sweptWorldShipBounds = worldShipBounds;
            shipBoundsInitialized = true;
        } else {
            sweptWorldShipBounds = union(
                    lastWorldShipBounds,
                    worldShipBounds
            );
        }
    }
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpSteps = 3;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (YAW.equals(key) && level().isClientSide) {
            yawTarget = entityData.get(YAW);
            if (tickCount == 0) {
                yaw = yawO = yawTarget;
                yawSteps = 0;
            } else {
                yawSteps = 3;
            }
        }
    }

    /** Локальные координаты корабля -> мир. Для визуализации. */
    public Vec3 localToWorld(Vec3 l) {
        return localToWorld(l, yaw);
    }

    /** Мир -> локальные координаты корабля. Для визуализации. */
    public Vec3 worldToLocal(Vec3 w) {
        return worldToLocal(w, yaw);
    }

    /** Локальные координаты -> мир с заданным углом. */
    public Vec3 localToWorld(Vec3 l, float rotationYaw) {
        double r = Math.toRadians(rotationYaw);
        double c = Math.cos(r);
        double s = Math.sin(r);

        double x = l.x - pivot.x;
        double z = l.z - pivot.z;

        return new Vec3(
                getX() + x * c - z * s,
                getY() + l.y - pivot.y,
                getZ() + x * s + z * c
        );
    }

    /** Мир -> локальные координаты с заданным углом. */
    public Vec3 worldToLocal(Vec3 w, float rotationYaw) {
        double r = Math.toRadians(rotationYaw);
        double c = Math.cos(r);
        double s = Math.sin(r);

        double dx = w.x - getX();
        double dz = w.z - getZ();

        return new Vec3(
                dx * c + dz * s + pivot.x,
                w.y - getY() + pivot.y,
                -dx * s + dz * c + pivot.z
        );
    }

    /** Физическое преобразование локальных координат в мировые. */
    public Vec3 localToWorldPhysics(Vec3 local) {
        return localToWorld(local, getShipPhysicsYaw());
    }

    /** Физическое преобразование мировых координат в локальные. */
    public Vec3 worldToLocalPhysics(Vec3 world) {
        return worldToLocal(world, getShipPhysicsYaw());
    }

    // ---------------------------------------------------------------- plot

    @Nullable
    public ShipPlot getPlot() { return plot; }

    /** Локальная позиция блока -> позиция в чанках plot'а (для ванильных вызовов Level). */
    public BlockPos toPlotPos(BlockPos local) {
        return plot.toPlot(local);
    }

    /** Точка в координатах plot'а -> мир. */
    public Vec3 plotToWorld(Vec3 plotPoint) {
        return localToWorld(plot.toLocal(plotPoint));
    }

    /** Точка в мире -> координаты plot'а. */
    public Vec3 worldToPlot(Vec3 world) {
        return plot.toPlot(worldToLocal(world));
    }

    public boolean canHoldBlockAt(BlockPos local) {
        return plot != null && plot.canHold(local);
    }

    private void attachPlot(int index, int offsetX, int offsetZ) {
        detachPlot();
        plot = new ShipPlot(level(), this, index, offsetX, offsetZ);
        ShipPlotManager.get(level()).register(plot);
    }

    private void detachPlot() {
        if (plot == null) return;

        ShipPlotManager.get(level()).unregister(plot);
        plot.clear();
        plot = null;
    }

    /** Выделяет новый plot (только сервер) с центром в данной локальной точке. */
    private void allocatePlot(int localCenterX, int localCenterZ) {
        if (!(level() instanceof ServerLevel serverLevel)) return;

        int index = ShipPlotAllocator.get(serverLevel.getServer()).allocate();
        attachPlot(index,
                ShipPlot.centeredOffsetX(index, localCenterX),
                ShipPlot.centeredOffsetZ(index, localCenterZ));
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();

        int index = plot == null ? -1 : plot.getIndex();
        RemovalReason reason = getRemovalReason();

        detachPlot();

        // Выгрузка чанка индекс сохраняет (корабль вернётся), убийство/discard — освобождает.
        if (index >= 0 && reason != null && reason.shouldDestroy()
                && level() instanceof ServerLevel serverLevel) {
            ShipPlotAllocator.get(serverLevel.getServer()).free(index);
        }
    }

    private final Map<BlockPos, BlockState> pendingSync = new LinkedHashMap<>();

    private static boolean hasCollision(BlockState s) {
        return !s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    public void onPlotBlockChanged(BlockPos local, BlockState state) {
        BlockPos key = local.immutable();
        ShipBlock old = state.isAir() ? blocks.remove(key) : blocks.put(key, new ShipBlock(key, state, null));
        BlockState oldState = old == null ? Blocks.AIR.defaultBlockState() : old.state();
        if (oldState.getLightEmission() != state.getLightEmission()
                || lightBlock(oldState) != lightBlock(state)) {
            lightDirty = true;
        }
        if (lightBlock(oldState) != lightBlock(state)) skyLight.markDirty();
        // Вода не имеет коллизии: кэш боксов сбрасываем, только если она есть у старого или нового блока.
        if (hasCollision(oldState) || hasCollision(state)) collisionBoxes = null;

        if (bulkEditing) return;

        // Границы пересчитываем, только если блок появился или исчез, а не поменял состояние.
        if ((old == null) != state.isAir()) {
            skyLight.markDirty();
            BlockPos oldMin = minBlock, oldMax = maxBlock;
            updateBounds(key, state.isAir());
            rebuildShipBounds();

            if (!oldMin.equals(minBlock) || !oldMax.equals(maxBlock)) {
                refreshDimensions();
            }
        }

        // Много изменений одной клетки за тик шлём одним пакетом.
        if (!level().isClientSide) pendingSync.put(key, state);
    }

    private void updateBounds(BlockPos key, boolean removed) {
        blockCount = blocks.size();

        if (blocks.isEmpty()) {
            minBlock = BlockPos.ZERO;
            maxBlock = BlockPos.ZERO;
            return;
        }

        if (removed) {
            boolean boundary = key.getX() <= minBlock.getX() || key.getX() >= maxBlock.getX()
                    || key.getY() <= minBlock.getY() || key.getY() >= maxBlock.getY()
                    || key.getZ() <= minBlock.getZ() || key.getZ() >= maxBlock.getZ();
            if (boundary) recalculateBounds();
            return;
        }

        if (blocks.size() == 1) {
            minBlock = key;
            maxBlock = key;
            return;
        }

        minBlock = new BlockPos(Math.min(minBlock.getX(), key.getX()),
                Math.min(minBlock.getY(), key.getY()), Math.min(minBlock.getZ(), key.getZ()));
        maxBlock = new BlockPos(Math.max(maxBlock.getX(), key.getX()),
                Math.max(maxBlock.getY(), key.getY()), Math.max(maxBlock.getZ(), key.getZ()));
    }

    private void flushSync() {
        if (pendingSync.isEmpty()) return;

        for (Map.Entry<BlockPos, BlockState> e : pendingSync.entrySet()) {
            ShipInteractionHandler.broadcast(this, e.getKey(), e.getValue());

        }
        pendingSync.clear();
    }

    // ---------------------------------------------------------------- данные

    public Vec3 getPivot() { return pivot; }
    public int getBlockCount() { return blockCount; }
    public BlockPos getMinBlock() { return minBlock; }
    public BlockPos getMaxBlock() { return maxBlock; }

    public Collection<ShipBlock> getBlocks() {
        return Collections.unmodifiableCollection(blocks.values());
    }

    public BlockState getShipBlockState(BlockPos pos) {
        ShipBlock b = blocks.get(pos);
        return b == null ? Blocks.AIR.defaultBlockState() : b.state();
    }

    /** Block entity блока корабля (для рендерера сундуков, табличек и т.п.). */
    @Nullable
    public BlockEntity getShipBlockEntity(BlockPos local) {
        return plot == null ? null : plot.getBlockEntity(local);
    }

    public void setShipStructure(ShipyardStructure structure) {
        clearBlocks();

        if (structure != null && !structure.isEmpty()) {
            int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

            for (ShipyardStructure.CollectedBlock block : structure.blocks()) {
                minX = Math.min(minX, block.pos().getX());
                maxX = Math.max(maxX, block.pos().getX());
                minZ = Math.min(minZ, block.pos().getZ());
                maxZ = Math.max(maxZ, block.pos().getZ());
            }

            if (plot == null) {
                allocatePlot(Math.floorDiv(minX + maxX, 2), Math.floorDiv(minZ + maxZ, 2));
            }

            bulkEditing = true;
            try {
                for (ShipyardStructure.CollectedBlock block : structure.blocks()) {
                    placeRaw(block.pos(), block.state(), block.blockEntityData());
                }
            } finally {
                bulkEditing = false;
            }
        }

        recalculateBounds();
        resetPivot();
        refreshDimensions();
    }

    private void clearBlocks() {
        if (plot != null) plot.clear();
        blocks.clear();
        collisionBoxes = null;
    }

    /**
     * Кладёт блок прямо в чанк plot'а, без соседских обновлений и пакетов
     * (структура при сборке, загрузка с диска, пакет с сервера на клиенте).
     */
    private void placeRaw(BlockPos local, BlockState state, @Nullable CompoundTag blockEntityData) {
        if (plot == null || state.isAir() || !plot.canHold(local)) return;

        BlockPos plotPos = plot.toPlot(local);
        plot.ensureChunksAround(plotPos);

        ShipPlotChunk chunk = plot.getOrCreateChunk(plotPos.getX() >> 4, plotPos.getZ() >> 4);
        chunk.setBlockState(plotPos, state, false);

        if (blockEntityData != null) {
            BlockEntity blockEntity = chunk.getBlockEntity(plotPos);

            if (blockEntity != null) {
                blockEntity.loadWithComponents(blockEntityData.copy(), level().registryAccess());
            }
        }
    }

    private void resetPivot() {
        pivot = blocks.isEmpty() ? Vec3.ZERO : new Vec3(
                (minBlock.getX() + maxBlock.getX() + 1) / 2.0,
                minBlock.getY(),
                (minBlock.getZ() + maxBlock.getZ() + 1) / 2.0);
        rebuildShipBounds();
    }

    public AABB getLocalShipBounds() {
        return localShipBounds;
    }

    public AABB getWorldShipBounds() {
        return worldShipBounds;
    }

    public AABB getLastWorldShipBounds() {
        return lastWorldShipBounds;
    }

    public AABB getSweptShipBounds() {
        return sweptWorldShipBounds;
    }

    public ShipOrientedBox getOrientedShipBounds() {
        return orientedShipBounds;
    }


    /** Границы и счётчик по индексу. Pivot здесь не трогается (он фиксируется при создании). */
    private void recalculateBounds() {
        skyLight.markDirty();
        blockCount = blocks.size();
        collisionBoxes = null;
        if (blocks.isEmpty()) {
            minBlock = BlockPos.ZERO;
            maxBlock = BlockPos.ZERO;
            rebuildShipBounds();
            return;
        }

        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

        for (BlockPos pos : blocks.keySet()) {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }

        minBlock = new BlockPos(minX, minY, minZ);
        maxBlock = new BlockPos(maxX, maxY, maxZ);
        rebuildShipBounds();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.scalable(1.0F, 1.0F);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getSweptShipBounds().inflate(1.0);
    }

    // ---------------------------------------------------------------- изменение блоков

    /**
     * Ставит/убирает блок (локальные координаты) как обычный ванильный setBlock:
     * с updateShape соседей, onPlace, block entity. Изменение уходит клиентам само.
     *
     * @return false, если блок не помещается в plot корабля
     */
    public boolean setShipBlock(BlockPos local, BlockState state) {
        if (plot == null || !plot.canHold(local)) return false;

        BlockPos plotPos = plot.toPlot(local);
        plot.ensureChunksAround(plotPos);

        if (level().isClientSide) {
            applyServerBlock(local, state);
            return true;
        }

        level().setBlock(plotPos, state, Block.UPDATE_ALL);
        return true;
    }

    /** Клиент: применяет итоговое состояние блока, пришедшее с сервера (без соседских обновлений). */
    public void applyServerBlock(BlockPos local, BlockState state) {
        if (plot == null || !plot.canHold(local)) return;

        BlockPos plotPos = plot.toPlot(local);
        plot.ensureChunksAround(plotPos);

        ShipPlotChunk chunk = plot.getOrCreateChunk(plotPos.getX() >> 4, plotPos.getZ() >> 4);
        chunk.setBlockState(plotPos, state, false);
    }

    // ---------------------------------------------------------------- коллизия

    /** Коллизионные боксы корабля в локальных координатах. */
    public List<AABB> getCollisionBoxes() {
        if (collisionBoxes == null) {
            collisionBoxes = buildCollisionBoxes();
        }
        return collisionBoxes;
    }

    private List<AABB> buildCollisionBoxes() {
        List<AABB> result = new ArrayList<>();
        Set<BlockPos> fullCubes = new HashSet<>();

        for (ShipBlock b : blocks.values()) {
            VoxelShape shape = b.state().getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (shape.isEmpty()) continue;

            if (Block.isShapeFullBlock(shape)) {
                fullCubes.add(b.pos());
            } else {
                for (AABB a : shape.toAabbs()) result.add(a.move(b.pos()));
            }
        }

        result.addAll(mergeCubes(fullCubes));
        return result;
    }

    private static List<AABB> mergeCubes(Set<BlockPos> cells) {
        List<BlockPos> sorted = new ArrayList<>(cells);
        sorted.sort(Comparator
                .comparingInt((BlockPos p) -> p.getY())
                .thenComparingInt(p -> p.getZ())
                .thenComparingInt(p -> p.getX()));

        Set<BlockPos> used = new HashSet<>();
        List<AABB> result = new ArrayList<>();

        for (BlockPos s : sorted) {
            if (used.contains(s)) continue;
            int x = s.getX(), y = s.getY(), z = s.getZ();

            int sx = 1;
            while (regionFree(cells, used, x + sx, y, z, x + sx + 1, y + 1, z + 1)) sx++;
            int sz = 1;
            while (regionFree(cells, used, x, y, z + sz, x + sx, y + 1, z + sz + 1)) sz++;
            int sy = 1;
            while (regionFree(cells, used, x, y + sy, z, x + sx, y + sy + 1, z + sz)) sy++;

            for (int ix = x; ix < x + sx; ix++)
                for (int iy = y; iy < y + sy; iy++)
                    for (int iz = z; iz < z + sz; iz++)
                        used.add(new BlockPos(ix, iy, iz));

            result.add(new AABB(x, y, z, x + sx, y + sy, z + sz));
        }
        return result;
    }

    private static boolean regionFree(Set<BlockPos> cells, Set<BlockPos> used,
                                      int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int x = x0; x < x1; x++)
            for (int y = y0; y < y1; y++)
                for (int z = z0; z < z1; z++) {
                    BlockPos p = new BlockPos(x, y, z);
                    if (!cells.contains(p) || used.contains(p)) return false;
                }
        return true;
    }

    // ---------------------------------------------------------------- тик и плавучесть
    @Override
    public void setPos(double x, double y, double z) {
        super.setPos(x, y, z);

        if (shipBoundsInitialized) {
            rebuildShipBounds();
        }
    }
    private void debugDumpPlotBlockEntities() {
        if (plot == null || !(level() instanceof ServerLevel serverLevel)) return;

        int total = 0;

        for (ShipPlotChunk chunk : plot.getAllChunks()) {
            for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
                total++;

                BlockState state = be.getBlockState();
                String listenerInfo = "нет";

                if (state.getBlock() instanceof EntityBlock entityBlock) {
                    GameEventListener listener = entityBlock.getListener(serverLevel, be);
                    if (listener != null) {
                        listenerInfo = listener.getClass().getName()
                                + " mode=" + listener.getDeliveryMode()
                                + " radius=" + listener.getListenerRadius();
                    }
                }

            }
        }

    }
    private void tickVibrationSystems() {
        if (plot == null || !(level() instanceof ServerLevel)) return;

        for (ShipPlotChunk chunk : plot.getAllChunks()) {
            for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
                if (be.isRemoved() || !(be instanceof VibrationSystem vs)) continue;

                VibrationSystem.Data data = vs.getVibrationData();
                boolean hadVibration = data.getCurrentVibration() != null;

                VibrationSystem.Ticker.tick(
                        level(),
                        data,
                        new PlotVibrationUser(vs.getVibrationUser())
                );

                boolean hasVibration = data.getCurrentVibration() != null;
            }
        }
    }
    @Override
    public void tick() {
        beginShipBoundsTick();
        super.tick();

        if (level().isClientSide) {
            if (lerpSteps > 0) {
                double f = 1.0 / lerpSteps;
                setPos(getX() + (lerpX - getX()) * f,
                        getY() + (lerpY - getY()) * f,
                        getZ() + (lerpZ - getZ()) * f);
                lerpSteps--;
            }

            yawO = yaw;
            if (yawSteps > 0) {
                yaw += Mth.wrapDegrees(yawTarget - yaw) / yawSteps;
                yawSteps--;
            }

            rebuildShipBounds();
            return;
        }

        tickPilotDrive();

        if (turnSpeed != 0.0F) {
            setShipYaw(yaw + turnSpeed);
        }

        tickBuoyancy();
        updatePilotPositionServer();
        tickDripstones();
        tickVibrationSystems();
        tickPilotDrive();

        flushSync();
        flushBlockEntitySync();
    }
    private void updatePilotPositionServer() {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }

        Optional<UUID> pilotId = entityData.get(PILOT_UUID);

        if (pilotId.isEmpty()) {
            return;
        }

        for (ServerPlayer player : serverLevel.players()) {
            if (player.getUUID().equals(pilotId.get())) {
                updatePilotPosition(player);
                return;
            }
        }
    }
    private int dripstoneTickCounter = 0;

    public void applyServerBlockEntity(
            BlockPos local,
            CompoundTag tag
    ) {
        if (plot == null || !plot.canHold(local)) {
            return;
        }

        BlockPos plotPos = plot.toPlot(local);

        plot.ensureChunksAround(plotPos);

        ShipPlotChunk chunk = plot.getOrCreateChunk(
                plotPos.getX() >> 4,
                plotPos.getZ() >> 4
        );

        BlockState state = chunk.getBlockState(plotPos);

        if (!state.hasBlockEntity()) {
            return;
        }

        // Если BlockEntity ещё не создана, создаём её.
        BlockEntity be = chunk.getBlockEntity(
                plotPos,
                LevelChunk.EntityCreationType.IMMEDIATE
        );

        if (be == null || be.isRemoved()) {
            return;
        }

        // Загружаем актуальные серверные данные.
        be.loadWithComponents(
                tag.copy(),
                level().registryAccess()
        );
    }

    /**
     * В plot'е нет случайных тиков, поэтому капельник наполняет котёл здесь.
     * setShipBlock — обычный ванильный setBlock, пакет клиентам уходит автоматически.
     */
    private void tickDripstones() {
        if (++dripstoneTickCounter < 20) return; // раз в секунду
        dripstoneTickCounter = 0;

        for (ShipBlock shipBlock : new ArrayList<>(blocks.values())) {
            if (!(shipBlock.state().getBlock() instanceof PointedDripstoneBlock)) continue;
            BlockPos pos = shipBlock.pos();

            BlockState above = getShipBlockState(pos.above());
            FluidState fluid = above.getFluidState();
            if (fluid.isEmpty()) continue;

            BlockState below = getShipBlockState(pos.below());
            if (!(below.getBlock() instanceof CauldronBlock)) continue;

            if (fluid.is(FluidTags.WATER) && below.is(Blocks.CAULDRON)) {
                setShipBlock(pos.below(), Blocks.WATER_CAULDRON.defaultBlockState()
                        .setValue(LayeredCauldronBlock.LEVEL, 3));
            }
        }
    }

    private void tickBuoyancy() {
        AABB box = getWorldShipBounds();

        double waterSurface = findWaterSurface(box);
        Vec3 velocity = getDeltaMovement();

        if (Double.isNaN(waterSurface)) {
            velocity = velocity.add(0.0, -GRAVITY, 0.0);
        } else {
            double targetY = waterSurface - SUBMERGE_DEPTH;
            double difference = targetY - box.minY;

            double acceleration = difference * FLOAT_STRENGTH - velocity.y * VERTICAL_DAMPING;
            acceleration = Math.max(-MAX_VERTICAL_ACCELERATION,
                    Math.min(MAX_VERTICAL_ACCELERATION, acceleration));

            velocity = velocity.add(0.0, acceleration, 0.0);
        }

        velocity = new Vec3(velocity.x * HORIZONTAL_DAMPING, velocity.y, velocity.z * HORIZONTAL_DAMPING);

        setDeltaMovement(velocity);
        move(MoverType.SELF, velocity);
        rebuildShipBounds();
    }

    private double findWaterSurface(AABB box) {
        int minX = (int) Math.floor(box.minX);
        int maxX = (int) Math.floor(box.maxX - 0.001);
        int minZ = (int) Math.floor(box.minZ);
        int maxZ = (int) Math.floor(box.maxZ - 0.001);
        int minY = (int) Math.floor(box.minY - 1.0);
        int maxY = (int) Math.floor(box.minY + 1.0);

        double surfaceSum = 0.0;
        int waterColumns = 0;
        int totalColumns = 0;

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                totalColumns++;

                for (int y = minY; y <= maxY; y++) {
                    BlockPos pos = new BlockPos(x, y, z);

                    if (!level().getFluidState(pos).is(FluidTags.WATER)) continue;

                    while (level().getFluidState(pos.above()).is(FluidTags.WATER)) {
                        pos = pos.above();
                    }

                    surfaceSum += pos.getY() + level().getFluidState(pos).getHeight(level(), pos);
                    waterColumns++;
                    break;
                }
            }
        }

        if (totalColumns == 0 || waterColumns == 0) return Double.NaN;
        if ((double) waterColumns / totalColumns < MIN_WATER_COVERAGE) return Double.NaN;

        return surfaceSum / waterColumns;
    }

    // ---------------------------------------------------------------- синхронизация и сохранение

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(YAW, 0.0F);
        builder.define(HELM_WHEEL, BlockPos.ZERO);
        builder.define(PILOT_UUID, Optional.empty());
    }
    public boolean isPilot(Player player) {
        return entityData.get(PILOT_UUID)
                .filter(player.getUUID()::equals)
                .isPresent();
    }
    @Nullable
    public static ShipEntity findPilotingShip(Player player) {
        for (ShipPlot plot : ShipPlotManager.get(player.level()).getAllPlots()) {
            ShipEntity ship = plot.getShip();

            if (ship != null &&
                    !ship.isRemoved() &&
                    ship.isPilot(player)) {
                return ship;
            }
        }

        return null;
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        CompoundTag tag = new CompoundTag();
        addAdditionalSaveData(tag);
        buf.writeNbt(tag);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        if (tag != null) readAdditionalSaveData(tag);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        ListTag blockList = new ListTag();
        RegistryOps<net.minecraft.nbt.Tag> ops =
                RegistryOps.create(NbtOps.INSTANCE, level().registryAccess());

        for (ShipBlock block : blocks.values()) {
            CompoundTag blockTag = new CompoundTag();
            blockTag.putInt("x", block.pos().getX());
            blockTag.putInt("y", block.pos().getY());
            blockTag.putInt("z", block.pos().getZ());

            BlockState.CODEC.encodeStart(ops, block.state())
                    .result()
                    .ifPresent(stateTag -> blockTag.put("state", stateTag));

            BlockEntity blockEntity = getShipBlockEntity(block.pos());
            if (blockEntity != null) {
                blockTag.put("block_entity", blockEntity.saveWithFullMetadata(level().registryAccess()));
            }
            blockList.add(blockTag);
        }

        tag.putDouble("pivotX", pivot.x);
        tag.putDouble("pivotY", pivot.y);
        tag.putDouble("pivotZ", pivot.z);
        tag.put("blocks", blockList);
        tag.putFloat("yaw", yaw);

        if (plot != null) {
            tag.putInt("plotIndex", plot.getIndex());
            tag.putInt("plotOffsetX", plot.getOffsetX());
            tag.putInt("plotOffsetZ", plot.getOffsetZ());
        }
    }
    private static int lightBlock(BlockState s) {
        return s.isAir() ? 0 : s.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }
    // публичные геттеры (рядом с getShipBlockLight)
    public int getShipBlockLightExact(BlockPos local) {
        if (lightDirty) recomputeLight();
        return blockLight.get(local.asLong());
    }

    public int getShipSkyLight(BlockPos local) {
        return skyLight.get(local, blocks, minBlock, maxBlock);
    }
    /** Уровень блочного света (0..15) для рендера блока: максимум по самой клетке и соседям. */
    public int getShipBlockLight(BlockPos local) {
        if (lightDirty) recomputeLight();
        if (blockLight.isEmpty()) return 0;

        int max = blockLight.get(local.asLong());
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (Direction d : DIRECTIONS) {
            max = Math.max(max, blockLight.get(m.setWithOffset(local, d).asLong()));
        }
        return max;
    }

    private void recomputeLight() {
        lightDirty = false;
        blockLight.clear();

        ArrayDeque<Long> queue = new ArrayDeque<>();
        for (ShipBlock b : blocks.values()) {
            int emission = b.state().getLightEmission();
            if (emission > 0) {
                long key = b.pos().asLong();
                blockLight.put(key, (byte) emission);
                queue.add(key);
            }
        }

        BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty()) {
            long cur = queue.poll();
            int level = blockLight.get(cur);
            if (level <= 1) continue;

            for (Direction d : DIRECTIONS) {
                n.set(BlockPos.getX(cur) + d.getStepX(),
                        BlockPos.getY(cur) + d.getStepY(),
                        BlockPos.getZ(cur) + d.getStepZ());

                ShipBlock neighbor = blocks.get(n);
                int opacity = neighbor == null ? 0 : lightBlock(neighbor.state());
                int next = level - Math.max(1, opacity);

                long key = n.asLong();
                if (next > blockLight.get(key)) {
                    blockLight.put(key, (byte) next);
                    queue.add(key);
                }
            }
        }
    }
    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        lastSyncedBlockEntities.clear();
        lightDirty = true;
        detachPlot();
        blocks.clear();
        collisionBoxes = null;

        record Loaded(BlockPos pos, BlockState state, CompoundTag blockEntityData) {}

        List<Loaded> loaded = new ArrayList<>();
        ListTag blockList = tag.getList("blocks", CompoundTag.TAG_COMPOUND);
        RegistryOps<net.minecraft.nbt.Tag> ops =
                RegistryOps.create(NbtOps.INSTANCE, level().registryAccess());

        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

        for (int i = 0; i < blockList.size(); i++) {
            CompoundTag blockTag = blockList.getCompound(i);

            BlockPos pos = new BlockPos(blockTag.getInt("x"), blockTag.getInt("y"), blockTag.getInt("z"));

            BlockState state = Blocks.AIR.defaultBlockState();
            if (blockTag.contains("state")) {
                state = BlockState.CODEC.parse(ops, blockTag.get("state")).result().orElse(state);
            }
            if (state.isAir()) continue;

            CompoundTag blockEntityData = blockTag.contains("block_entity", CompoundTag.TAG_COMPOUND)
                    ? blockTag.getCompound("block_entity").copy()
                    : null;

            loaded.add(new Loaded(pos, state, blockEntityData));

            minX = Math.min(minX, pos.getX());
            maxX = Math.max(maxX, pos.getX());
            minZ = Math.min(minZ, pos.getZ());
            maxZ = Math.max(maxZ, pos.getZ());
        }

        if (!loaded.isEmpty()) {
            if (tag.contains("plotIndex") && tag.contains("plotOffsetX")) {
                int index = tag.getInt("plotIndex");

                if (level() instanceof ServerLevel serverLevel) {
                    ShipPlotAllocator.get(serverLevel.getServer()).markUsed(index);
                }

                attachPlot(index, tag.getInt("plotOffsetX"), tag.getInt("plotOffsetZ"));
            } else {
                // Корабль, сохранённый до появления plot'ов: выделяем plot при первой загрузке.
                allocatePlot(Math.floorDiv(minX + maxX, 2), Math.floorDiv(minZ + maxZ, 2));
            }
        }

        bulkEditing = true;
        try {
            for (Loaded block : loaded) {
                placeRaw(block.pos(), block.state(), block.blockEntityData());
            }
        } finally {
            bulkEditing = false;
        }

        float savedYaw = tag.getFloat("yaw");
        yaw = yawO = savedYaw;
        entityData.set(YAW, savedYaw);

        recalculateBounds();
        if (tag.contains("pivotX")) {
            pivot = new Vec3(tag.getDouble("pivotX"), tag.getDouble("pivotY"), tag.getDouble("pivotZ"));
        } else {
            resetPivot();
        }
        refreshDimensions();
        rebuildShipBounds();
    }

    @Override
    public boolean isInvisible() {
        return true;
    }

    public record ShipBlock(BlockPos pos, BlockState state, CompoundTag blockEntityData) {
        public ShipBlock {
            pos = pos.immutable();
            blockEntityData = blockEntityData == null ? null : blockEntityData.copy();
        }
    }
}