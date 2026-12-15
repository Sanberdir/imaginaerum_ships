package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Корабли каждого Level (отдельно клиентский и серверный: в одиночной игре они живут в одной JVM)
 * и быстрый поиск корабля по точке в его plot'е.
 *
 * Нужен всему, что получает «позицию в plot'е» и должно понять, какому кораблю она принадлежит:
 * рассылка частиц/событий на сервере и перенос частиц в мир на клиенте.
 */
@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public final class ShipRegistry {

    private static final Map<Level, CopyOnWriteArrayList<ShipEntity>> SHIPS = new ConcurrentHashMap<>();

    private ShipRegistry() {}

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof ShipEntity ship) {
            SHIPS.computeIfAbsent(event.getLevel(), level -> new CopyOnWriteArrayList<>()).addIfAbsent(ship);
        }
    }
    @Nullable
    public static ShipEntity findByUUID(Level level, java.util.UUID uuid) {
        List<ShipEntity> list = SHIPS.get(level);
        if (list == null || list.isEmpty()) return null;

        for (ShipEntity ship : list) {
            if (!ship.isRemoved() && ship.getUUID().equals(uuid)) {
                return ship;
            }
        }

        return null;
    }
    public static List<ShipEntity> intersecting(Level level, AABB bounds) {
        List<ShipEntity> registered = SHIPS.get(level);

        if (registered == null || registered.isEmpty()) {
            return List.of();
        }

        List<ShipEntity> result = new ArrayList<>();

        for (ShipEntity ship : registered) {
            if (ship.isRemoved()) {
                continue;
            }

            if (ship.getSweptShipBounds().intersects(bounds)) {
                result.add(ship);
            }
        }

        return result;
    }
    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (!(event.getEntity() instanceof ShipEntity ship)) return;

        List<ShipEntity> list = SHIPS.get(event.getLevel());
        if (list != null) list.remove(ship);
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        SHIPS.remove(event.getLevel());
    }

    /** Корабли данного уровня (может быть пустым списком). */
    public static List<ShipEntity> ships(Level level) {
        List<ShipEntity> list = SHIPS.get(level);
        return list == null ? List.of() : list;
    }

    /** Корабль, в чьём plot'е лежит точка (X/Z в координатах plot'а), или null, если это обычный мир. */
    @Nullable
    public static ShipEntity findByPlotPos(Level level, double x, double z) {
        List<ShipEntity> list = SHIPS.get(level);
        if (list == null || list.isEmpty()) return null;

        int chunkX = Mth.floor(x) >> 4;
        int chunkZ = Mth.floor(z) >> 4;

        for (ShipEntity ship : list) {
            ShipPlot plot = ship.getPlot();
            if (plot != null && plot.getChunk(chunkX, chunkZ) != null) return ship;
        }
        return null;
    }
}