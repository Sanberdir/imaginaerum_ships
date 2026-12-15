package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** Общее хранилище состояния сущностей, отслеживаемых на кораблях. */
public final class ShipCollisionState {

    private static final Map<Entity, TrackingState> CLIENT =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final Map<Entity, TrackingState> SERVER =
            Collections.synchronizedMap(new WeakHashMap<>());

    private ShipCollisionState() {}

    public static final class TrackingState {
        int shipId;
        double animationDistance;
        int animationTick = Integer.MIN_VALUE;

        // Точка привязки в локальной системе корабля.
        Vec3 localPosition;

        // Положение точки привязки в мире при последнем обновлении.
        Vec3 worldAnchor;

        float shipYaw;
        int lastCarryTick = Integer.MIN_VALUE;
        double stepProgress;
    }

    private static Map<Entity, TrackingState> states(Entity entity) {
        return entity.level().isClientSide ? CLIENT : SERVER;
    }

    public static TrackingState get(Entity entity) {
        Map<Entity, TrackingState> map = states(entity);
        synchronized (map) {
            return map.get(entity);
        }
    }

    public static void put(Entity entity, TrackingState state) {
        Map<Entity, TrackingState> map = states(entity);
        synchronized (map) {
            map.put(entity, state);
        }
    }

    /** Атомарно получает состояние и помечает перенос в текущем тике. */
    public static TrackingState claimCarryTick(Entity entity) {
        Map<Entity, TrackingState> map = states(entity);
        synchronized (map) {
            TrackingState state = map.get(entity);
            if (state == null || state.lastCarryTick == entity.tickCount) {
                return null;
            }
            state.lastCarryTick = entity.tickCount;
            return state;
        }
    }

    public static void remove(Entity entity) {
        Map<Entity, TrackingState> map = states(entity);
        synchronized (map) {
            map.remove(entity);
        }
    }

    public static ShipEntity getShip(Entity entity, TrackingState state) {
        if (state == null) return null;

        Entity parent = entity.level().getEntity(state.shipId);
        if (!(parent instanceof ShipEntity ship) || ship.isRemoved()) {
            return null;
        }

        return ship;
    }
}
