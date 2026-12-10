package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.BitSet;

/**
 * Какие plot-индексы заняты. Хранится в данных оверворлда, поэтому индексы
 * уникальны для всех измерений (корабль может сменить измерение и сохранить свой индекс).
 * Занятый индекс остаётся занятым, пока корабль выгружен из мира.
 */
public final class ShipPlotAllocator extends SavedData {

    private static final String NAME = "imaginaerum_ship_plots";

    private final BitSet used;

    private ShipPlotAllocator(BitSet used) {
        this.used = used;
    }

    public static ShipPlotAllocator get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(
                        () -> new ShipPlotAllocator(new BitSet()),
                        ShipPlotAllocator::load,
                        null),
                NAME);
    }

    private static ShipPlotAllocator load(CompoundTag tag, HolderLookup.Provider registries) {
        return new ShipPlotAllocator(BitSet.valueOf(tag.getLongArray("used")));
    }

    public synchronized int allocate() {
        int index = used.nextClearBit(0);

        if (index >= ShipPlotManager.MAX_PLOTS) {
            throw new IllegalStateException("No free ship plots left");
        }

        used.set(index);
        setDirty();
        return index;
    }

    /** Для кораблей, загруженных с диска: на случай повреждённого файла индексов. */
    public synchronized void markUsed(int index) {
        if (!used.get(index)) {
            used.set(index);
            setDirty();
        }
    }

    public synchronized void free(int index) {
        if (used.get(index)) {
            used.clear(index);
            setDirty();
        }
    }

    @Override
    public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLongArray("used", used.toLongArray());
        return tag;
    }
}