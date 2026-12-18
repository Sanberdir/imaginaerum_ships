package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Область настоящих чанков, принадлежащая одному кораблю.
 *
 * Координаты корабля («локальные», как в ShipBlock.pos и в рендерере) переводятся
 * в координаты plot'а простым сдвигом по X/Z. Y не меняется.
 */
public final class ShipPlot {

    private final Level level;
    private final ShipEntity ship;
    private final int index;
    private final int offsetX;
    private final int offsetZ;

    private final int minChunkX;
    private final int minChunkZ;

    private final Map<Long, ShipPlotChunk> chunks = new ConcurrentHashMap<>();
    private long lastTickedGameTime = Long.MIN_VALUE;
    public boolean containsPlotPos(BlockPos plotPos) {
        return ownsChunk(plotPos.getX() >> 4, plotPos.getZ() >> 4);
    }
    /**
     * Гарантирует не более одного обновления за игровой тик.
     */
    public boolean beginTick() {
        long gameTime = level.getGameTime();

        if (lastTickedGameTime == gameTime) {
            return false;
        }

        lastTickedGameTime = gameTime;
        return true;
    }
    public ShipPlot(Level level, ShipEntity ship, int index, int offsetX, int offsetZ) {
        this.level = level;
        this.ship = ship;
        this.index = index;
        this.offsetX = offsetX;
        this.offsetZ = offsetZ;
        this.minChunkX = ShipPlotManager.originChunkX(index);
        this.minChunkZ = ShipPlotManager.originChunkZ(index);
    }

    /** Сдвиг по X, при котором локальный центр корабля попадает в центр plot'а. */
    public static int centeredOffsetX(int index, int localCenterX) {
        return ShipPlotManager.originChunkX(index) * 16 + ShipPlotManager.PLOT_CHUNKS * 8 - localCenterX;
    }

    public static int centeredOffsetZ(int index, int localCenterZ) {
        return ShipPlotManager.originChunkZ(index) * 16 + ShipPlotManager.PLOT_CHUNKS * 8 - localCenterZ;
    }

    public int getIndex() { return index; }
    public int getOffsetX() { return offsetX; }
    public int getOffsetZ() { return offsetZ; }
    public ShipEntity getShip() { return ship; }

    // ------------------------------------------------------------ координаты
    public java.util.Collection<ShipPlotChunk> getAllChunks() {
        return chunks.values();
    }
    public BlockPos toPlot(BlockPos local) {
        return new BlockPos(local.getX() + offsetX, local.getY(), local.getZ() + offsetZ);
    }

    public BlockPos toLocal(BlockPos plot) {
        return new BlockPos(plot.getX() - offsetX, plot.getY(), plot.getZ() - offsetZ);
    }

    public Vec3 toPlot(Vec3 local) {
        return new Vec3(local.x + offsetX, local.y, local.z + offsetZ);
    }

    public Vec3 toLocal(Vec3 plot) {
        return new Vec3(plot.x - offsetX, plot.y, plot.z - offsetZ);
    }

    /** Помещается ли блок в plot с запасом в один чанк по краям (для соседей и освещения). */
    public boolean canHold(BlockPos local) {
        int px = local.getX() + offsetX;
        int pz = local.getZ() + offsetZ;

        int minX = minChunkX * 16 + 16;
        int minZ = minChunkZ * 16 + 16;
        int maxX = (minChunkX + ShipPlotManager.PLOT_CHUNKS) * 16 - 17;
        int maxZ = (minChunkZ + ShipPlotManager.PLOT_CHUNKS) * 16 - 17;

        return px >= minX && px <= maxX && pz >= minZ && pz <= maxZ
                && !level.isOutsideBuildHeight(local.getY());
    }

    // ------------------------------------------------------------ чанки

    private boolean ownsChunk(int chunkX, int chunkZ) {
        return chunkX >= minChunkX && chunkX < minChunkX + ShipPlotManager.PLOT_CHUNKS
                && chunkZ >= minChunkZ && chunkZ < minChunkZ + ShipPlotManager.PLOT_CHUNKS;
    }

    @Nullable
    public ShipPlotChunk getChunk(int chunkX, int chunkZ) {
        return chunks.get(ChunkPos.asLong(chunkX, chunkZ));
    }

    public ShipPlotChunk getOrCreateChunk(int chunkX, int chunkZ) {
        if (!ownsChunk(chunkX, chunkZ)) {
            throw new IllegalArgumentException("Chunk " + chunkX + "," + chunkZ + " is outside plot " + index);
        }

        return chunks.computeIfAbsent(ChunkPos.asLong(chunkX, chunkZ), key -> createChunk(chunkX, chunkZ));
    }

    private ShipPlotChunk createChunk(int chunkX, int chunkZ) {
        Registry<Biome> biomes = level.registryAccess()
                .registryOrThrow(Registries.BIOME);

        LevelChunkSection[] sections = new LevelChunkSection[level.getSectionsCount()];
        for (int i = 0; i < sections.length; i++) {
            sections[i] = new LevelChunkSection(biomes);
        }

        ShipPlotChunk chunk = new ShipPlotChunk(
                level,
                new ChunkPos(chunkX, chunkZ),
                this,
                sections
        );

        chunk.setLoaded(true);

        if (level instanceof ServerLevel serverLevel) {
            chunk.registerTickContainerInLevel(serverLevel);
        }

        return chunk;
    }

    /** Создаёт чанки вокруг блока (±1 блок), чтобы запросы к соседям не попадали в пустой чанк. */
    public void ensureChunksAround(BlockPos plotPos) {
        int minX = (plotPos.getX() - 1) >> 4;
        int maxX = (plotPos.getX() + 1) >> 4;
        int minZ = (plotPos.getZ() - 1) >> 4;
        int maxZ = (plotPos.getZ() + 1) >> 4;

        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                if (ownsChunk(cx, cz)) getOrCreateChunk(cx, cz);
            }
        }
    }

    @Nullable
    public BlockEntity getBlockEntity(BlockPos local) {
        BlockPos p = toPlot(local);
        LevelChunk chunk = getChunk(p.getX() >> 4, p.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockEntity(p);
    }

    /** Блок в plot'е изменился (любым способом: ванильный setBlock, наш код, загрузка). */
    void onBlockChanged(BlockPos plotPos, BlockState state) {
        ship.onPlotBlockChanged(toLocal(plotPos), state);
    }

    /** Освобождает все чанки (корабль удалён или выгружен). */
    public void clear() {
        if (level instanceof ServerLevel serverLevel) {
            for (ShipPlotChunk chunk : chunks.values()) {
                chunk.unregisterTickContainerFromLevel(serverLevel);
            }
        }

        for (ShipPlotChunk chunk : chunks.values()) {
            chunk.clearAllBlockEntities();
            chunk.setLoaded(false);
        }

        chunks.clear();
    }
}