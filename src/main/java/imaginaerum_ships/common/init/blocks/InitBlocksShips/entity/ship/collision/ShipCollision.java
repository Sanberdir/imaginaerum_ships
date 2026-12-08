package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship.collision;

import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship.ShipEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ручная коллизия сущностей с вращающимся кораблём.
 * Вызывается в конце тика сущности, до отправки позиции на сервер.
 */
public final class ShipCollision {

    private static final double EPS = 1.0E-4;
    private static final double SEARCH_RADIUS = 32.0;

    private static final class State {
        int shipId;
        Vec3 local;        // позиция ног в локальных координатах корабля
        float yaw;         // yaw корабля на конец прошлого тика
        boolean grounded;  // стояла ли сущность на корабле
    }

    // Клиент и сервер в одной JVM используют одинаковые id, поэтому карты раздельные
    private static final Map<Integer, State> CLIENT = new ConcurrentHashMap<>();
    private static final Map<Integer, State> SERVER = new ConcurrentHashMap<>();

    private ShipCollision() {}

    public static void process(Entity e) {
        Level level = e.level();
        boolean doCarry = level.isClientSide;
        Map<Integer, State> states = level.isClientSide ? CLIENT : SERVER;
        State st = states.get(e.getId());

        // 1. Перенос вместе с кораблём: куда сдвинулась точка, на которой стояли
        if (doCarry && st != null && st.grounded
                && level.getEntity(st.shipId) instanceof ShipEntity carrier
                && !carrier.isRemoved()) {
            Vec3 now = carrier.localToWorld(st.local);
            e.setPos(e.getX() + now.x - e.xo,
                    e.getY() + now.y - e.yo,
                    e.getZ() + now.z - e.zo);

            float dYaw = carrier.getShipYaw() - st.yaw;
            e.setYRot(e.getYRot() + dYaw);
            if (e instanceof LivingEntity le) {
                le.yHeadRot += dYaw;
                le.yBodyRot += dYaw;
            }
        }

        // 2. Выталкивание из коробок корабля
        ShipEntity hit = null;
        boolean grounded = false;

        for (ShipEntity ship : level.getEntitiesOfClass(ShipEntity.class, e.getBoundingBox().inflate(SEARCH_RADIUS))) {
            if (!ship.getWorldShipBounds().inflate(0.5).intersects(e.getBoundingBox())) continue;

            boolean same = st != null && st.shipId == ship.getId();
            grounded = resolve(e, ship, same ? st.local : null, same && st.grounded);
            hit = ship;
            break;
        }

        if (hit == null) {
            states.remove(e.getId());
            return;
        }

        State ns = new State();
        ns.shipId = hit.getId();
        ns.local = hit.worldToLocal(e.position());
        ns.yaw = hit.getShipYaw();
        ns.grounded = grounded;
        states.put(e.getId(), ns);
    }

    /**
     * Сущность считается боксом в локальных осях корабля (для вращения это приближение).
     * @return true, если сущность стоит на корабле.
     */
    private static boolean resolve(Entity e, ShipEntity ship, Vec3 prevLocal, boolean wasGrounded) {
        double hw = e.getBbWidth() / 2.0;
        double h = e.getBbHeight();

        Vec3 p = ship.worldToLocal(e.position());
        AABB prev = prevLocal == null ? null : box(prevLocal, hw, h);

        boolean grounded = false;
        boolean changed = false;

        for (int pass = 0; pass < 4; pass++) {
            AABB me = box(p, hw, h);
            boolean moved = false;

            for (AABB b : ship.getCollisionBoxes()) {
                if (!me.intersects(b)) continue;

                double dx = 0, dy = 0, dz = 0;

                if (prev != null && prev.minY >= b.maxY - EPS) {
                    dy = b.maxY - me.minY;                       // приземление сверху
                } else if (prev != null && prev.maxY <= b.minY + EPS) {
                    dy = b.minY - me.maxY;                       // удар головой
                } else {
                    double up = b.maxY - me.minY;
                    if (up <= e.maxUpStep() + EPS && (wasGrounded || grounded)) {
                        dy = up;                                 // ступенька
                    } else {
                        double px = b.maxX - me.minX, nx = me.maxX - b.minX;
                        double pz = b.maxZ - me.minZ, nz = me.maxZ - b.minZ;
                        if (Math.min(px, nx) <= Math.min(pz, nz)) dx = px < nx ? px : -nx;
                        else dz = pz < nz ? pz : -nz;
                    }
                }

                p = p.add(dx, dy, dz);
                me = me.move(dx, dy, dz);
                if (dy > 0) grounded = true;
                moved = true;
            }

            if (!moved) break;
            changed = true;
        }

        if (changed) {
            Vec3 w = ship.localToWorld(p);
            e.setPos(w.x, w.y, w.z);
        }

        Vec3 motion = e.getDeltaMovement();
        if (grounded) {
            e.setOnGround(true);
            e.resetFallDistance();
            if (motion.y < 0) e.setDeltaMovement(motion.x, 0.0, motion.z);
        } else if (changed && motion.y > 0 && p.y + h > 0) {
            // удар головой о потолок гасит прыжок
            if (prev != null && prev.maxY <= p.y + h + EPS) { /* нужно только если ударились */ }
        }

        return grounded;
    }

    private static AABB box(Vec3 p, double hw, double h) {
        return new AABB(p.x - hw, p.y, p.z - hw, p.x + hw, p.y + h, p.z + hw);
    }
}