package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEventListener;
import net.minecraft.world.level.gameevent.GameEventListenerRegistry;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Доставка game events (вибраций) между миром и plot'ами кораблей. */
public final class ShipGameEvents {

    private static final boolean DEBUG = true;

    /** Защита от рекурсии, когда мы сами зовём ванильный диспетчер. Сервер однопоточный. */
    private static boolean bypass;

    private record Pending(GameEventListener listener, double distSqr) {}

    private ShipGameEvents() {}



    private static String eventName(Holder<GameEvent> event) {
        return event.unwrapKey()
                .map(key -> key.location().toString())
                .orElse("unknown");
    }

    private static String fmt(Vec3 v) {
        return String.format("(%.2f, %.2f, %.2f)", v.x, v.y, v.z);
    }
    private static String describe(GameEventListener listener) {
        return listener.getClass().getName()
                + " mode=" + listener.getDeliveryMode()
                + " radius=" + listener.getListenerRadius()
                + " source=" + listener.getListenerSource();
    }
    /** @return true — ванильный диспетчер вызывать не нужно (событие обработано здесь). */
    public static boolean post(ServerLevel level, Holder<GameEvent> event,
                               Vec3 pos, GameEvent.Context context) {
        if (bypass) return false;

        ShipPlot owner = findOwner(level, pos);

        // Событие в мире: ваниль обработает мир, мы добавляем корабли рядом.
        if (owner == null) {

            deliverToShips(level, event, pos, context, null);
            return false;
        }


        deliverToPlot(level, owner, event, pos, context);

        ShipEntity ship = owner.getShip();
        if (ship == null || ship.isRemoved()) {
            return true;
        }

        // Дальше — в мир и на соседние корабли (уберите, если не нужно).
        Vec3 worldPos = ship.plotToWorld(pos);

        bypass = true;
        try {
            level.gameEvent(event, worldPos, context);
        } finally {
            bypass = false;
        }
        deliverToShips(level, event, worldPos, context, owner);

        return true; // ванильный диспетчер по plot-координатам не нужен
    }

    private static ShipPlot findOwner(ServerLevel level, Vec3 pos) {
        return ShipPlotManager.findPlot(level, pos.x, pos.z);
    }

    private static void deliverToShips(ServerLevel level, Holder<GameEvent> event, Vec3 worldPos,
                                       GameEvent.Context context, ShipPlot except) {
        int radius = event.value().notificationRadius();
        AABB area = new AABB(worldPos, worldPos).inflate(radius);

        List<ShipEntity> ships = ShipRegistry.intersecting(level, area);
        if (ships.isEmpty()) {

            return;
        }

        for (ShipEntity ship : ships) {
            ShipPlot plot = ship.getPlot();

            if (ship.isRemoved() || plot == null) {
                continue;
            }
            if (plot == except) continue;

            Vec3 plotPos = ship.worldToPlot(worldPos);
            boolean inside = plot.containsPlotPos(BlockPos.containing(plotPos));

            // Не выходим за область plot'а, чтобы окклюзия не полезла в чужие чанки.
            if (!inside) continue;

            deliverToPlot(level, plot, event, plotPos, context);
        }
    }
    private static void explainAdjacentChunks(ServerLevel level, BlockPos sensorPos,
                                              VibrationSystem.User user) {
        ChunkPos center = new ChunkPos(sensorPos);
        int missing = 0;
        int notTicking = 0;

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int cx = center.x + dx;
                int cz = center.z + dz;

                if (level.getChunkSource().getChunkNow(cx, cz) == null) missing++;
                if (!level.shouldTickBlocksAt(ChunkPos.asLong(cx, cz))) notTicking++;
            }
        }

    }
    private static void explainRejection(ServerLevel level, Vec3 listenerPos, Holder<GameEvent> event,
                                         GameEvent.Context context, Vec3 eventPos) {
        BlockPos sensorPos = BlockPos.containing(listenerPos);
        BlockState state = level.getBlockState(sensorPos);
        BlockEntity be = level.getBlockEntity(sensorPos);




        if (!(be instanceof VibrationSystem vs)) {
            return;
        }

        VibrationSystem.Data data = vs.getVibrationData();
        VibrationSystem.User user = vs.getVibrationUser();


        explainAdjacentChunks(level, sensorPos, user);

    }
    /** Копия логики GameEventDispatcher.post, но по чанкам plot'а. */
    private static void deliverToPlot(ServerLevel level, ShipPlot plot, Holder<GameEvent> event,
                                      Vec3 pos, GameEvent.Context context) {
        int r = event.value().notificationRadius();
        BlockPos bp = BlockPos.containing(pos);

        int minX = SectionPos.blockToSectionCoord(bp.getX() - r);
        int maxX = SectionPos.blockToSectionCoord(bp.getX() + r);
        int minY = SectionPos.blockToSectionCoord(bp.getY() - r);
        int maxY = SectionPos.blockToSectionCoord(bp.getY() + r);
        int minZ = SectionPos.blockToSectionCoord(bp.getZ() - r);
        int maxZ = SectionPos.blockToSectionCoord(bp.getZ() + r);

        List<Pending> byDistance = new ArrayList<>();
        int[] visited = {0};

        GameEventListenerRegistry.ListenerVisitor visitor = (listener, listenerPos) -> {
            visited[0]++;


            if (listener.getDeliveryMode() == GameEventListener.DeliveryMode.BY_DISTANCE) {
                byDistance.add(new Pending(listener, listenerPos.distanceToSqr(pos)));
                return;
            }

            boolean accepted = listener.handleGameEvent(level, event, context, pos);

            if (!accepted) {
                explainRejection(level, listenerPos, event, context, pos);
            }
        };

        int chunksFound = 0;
        int chunksTotal = 0;

        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                chunksTotal++;

                ShipPlotChunk chunk = plot.getChunk(cx, cz);
                if (chunk == null) continue;
                chunksFound++;

                for (int cy = minY; cy <= maxY; cy++) {
                    chunk.getListenerRegistry(cy).visitInRangeListeners(event, pos, context, visitor);
                }
            }
        }
        byDistance.sort(Comparator.comparingDouble(Pending::distSqr));

    }
}