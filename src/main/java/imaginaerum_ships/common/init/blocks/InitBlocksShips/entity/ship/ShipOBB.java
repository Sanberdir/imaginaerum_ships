package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public record ShipOBB(Vec3 center, double halfX, double halfY, double halfZ, float yawDeg) {

    /** Мировая точка -> локальные координаты корабля. */
    public Vec3 toLocal(Vec3 w) {
        double r = Math.toRadians(yawDeg), c = Math.cos(r), s = Math.sin(r);
        double dx = w.x - center.x, dz = w.z - center.z;
        return new Vec3(dx * c + dz * s, w.y - center.y, -dx * s + dz * c);
    }

    public boolean contains(Vec3 w) {
        Vec3 l = toLocal(w);
        return Math.abs(l.x) <= halfX && Math.abs(l.y) <= halfY && Math.abs(l.z) <= halfZ;
    }

    /** SAT по 4 осям (мировые X/Z и локальные X/Z) + проверка по Y. */
    public boolean intersects(AABB box) {
        if (box.maxY <= center.y - halfY || box.minY >= center.y + halfY) return false;

        double r = Math.toRadians(yawDeg), c = Math.cos(r), s = Math.sin(r);
        double ac = Math.abs(c), as = Math.abs(s);

        double bx = (box.minX + box.maxX) / 2 - center.x;
        double bz = (box.minZ + box.maxZ) / 2 - center.z;
        double ex = box.getXsize() / 2, ez = box.getZsize() / 2;

        if (Math.abs(bx) > ex + halfX * ac + halfZ * as) return false;
        if (Math.abs(bz) > ez + halfX * as + halfZ * ac) return false;

        double lx = bx * c + bz * s;
        double lz = -bx * s + bz * c;
        if (Math.abs(lx) > halfX + ex * ac + ez * as) return false;
        if (Math.abs(lz) > halfZ + ex * as + ez * ac) return false;
        return true;
    }
}