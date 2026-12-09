package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Невидимый прямоугольный кусок коллизии корабля. */
public class ShipCollisionPart extends Entity {

    private static final EntityDataAccessor<Integer> PARENT_ID =
            SynchedEntityData.defineId(ShipCollisionPart.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> LOCAL_MIN =
            SynchedEntityData.defineId(ShipCollisionPart.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> SIZE =
            SynchedEntityData.defineId(ShipCollisionPart.class, EntityDataSerializers.VECTOR3);

    public ShipCollisionPart(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /** localBox — коробка в локальных координатах корабля (как у блоков в ShipBlock.pos). */
    public void init(ShipEntity ship, AABB localBox) {
        entityData.set(PARENT_ID, ship.getId());
        entityData.set(LOCAL_MIN, new Vector3f(
                (float) localBox.minX, (float) localBox.minY, (float) localBox.minZ));
        entityData.set(SIZE, new Vector3f(
                (float) localBox.getXsize(), (float) localBox.getYsize(), (float) localBox.getZsize()));
        followShip(ship);
    }

    private void followShip(ShipEntity ship) {
        Vector3f min = entityData.get(LOCAL_MIN);
        Vector3f size = entityData.get(SIZE);
        Vec3 pivot = ship.getPivot();

        // Позиция части = центр её основания
        setPos(ship.getX() - pivot.x + min.x + size.x / 2.0,
                ship.getY() - pivot.y + min.y,
                ship.getZ() - pivot.z + min.z + size.z / 2.0);
    }

    @Override
    public void tick() {
        Entity parent = level().getEntity(entityData.get(PARENT_ID));

        if (!(parent instanceof ShipEntity ship) || ship.isRemoved()) {
            if (!level().isClientSide) discard();
            return;
        }
        // Работает и на клиенте, чтобы часть не отставала от корабля
        followShip(ship);
    }

    @Override
    protected AABB makeBoundingBox() {
        Vector3f s = entityData.get(SIZE);
        Vec3 p = position();
        return new AABB(p.x - s.x / 2.0, p.y, p.z - s.z / 2.0,
                p.x + s.x / 2.0, p.y + s.y, p.z + s.z / 2.0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SIZE.equals(key) || LOCAL_MIN.equals(key)) {
            setBoundingBox(makeBoundingBox());
        }
    }

    @Override public boolean canBeCollidedWith() { return true; }   // по ней можно ходить
    @Override public boolean isPickable()        { return false; }  // луч/клики проходят сквозь
    @Override public boolean isPushable()        { return false; }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(PARENT_ID, -1);
        builder.define(LOCAL_MIN, new Vector3f());
        builder.define(SIZE, new Vector3f(1, 1, 1));
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}