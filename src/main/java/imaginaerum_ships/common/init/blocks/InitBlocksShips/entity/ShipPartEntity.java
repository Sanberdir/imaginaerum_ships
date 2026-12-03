package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

public class ShipPartEntity extends Entity implements IEntityWithComplexSpawn {
    private int shipId = -1;
    private double lx, ly, lz;      // центр коробки относительно угла корабля
    private float sx, sy, sz;       // размеры коробки

    public ShipPartEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public void init(int shipId, AABB local) {
        this.shipId = shipId;
        lx = (local.minX + local.maxX) / 2; ly = (local.minY + local.maxY) / 2; lz = (local.minZ + local.maxZ) / 2;
        sx = (float) local.getXsize(); sy = (float) local.getYsize(); sz = (float) local.getZsize();
        setBoundingBox(makeBoundingBox());
    }

    public int getShipId() { return shipId; }

    public void follow(Entity ship) {
        setPos(ship.getX() + lx, ship.getY() + ly, ship.getZ() + lz);
    }

    /** Позиция сущности = центр коробки */
    @Override
    protected AABB makeBoundingBox() {
        return new AABB(getX() - sx / 2.0, getY() - sy / 2.0, getZ() - sz / 2.0,
                getX() + sx / 2.0, getY() + sy / 2.0, getZ() + sz / 2.0);
    }

    @Override public boolean canBeCollidedWith() { return true; }
    @Override public boolean isPickable() { return false; }

    @Override
    public void tick() {
        if (!level().isClientSide) {
            Entity ship = level().getEntity(shipId);
            if (!(ship instanceof ShipEntity) || ship.isRemoved()) discard();
        }
    }
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(shipId);
        buf.writeDouble(lx); buf.writeDouble(ly); buf.writeDouble(lz);
        buf.writeFloat(sx); buf.writeFloat(sy); buf.writeFloat(sz);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        shipId = buf.readVarInt();
        lx = buf.readDouble(); ly = buf.readDouble(); lz = buf.readDouble();
        sx = buf.readFloat(); sy = buf.readFloat(); sz = buf.readFloat();
        setBoundingBox(makeBoundingBox());
    }
}