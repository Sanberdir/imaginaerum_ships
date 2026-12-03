package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

public class ShipEntity extends Entity implements IEntityWithComplexSpawn {
    public static final int MAX_SIZE = 32;
    private static final double DRAFT = 1.0;
    private static final double MAX_SPEED = 0.05;
    private static final double BOB = 0;
    // клиентская трещина (рисуется в рендере)
    public BlockPos crackPos;
    public int crackStage = -1;
    private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
    private int sizeX, sizeY, sizeZ;
    private boolean partsSpawned;
    private double prevY = Double.NaN;

    public ShipEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }
    private final Map<BlockPos, CompoundTag> blockEntities = new LinkedHashMap<>();

    public CompoundTag getBlockEntityData(BlockPos local) { return blockEntities.get(local); }

    public void setBlockEntityData(BlockPos local, CompoundTag tag) {
        if (tag == null) blockEntities.remove(local);
        else blockEntities.put(local, tag);
    }

    /** Удалить блок без пересчёта размеров (для кейка) */
    public boolean removeBlockInPlace(BlockPos local) {
        if (level().isClientSide || blocks.remove(local) == null) return false;
        blockEntities.remove(local);
        for (ShipPartEntity p : findParts()) p.discard();
        spawnParts();
        PacketDistributor.sendToPlayersTrackingEntity(this, ShipSyncPayload.of(this));
        return true;
    }
    /** Только сервер: заменить состояния существующих блоков */
    public boolean replaceBlocks(Map<BlockPos, BlockState> changes) {
        if (level().isClientSide) return false;

        for (BlockPos pos : changes.keySet()) {
            if (!blocks.containsKey(pos)) return false;
        }

        for (ShipPartEntity part : findParts()) {
            part.discard();
        }

        for (Map.Entry<BlockPos, BlockState> entry : changes.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState oldState = blocks.get(pos);
            BlockState newState = entry.getValue();

            if (oldState.getBlock() != newState.getBlock()) {
                blockEntities.remove(pos);
            }

            blocks.put(pos, newState);
        }

        spawnParts();

        PacketDistributor.sendToPlayersTrackingEntity(
                this,
                ShipSyncPayload.of(this)
        );

        return true;
    }

    private void shiftBlockEntities(int dx, int dy, int dz) {
        if (blockEntities.isEmpty()) return;

        Map<BlockPos, CompoundTag> shifted = new LinkedHashMap<>();

        for (Map.Entry<BlockPos, CompoundTag> entry : blockEntities.entrySet()) {
            shifted.put(
                    entry.getKey().offset(dx, dy, dz),
                    entry.getValue()
            );
        }

        blockEntities.clear();
        blockEntities.putAll(shifted);
    }

    public boolean applyInteractionChanges(
            Map<BlockPos, BlockState> changes,
            Set<BlockPos> removals
    ) {
        if (level().isClientSide) return false;

        // Сначала проверяем всю операцию, чтобы не получить
        // частично изменённую конструкцию.
        for (BlockPos pos : changes.keySet()) {
            if (!blocks.containsKey(pos)) return false;
            if (removals.contains(pos)) return false;
        }

        for (BlockPos pos : removals) {
            if (!blocks.containsKey(pos)) return false;
        }

        if (changes.isEmpty() && removals.isEmpty()) return false;

        // Удаляем старые коллизионные части один раз.
        for (ShipPartEntity part : findParts()) {
            part.discard();
        }

        // Удаляем блоки и связанные BlockEntity.
        for (BlockPos pos : removals) {
            blocks.remove(pos);
            blockEntities.remove(pos);
        }

        // Применяем новые состояния.
        for (Map.Entry<BlockPos, BlockState> entry : changes.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState newState = entry.getValue();
            BlockState oldState = blocks.get(pos);

            // Если блок заменился на другой тип, старый NBT больше
            // не должен принадлежать новой BlockEntity.
            if (oldState.getBlock() != newState.getBlock()) {
                blockEntities.remove(pos);
            }

            blocks.put(pos, newState);
        }

        if (blocks.isEmpty()) {
            discard();
            return true;
        }

        // Перестраиваем коллизии и отправляем одну синхронизацию.
        spawnParts();

        PacketDistributor.sendToPlayersTrackingEntity(
                this,
                ShipSyncPayload.of(this)
        );

        return true;
    }

    public boolean replaceBlock(BlockPos local, BlockState state) {
        return replaceBlocks(Map.of(local, state));
    }
    /** Только сервер */
    public boolean removeBlock(BlockPos local) {
        if (level().isClientSide || blocks.remove(local) == null) return false;

        blockEntities.remove(local);
        for (ShipPartEntity p : findParts()) p.discard();   // по старым размерам
        if (blocks.isEmpty()) { discard(); return true; }

        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos p : blocks.keySet()) {
            minX = Math.min(minX, p.getX()); maxX = Math.max(maxX, p.getX());
            minY = Math.min(minY, p.getY()); maxY = Math.max(maxY, p.getY());
            minZ = Math.min(minZ, p.getZ()); maxZ = Math.max(maxZ, p.getZ());
        }
        if (minX != 0 || minY != 0 || minZ != 0) {
            Map<BlockPos, BlockState> shifted = new LinkedHashMap<>();
            for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
                shifted.put(e.getKey().offset(-minX, -minY, -minZ), e.getValue());
            }
            blocks.clear();
            blocks.putAll(shifted);

            shiftBlockEntities(-minX, -minY, -minZ);

            setPos(getX() + minX, getY() + minY, getZ() + minZ);
        }
        sizeX = maxX - minX + 1;
        sizeY = maxY - minY + 1;
        sizeZ = maxZ - minZ + 1;
        setBoundingBox(makeBoundingBox());

        spawnParts();
        PacketDistributor.sendToPlayersTrackingEntity(this, ShipSyncPayload.of(this));
        return true;
    }
    public void setBlocks(Map<BlockPos, BlockState> map, int sx, int sy, int sz) {
        blocks.clear();
        blocks.putAll(map);
        sizeX = sx; sizeY = sy; sizeZ = sz;
        setBoundingBox(makeBoundingBox());
    }

    public Map<BlockPos, BlockState> getBlocks() { return blocks; }
    public int getSizeX() { return sizeX; }
    public int getSizeY() { return sizeY; }
    public int getSizeZ() { return sizeZ; }

    @Override
    protected AABB makeBoundingBox() {
        return new AABB(getX() - 0.25, getY(), getZ() - 0.25, getX() + 0.25, getY() + 0.5, getZ() + 0.25);
    }

    /** Полный размер корабля */
    public AABB getShipBox() {
        return new AABB(getX(), getY(), getZ(), getX() + sizeX, getY() + sizeY, getZ() + sizeZ);
    }

    @Override
    public AABB getBoundingBoxForCulling() { return getShipBox(); }

    @Override public boolean isPickable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }

    // ---------------- тик ----------------
    @Override
    public void tick() {
        super.tick();
        boolean client = level().isClientSide;
        if (!client && !partsSpawned) spawnParts();

        double dy = 0;
        if (client) {
            if (Double.isNaN(prevY)) prevY = getY();
            dy = getY() - prevY;
            prevY = getY();
        } else {
            double target = targetY();
            if (!Double.isNaN(target)) {
                dy = Mth.clamp((target - getY()) * 0.1, -MAX_SPEED, MAX_SPEED);
                if (Math.abs(dy) > 1.0E-4) setPos(getX(), getY() + dy, getZ());
                else dy = 0;
            }
        }

        List<ShipPartEntity> parts = findParts();
        for (ShipPartEntity p : parts) p.follow(this);
        if (dy != 0) carry(dy, parts);
    }

    private List<ShipPartEntity> findParts() {
        return level().getEntitiesOfClass(ShipPartEntity.class, getShipBox().inflate(3),
                p -> p.getShipId() == getId());
    }

    private void spawnParts() {
        partsSpawned = true;
        for (AABB box : ShipCollision.boxes(blocks)) {
            ShipPartEntity part = new ShipPartEntity(InitEntitiesShips.SHIP_PART.get(), level());
            part.init(getId(), box);
            part.follow(this);
            level().addFreshEntity(part);
        }
    }

    private double targetY() {
        int x = Mth.floor(getX() + sizeX / 2.0);
        int z = Mth.floor(getZ() + sizeZ / 2.0);
        int base = Mth.floor(getY());
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = base + 3; y >= base - 4; y--) {
            p.set(x, y, z);
            FluidState fs = level().getFluidState(p);
            if (fs.is(FluidTags.WATER)) {
                double surface = y + fs.getHeight(level(), p);
                return surface - DRAFT + Math.sin(tickCount * 0.08) * BOB;
            }
        }
        return Double.NaN;
    }

    private void carry(double dy, List<ShipPartEntity> parts) {
        if (parts.isEmpty()) return;
        boolean client = level().isClientSide;
        AABB zone = getShipBox().inflate(0.5, 0, 0.5).expandTowards(0, 1.5, 0);
        for (Entity e : level().getEntities(this, zone, ent -> !(ent instanceof ShipPartEntity) && ent.onGround())) {
            boolean mine = client ? (e instanceof Player pl && pl.isLocalPlayer()) : !(e instanceof Player);
            if (!mine) continue;
            AABB probe = e.getBoundingBox().expandTowards(0, -0.2, 0);
            for (ShipPartEntity p : parts) {
                if (p.getBoundingBox().intersects(probe)) {
                    e.move(MoverType.SHULKER, new Vec3(0, dy, 0));
                    break;
                }
            }
        }
    }

    // ---------------- добавление блоков ----------------

    /** Можно ли добавить блок в эту ячейку (локальные координаты) */
    public boolean canAdd(BlockPos local) {
        if (blocks.containsKey(local)) return false;
        boolean adjacent = false;
        for (Direction d : Direction.values()) {
            if (blocks.containsKey(local.relative(d))) { adjacent = true; break; }
        }
        if (!adjacent) return false;
        int nsx = Math.max(sizeX - 1, local.getX()) - Math.min(0, local.getX()) + 1;
        int nsy = Math.max(sizeY - 1, local.getY()) - Math.min(0, local.getY()) + 1;
        int nsz = Math.max(sizeZ - 1, local.getZ()) - Math.min(0, local.getZ()) + 1;
        return nsx <= MAX_SIZE && nsy <= MAX_SIZE && nsz <= MAX_SIZE;
    }

    /** Только сервер */
    public boolean addBlock(BlockPos local, BlockState state) {
        if (level().isClientSide || !canAdd(local)) return false;

        int minX = Math.min(0, local.getX()), minY = Math.min(0, local.getY()), minZ = Math.min(0, local.getZ());
        int maxX = Math.max(sizeX - 1, local.getX()), maxY = Math.max(sizeY - 1, local.getY()), maxZ = Math.max(sizeZ - 1, local.getZ());

        for (ShipPartEntity p : findParts()) p.discard();   // по старым размерам

        if (minX != 0 || minY != 0 || minZ != 0) {          // сдвиг точки отсчёта
            Map<BlockPos, BlockState> shifted = new LinkedHashMap<>();
            for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
                shifted.put(e.getKey().offset(-minX, -minY, -minZ), e.getValue());
            }
            blocks.clear();
            blocks.putAll(shifted);

            shiftBlockEntities(-minX, -minY, -minZ);

            local = local.offset(-minX, -minY, -minZ);
            setPos(getX() + minX, getY() + minY, getZ() + minZ);
        }

        blocks.put(local, state);
        sizeX = maxX - minX + 1;
        sizeY = maxY - minY + 1;
        sizeZ = maxZ - minZ + 1;
        setBoundingBox(makeBoundingBox());

        spawnParts();   // сразу, чтобы игрок не провалился на тик
        PacketDistributor.sendToPlayersTrackingEntity(this, ShipSyncPayload.of(this));
        return true;
    }

    /** Клиент: применить состояние от сервера */
    public void applySync(double x, double y, double z, int sx, int sy, int sz, Map<BlockPos, BlockState> map) {
        blocks.clear();
        blocks.putAll(map);
        sizeX = sx; sizeY = sy; sizeZ = sz;
        setPos(x, y, z);
        setOldPosAndRot();
        setBoundingBox(makeBoundingBox());
        prevY = Double.NaN;
    }

    // ---------------- разбор ----------------

    /** Только сервер: вернуть блоки в мир и удалить корабль */
    public void disassemble() {
        if (!(level() instanceof ServerLevel level)) return;
        BlockPos base = BlockPos.containing(getX() + 0.5, getY() + 0.5, getZ() + 0.5);

        for (ShipPartEntity p : findParts()) p.discard();

        for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
            BlockPos wp = base.offset(e.getKey());
            BlockState old = level.getBlockState(wp);
            BlockState s = e.getValue();
            CompoundTag beTag = blockEntities.get(e.getKey());

            if (old.isAir() || old.canBeReplaced()) {
                if (s.hasProperty(BlockStateProperties.WATERLOGGED)) {
                    s = s.setValue(BlockStateProperties.WATERLOGGED, old.getFluidState().is(Fluids.WATER));
                }
                level.setBlock(wp, s, Block.UPDATE_ALL);
                if (beTag != null && level.getBlockEntity(wp) instanceof BlockEntity be) {
                    be.loadWithComponents(beTag.copy(), level.registryAccess());
                    be.setChanged();
                }
            } else {
                for (ItemStack drop : Block.getDrops(s, level, wp, null)) {
                    if (beTag != null && drop.is(s.getBlock().asItem())) {
                        drop.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(beTag.copy()));
                    }
                    Block.popResource(level, wp, drop);
                }
            }
        }
        discard();
    }

    // ---------------- сохранение ----------------
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("SX", sizeX); tag.putInt("SY", sizeY); tag.putInt("SZ", sizeZ);
        ListTag list = new ListTag();
        for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putInt("x", e.getKey().getX()); t.putInt("y", e.getKey().getY()); t.putInt("z", e.getKey().getZ());
            t.put("state", NbtUtils.writeBlockState(e.getValue()));
            list.add(t);
        }
        if (!blockEntities.isEmpty()) {
            ListTag beList = new ListTag();
            for (Map.Entry<BlockPos, CompoundTag> e : blockEntities.entrySet()) {
                CompoundTag t = new CompoundTag();
                t.putInt("x", e.getKey().getX());
                t.putInt("y", e.getKey().getY());
                t.putInt("z", e.getKey().getZ());
                t.put("tag", e.getValue().copy());
                beList.add(t);
            }
            tag.put("BlockEntities", beList);
        }
        tag.put("Blocks", list);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        sizeX = tag.getInt("SX"); sizeY = tag.getInt("SY"); sizeZ = tag.getInt("SZ");
        blocks.clear();
        var lookup = level().holderLookup(Registries.BLOCK);
        for (Tag t : tag.getList("Blocks", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            blocks.put(new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")),
                    NbtUtils.readBlockState(lookup, c.getCompound("state")));
        }
        blockEntities.clear();
        for (Tag t : tag.getList("BlockEntities", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            blockEntities.put(new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")),
                    c.getCompound("tag").copy());
        }
        setBoundingBox(makeBoundingBox());
    }

    // ---------------- появление у клиента ----------------
    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(sizeX); buf.writeVarInt(sizeY); buf.writeVarInt(sizeZ);
        buf.writeVarInt(blocks.size());
        for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
            buf.writeByte(e.getKey().getX()); buf.writeByte(e.getKey().getY()); buf.writeByte(e.getKey().getZ());
            buf.writeVarInt(Block.getId(e.getValue()));
        }
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        sizeX = buf.readVarInt(); sizeY = buf.readVarInt(); sizeZ = buf.readVarInt();
        int n = buf.readVarInt();
        blocks.clear();
        for (int i = 0; i < n; i++) {
            BlockPos p = new BlockPos(buf.readByte(), buf.readByte(), buf.readByte());
            blocks.put(p, Block.stateById(buf.readVarInt()));
        }
        setBoundingBox(makeBoundingBox());
    }
}