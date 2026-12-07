package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.joml.Vector3d;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID) // GAME bus
public final class ShipBuoyancyController {
    /** На сколько блока корпус погружён в воду. */
    private static final double DRAFT = 0.25;
    /** Вертикаль: скорость сближения (блоков/с на 1 блок ошибки) и макс. скорость. */
    private static final double KP_Y = 10.0, MAX_VY = 2.0;
    /** Доля ошибки скорости, гасимая за тик (0..1). Больше = жёстче. */
    private static final double SERVO_Y = 0.35, SERVO_ROT = 0.30;
    /** Крен/дифферент: рад/с на единицу sin(угла). */
    private static final double KP_ROT = 0.0;
    /** Работаем, только если дно не выше этого над водой (иначе обычная физика/полёт). */
    private static final double CAPTURE_ABOVE = 0.5;
    private static final String SHIP_TAG = "imaginaerum_ships_ship";
    private static final String SHIP_TAG_OLD = "floating_ship";
    private static boolean isFloatable(FluidState fs) {
        return fs.is(FluidTags.WATER) || fs.is(FluidTags.LAVA);
    }
    private static boolean isOurShip(CompoundTag tag) {
        return tag != null && (tag.getBoolean(SHIP_TAG) || tag.getBoolean(SHIP_TAG_OLD));
    }
    private ShipBuoyancyController() {}
    private static final java.util.Map<Object, String> LAST = new java.util.IdentityHashMap<>();

    private static void state(ServerLevel level, Object ship, String s) {
        if (!s.equals(LAST.put(ship, s))) {
            System.out.println("[ShipBuoyancy] t=" + level.getGameTime() + " " + ship + " -> " + s);
        }
    }
    private static final boolean DEBUG = true;
    private static void dbg(ServerLevel level, String msg) {
        if (DEBUG && level.getGameTime() % 20 == 0) {
            System.out.println("[ShipBuoyancy] " + msg);
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;

        var container = SubLevelContainer.getContainer(level);
        if (container == null) { dbg(level, "container == null"); return; }
        var physics = SubLevelPhysicsSystem.get(level);

        int total = 0;
        for (var sl : container.getAllSubLevels()) {
            total++;
            if (!(sl instanceof ServerSubLevel ship)) { dbg(level, "не ServerSubLevel: " + sl); continue; }

            CompoundTag tag = ship.getUserDataTag();
            if (!isOurShip(tag)) {
                dbg(level, "пропуск " + ship + ": нет метки корабля, tag=" + tag);
                continue;
            }


            var handle = physics.getPhysicsHandle(ship);
            if (handle == null || !handle.isValid()) {
                dbg(level, "пропуск " + ship + ": handle=" + handle);
                continue;
            }

            var pose = ship.logicalPose();
            double x = pose.position().x();
            double z = pose.position().z();
            double hullBottomY = ship.boundingBox().minY();

            double waterY = findWaterSurface(level, x, hullBottomY, z);
            if (Double.isNaN(waterY)) {
                dbg(level, "пропуск: воды нет под кораблём x=" + x + " z=" + z + " bottomY=" + hullBottomY);
                continue;
            }
            if (hullBottomY > waterY + CAPTURE_ABOVE) {
                dbg(level, "пропуск: ещё высоко bottomY=" + hullBottomY + " waterY=" + waterY);
                continue;
            }

            // ---- Высота ----
            Vector3d vel = handle.getLinearVelocity(new Vector3d());
            double err = (waterY - DRAFT) - hullBottomY;
            double wantVy = Mth.clamp(KP_Y * err, -MAX_VY, MAX_VY);
            double g = 9.81 / 20.0; // если гравитация Sable стандартная
            double dvy = (wantVy - vel.y) * SERVO_Y + g;

            // ---- Крен/дифферент ----
            Vector3d up = new Vector3d(0, 1, 0);
            pose.orientation().transform(up);
            double wantWx = -KP_ROT * up.z;
            double wantWz =  KP_ROT * up.x;
            Vector3d ang = handle.getAngularVelocity(new Vector3d());
            Vector3d dAng = new Vector3d(
                    (wantWx - ang.x) * SERVO_ROT,
                    0,
                    (wantWz - ang.z) * SERVO_ROT);

            dbg(level, String.format(
                    "РАБОТАЕТ bottomY=%.3f waterY=%.3f err=%.3f vy=%.3f dvy=%.3f | up=(%.3f, %.3f, %.3f) ang=(%.3f, %.3f, %.3f) dAng=(%.3f, %.3f)",
                    hullBottomY, waterY, err, vel.y, dvy,
                    up.x, up.y, up.z, ang.x, ang.y, ang.z, dAng.x, dAng.z));

            handle.addLinearAndAngularVelocity(new Vector3d(0, dvy, 0), dAng);
        }
        dbg(level, "подуровней всего: " + total);
    }

    /** Y верхней поверхности воды в колонке (x,z) около корпуса; NaN, если воды нет. */
    private static double findWaterSurface(ServerLevel level, double x, double aroundY, double z) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(bx, Mth.floor(aroundY) + 2, bz);

        int minY = level.getMinBuildHeight();
        int found = Integer.MIN_VALUE;
        for (int i = 0; i < 10 && p.getY() >= minY; i++, p.move(0, -1, 0)) {
            if (isFloatable(level.getFluidState(p))) { found = p.getY(); break; }   // было WATER
        }
        if (found == Integer.MIN_VALUE) return Double.NaN;

        p.set(bx, found, bz);
        while (isFloatable(level.getFluidState(p.above()))) p.move(0, 1, 0);        // было WATER

        FluidState fs = level.getFluidState(p);
        return p.getY() + fs.getHeight(level, p);
    }
}