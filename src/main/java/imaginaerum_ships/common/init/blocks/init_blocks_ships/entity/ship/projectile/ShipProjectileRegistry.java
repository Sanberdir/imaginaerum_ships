package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.projectile;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.*;

@EventBusSubscriber(
        modid = "imaginaerum_ships",
        bus = EventBusSubscriber.Bus.GAME
)
public final class ShipProjectileRegistry {

    private static final Map<Level, Map<UUID, WeakReference<ShipEntity>>> SHIPS =
            new WeakHashMap<>();

    private ShipProjectileRegistry() {
    }

    // ------------------------------------------------------------
    // Регистрация кораблей
    // ------------------------------------------------------------

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();

        if (!(entity instanceof ShipEntity ship)) {
            return;
        }

        synchronized (SHIPS) {
            SHIPS.computeIfAbsent(event.getLevel(), level -> new HashMap<>())
                    .put(ship.getUUID(), new WeakReference<>(ship));
        }
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();

        if (!(entity instanceof ShipEntity ship)) {
            return;
        }

        synchronized (SHIPS) {
            Map<UUID, WeakReference<ShipEntity>> levelShips =
                    SHIPS.get(event.getLevel());

            if (levelShips == null) {
                return;
            }

            levelShips.remove(ship.getUUID());

            if (levelShips.isEmpty()) {
                SHIPS.remove(event.getLevel());
            }
        }
    }

    // ------------------------------------------------------------
    // Получение кораблей
    // ------------------------------------------------------------

    public static List<ShipEntity> getShips(Level level) {
        synchronized (SHIPS) {
            Map<UUID, WeakReference<ShipEntity>> levelShips = SHIPS.get(level);

            if (levelShips == null) {
                return Collections.emptyList();
            }

            List<ShipEntity> result = new ArrayList<>();
            Iterator<Map.Entry<UUID, WeakReference<ShipEntity>>> iterator =
                    levelShips.entrySet().iterator();

            while (iterator.hasNext()) {
                Map.Entry<UUID, WeakReference<ShipEntity>> entry = iterator.next();

                ShipEntity ship = entry.getValue().get();

                if (ship == null || ship.isRemoved()) {
                    iterator.remove();
                    continue;
                }

                result.add(ship);
            }

            return result;
        }
    }

    @Nullable
    public static ShipEntity getShip(Level level, UUID uuid) {
        synchronized (SHIPS) {
            Map<UUID, WeakReference<ShipEntity>> levelShips = SHIPS.get(level);

            if (levelShips == null) {
                return null;
            }

            WeakReference<ShipEntity> reference = levelShips.get(uuid);

            if (reference == null) {
                return null;
            }

            ShipEntity ship = reference.get();

            if (ship == null || ship.isRemoved()) {
                levelShips.remove(uuid);
                return null;
            }

            return ship;
        }
    }

    /**
     * Находит корабль, которому принадлежит блок в координатах plot.
     */
    @Nullable
    public static ShipEntity findShipForPlotBlock(Level level, BlockPos plotPos) {
        for (ShipEntity ship : getShips(level)) {
            ShipPlot plot = ship.getPlot();

            if (plot == null) {
                continue;
            }

            BlockPos localPos = plot.toLocal(plotPos);

            if (!ship.canHoldBlockAt(localPos)) {
                continue;
            }

            if (!ship.getShipBlockState(localPos).isAir()) {
                return ship;
            }
        }

        return null;
    }
}