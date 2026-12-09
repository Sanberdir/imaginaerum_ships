package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.ShipBlockShapes;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.shapes.fence_gate.FenceGateShapeHandler;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.shipyard.ShipyardStructure;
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
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

import java.util.*;

public class ShipEntity extends Entity implements IEntityWithComplexSpawn {

    private static final EntityDataAccessor<Float> YAW =
            SynchedEntityData.defineId(ShipEntity.class, EntityDataSerializers.FLOAT);

    private static final double SUBMERGE_DEPTH = 0.25;
    private static final double GRAVITY = 0.04;
    private static final double FLOAT_STRENGTH = 0.08;
    private static final double VERTICAL_DAMPING = 0.20;
    private static final double MAX_VERTICAL_ACCELERATION = 0.08;
    private static final double HORIZONTAL_DAMPING = 0.90;
    private static final double MIN_WATER_COVERAGE = 0.25;

    private final Map<BlockPos, ShipBlock> blocks = new LinkedHashMap<>();
    private List<AABB> collisionBoxes;          // кэш, в локальных координатах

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
    }

    // ---------------------------------------------------------------- поворот

    public float getShipYaw()  { return yaw; }
    public float getShipYawO() { return yawO; }
    public void setTurnSpeed(float degPerTick) { this.turnSpeed = degPerTick; }

    private void setShipYaw(float value) {
        yawO = yaw;
        yaw = value;
        entityData.set(YAW, value);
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

    /** Локальные координаты корабля -> мир. Должно совпадать с рендерером. */
    public Vec3 localToWorld(Vec3 l) {
        double r = Math.toRadians(yaw), c = Math.cos(r), s = Math.sin(r);
        double x = l.x - pivot.x, z = l.z - pivot.z;
        return new Vec3(
                getX() + x * c - z * s,
                getY() + l.y - pivot.y,
                getZ() + x * s + z * c);
    }

    /** Мир -> локальные координаты корабля. */
    public Vec3 worldToLocal(Vec3 w) {
        double r = Math.toRadians(yaw), c = Math.cos(r), s = Math.sin(r);
        double dx = w.x - getX(), dz = w.z - getZ();
        return new Vec3(
                dx * c + dz * s + pivot.x,
                w.y - getY() + pivot.y,
                -dx * s + dz * c + pivot.z);
    }

    // ---------------------------------------------------------------- данные

    public Vec3 getPivot() { return pivot; }
    public int getBlockCount() { return blockCount; }
    public BlockPos getMinBlock() { return minBlock; }
    public BlockPos getMaxBlock() { return maxBlock; }

    public Collection<ShipBlock> getBlocks() {
        return Collections.unmodifiableCollection(blocks.values());
    }

    public void setShipStructure(ShipyardStructure structure) {
        blocks.clear();

        if (structure != null && !structure.isEmpty()) {
            for (ShipyardStructure.CollectedBlock block : structure.blocks()) {
                blocks.put(block.pos(), new ShipBlock(block.pos(), block.state(), block.blockEntityData()));
            }
        }

        recalculateBounds();
        resetPivot();
        refreshDimensions();
    }
    private void resetPivot() {
        pivot = blocks.isEmpty() ? Vec3.ZERO : new Vec3(
                (minBlock.getX() + maxBlock.getX() + 1) / 2.0,
                minBlock.getY(),
                (minBlock.getZ() + maxBlock.getZ() + 1) / 2.0);
    }


    public AABB getLocalShipBounds() {
        return new AABB(
                minBlock.getX(), minBlock.getY(), minBlock.getZ(),
                maxBlock.getX() + 1.0, maxBlock.getY() + 1.0, maxBlock.getZ() + 1.0);
    }

    /** Осевой бокс, описанный вокруг повёрнутого корабля. */
    public AABB getWorldShipBounds() {
        AABB l = getLocalShipBounds();
        double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;

        double[][] corners = {
                {l.minX, l.minZ}, {l.maxX, l.minZ}, {l.maxX, l.maxZ}, {l.minX, l.maxZ}
        };
        for (double[] c : corners) {
            Vec3 w = localToWorld(new Vec3(c[0], l.minY, c[1]));
            minX = Math.min(minX, w.x);
            maxX = Math.max(maxX, w.x);
            minZ = Math.min(minZ, w.z);
            maxZ = Math.max(maxZ, w.z);
        }
        double y = getY() + l.minY - pivot.y;
        return new AABB(minX, y, minZ, maxX, y + l.getYsize(), maxZ);
    }

    private void recalculateBounds() {
        blockCount = blocks.size();
        collisionBoxes = null;

        if (blocks.isEmpty()) {
            minBlock = BlockPos.ZERO;
            maxBlock = BlockPos.ZERO;
            pivot = Vec3.ZERO;
            return;
        }

        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

        for (ShipBlock block : blocks.values()) {
            BlockPos pos = block.pos();
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }

        minBlock = new BlockPos(minX, minY, minZ);
        maxBlock = new BlockPos(maxX, maxY, maxZ);
        pivot = new Vec3((minX + maxX + 1) / 2.0, minY, (minZ + maxZ + 1) / 2.0);
    }
    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.scalable(1.0F, 1.0F);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getWorldShipBounds().inflate(1.0);
    }
    public BlockState getShipBlockState(BlockPos pos) {
        ShipBlock b = blocks.get(pos);
        return b == null ? Blocks.AIR.defaultBlockState() : b.state();
    }
// В классе ShipEntity

    public InteractionResult interact(Player player, InteractionHand hand, Vec3 hitVec) {
        // 1. Преобразуем мировые координаты в локальные
        Vec3 localHit = worldToLocal(hitVec);
        BlockPos localPos = BlockPos.containing(localHit);

        // 2. Получаем состояние блока
        BlockState state = getShipBlockState(localPos);
        if (state.isAir()) {
            return InteractionResult.PASS;
        }

        // 3. Ищем подходящий обработчик формы
        //    (можно вынести логику поиска в отдельный метод, как в ShipBlockShapes)
        if (state.getBlock() instanceof FenceGateBlock) {
            // Создаём BlockHitResult (можно упростить, если не нужен)
            BlockHitResult hitResult = new BlockHitResult(localHit, Direction.getNearest(localHit.x, localHit.y, localHit.z), localPos, false);
            return FenceGateShapeHandler.INSTANCE.onUse(this, localPos, player, hand, hitResult);
        }

        // 4. Здесь можно добавить обработку других интерактивных блоков (двери, кнопки и т.д.)

        return InteractionResult.PASS;
    }
    public void setShipBlock(BlockPos pos, BlockState state) {
        Vec3 oldPivot = pivot;

        if (state.isAir()) {
            blocks.remove(pos);
        } else {
            blocks.put(pos.immutable(), new ShipBlock(pos, state, null));
        }

        recalculateBounds();

        if (!blocks.isEmpty()) {
            pivot = oldPivot;
        }

        refreshDimensions();

        // Ступеньки подстраивают форму под соседей (одинаково на сервере и клиенте).
        ShipBlockShapes.updateAround(this, pos);
    }

    /** Меняет только состояние блока (форма ступеньки). Границы не пересчитываются, block entity сохраняется. */
   public void replaceShipBlockState(BlockPos pos, BlockState state) {
        ShipBlock old = blocks.get(pos);
        if (old == null || old.state().equals(state)) return;

        blocks.put(pos.immutable(), new ShipBlock(pos, state, old.blockEntityData()));
        collisionBoxes = null;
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
    public void tick() {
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
            return;
        }

        if (turnSpeed != 0.0F) {
            setShipYaw(yaw + turnSpeed);
        }
        tickBuoyancy();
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

            if (block.blockEntityData() != null) {
                blockTag.put("block_entity", block.blockEntityData().copy());
            }
            blockList.add(blockTag);
        }
        tag.putDouble("pivotX", pivot.x);
        tag.putDouble("pivotY", pivot.y);
        tag.putDouble("pivotZ", pivot.z);
        tag.put("blocks", blockList);
        tag.putFloat("yaw", yaw);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        blocks.clear();

        ListTag blockList = tag.getList("blocks", CompoundTag.TAG_COMPOUND);
        RegistryOps<net.minecraft.nbt.Tag> ops =
                RegistryOps.create(NbtOps.INSTANCE, level().registryAccess());

        for (int i = 0; i < blockList.size(); i++) {
            CompoundTag blockTag = blockList.getCompound(i);

            BlockPos pos = new BlockPos(blockTag.getInt("x"), blockTag.getInt("y"), blockTag.getInt("z"));

            BlockState state = Blocks.AIR.defaultBlockState();
            if (blockTag.contains("state")) {
                state = BlockState.CODEC.parse(ops, blockTag.get("state")).result().orElse(state);
            }

            CompoundTag blockEntityData = blockTag.contains("block_entity", CompoundTag.TAG_COMPOUND)
                    ? blockTag.getCompound("block_entity").copy()
                    : null;

            blocks.put(pos, new ShipBlock(pos, state, blockEntityData));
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