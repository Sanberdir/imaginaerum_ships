package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Реестр «плотов» (plot) кораблей в одном Level (отдельный экземпляр на сервере и на клиенте).
 *
 * Plot — это область настоящих чанков, очень далеко от обычного мира. В ней лежат блоки корабля.
 * Благодаря этому все ванильные механики (updateShape, use, block entity, setBlock...) работают
 * с блоками корабля как с обычными. Level.getChunk для этой области перехватывается миксином
 * (см. LevelMixin), поэтому чанки сервера и генерация мира сюда не заходят.
 *
 * Сетка: PLOTS_PER_ROW x PLOTS_PER_ROW плотов, каждый PLOT_CHUNKS x PLOT_CHUNKS чанков.
 */
public final class ShipPlotManager {

    /** Начало региона плотов, в чанках (16 000 000 блоков — внутри границ мира ±30 000 000). */
    public static final int ORIGIN_CHUNK = 1_000_000;
    public static final int PLOT_CHUNKS = 32;
    public static final int PLOTS_PER_ROW = 256;
    public static final int MAX_PLOTS = PLOTS_PER_ROW * PLOTS_PER_ROW;

    private static final int REGION_CHUNKS = PLOT_CHUNKS * PLOTS_PER_ROW;
    private static final int MAX_EMPTY_CACHE = 2048;

    private final Level level;
    private final Map<Integer, ShipPlot> plots = new ConcurrentHashMap<>();
    private final Map<Long, EmptyLevelChunk> emptyChunks = new ConcurrentHashMap<>();

    public ShipPlotManager(Level level) {
        this.level = level;
    }

    public static ShipPlotManager get(Level level) {
        return ((ShipPlotHolder) level).imaginaerum$getShipPlots();
    }
    public java.util.Collection<ShipPlot> getAllPlots() {
        return plots.values();
    }
    // ------------------------------------------------------------ геометрия сетки

    /** Быстрая проверка (два сравнения) — вызывается на каждый Level.getChunk. */
    public static boolean inRegion(int chunkX, int chunkZ) {
        return chunkX >= ORIGIN_CHUNK && chunkX < ORIGIN_CHUNK + REGION_CHUNKS
                && chunkZ >= ORIGIN_CHUNK && chunkZ < ORIGIN_CHUNK + REGION_CHUNKS;
    }

    public static int originChunkX(int index) {
        return ORIGIN_CHUNK + (index % PLOTS_PER_ROW) * PLOT_CHUNKS;
    }

    public static int originChunkZ(int index) {
        return ORIGIN_CHUNK + (index / PLOTS_PER_ROW) * PLOT_CHUNKS;
    }

    private static int indexAtChunk(int chunkX, int chunkZ) {
        int px = (chunkX - ORIGIN_CHUNK) / PLOT_CHUNKS;
        int pz = (chunkZ - ORIGIN_CHUNK) / PLOT_CHUNKS;
        return pz * PLOTS_PER_ROW + px;
    }

    // ------------------------------------------------------------ регистрация

    public void register(ShipPlot plot) {
        ShipPlot previous = plots.put(plot.getIndex(), plot);
        if (previous != null && previous != plot) previous.clear();
    }

    public void unregister(ShipPlot plot) {
        plots.remove(plot.getIndex(), plot);
    }

    @Nullable
    public ShipPlot plotAtChunk(int chunkX, int chunkZ) {
        if (!inRegion(chunkX, chunkZ)) return null;
        return plots.get(indexAtChunk(chunkX, chunkZ));
    }

    // ------------------------------------------------------------ доступ из миксинов

    /** Чанк региона: настоящий чанк плота или пустой (никогда не null, мир не грузится и не генерируется). */
    public ChunkAccess getChunkInRegion(int chunkX, int chunkZ) {
        ShipPlot plot = plotAtChunk(chunkX, chunkZ);

        if (plot != null) {
            LevelChunk chunk = plot.getChunk(chunkX, chunkZ);
            if (chunk != null) return chunk;
        }

        return emptyChunk(chunkX, chunkZ);
    }

    private ChunkAccess emptyChunk(int chunkX, int chunkZ) {
        if (emptyChunks.size() > MAX_EMPTY_CACHE) emptyChunks.clear();

        return emptyChunks.computeIfAbsent(ChunkPos.asLong(chunkX, chunkZ), key -> {
            Holder<Biome> plains = level.registryAccess()
                    .registryOrThrow(Registries.BIOME)
                    .getHolderOrThrow(Biomes.PLAINS);
            return new EmptyLevelChunk(level, new ChunkPos(chunkX, chunkZ), plains);
        });
    }

    /** Plot, внутри которого находится точка (или null). */
    @Nullable
    public static ShipPlot findPlot(Level level, double x, double z) {
        int chunkX = Mth.floor(x) >> 4;
        int chunkZ = Mth.floor(z) >> 4;

        if (!inRegion(chunkX, chunkZ)) return null;

        return get(level).plotAtChunk(chunkX, chunkZ);
    }

    /**
     * Переводит точку из координат plot'а в мировые координаты.
     * null — точка не в plot'е живого корабля (используют миксины звуков).
     */
    @Nullable
    public static Vec3 plotToWorld(Level level, double x, double y, double z) {
        ShipPlot plot = findPlot(level, x, z);
        if (plot == null) return null;

        ShipEntity ship = plot.getShip();

        if (ship == null || ship.isRemoved()) {
            return null;
        }
        return ship.plotToWorld(new Vec3(x, y, z));
    }
}