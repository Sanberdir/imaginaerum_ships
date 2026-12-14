package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

/**
 * Небесный свет ВНУТРИ корабля, в локальных координатах.
 *
 * Считается так же, как в ваниле: столбец без непрозрачных блоков даёт 15,
 * дальше свет растекается в стороны/вниз с затуханием. Область расчёта шире
 * корабля на 1 блок по X/Z, поэтому «открытое небо» по краям палубы — источник света.
 *
 * Свет мира снаружи сюда НЕ входит: его добавляет {@link ShipPlotLight}.
 * Пересчёт ленивый: только когда кто-то спросил свет после изменения блоков.
 */
public final class ShipSkyLight {

    private static final Direction[] DIRECTIONS = Direction.values();

    private final Long2ByteOpenHashMap light = new Long2ByteOpenHashMap();
    private boolean dirty = true;

    public void markDirty() {
        dirty = true;
    }

    public int get(BlockPos local,
                   Map<BlockPos, ShipEntity.ShipBlock> blocks,
                   BlockPos min,
                   BlockPos max) {
        if (blocks.isEmpty()) return 15;

        // Вне области расчёта — открытое небо.
        if (local.getX() < min.getX() - 1 || local.getX() > max.getX() + 1
                || local.getZ() < min.getZ() - 1 || local.getZ() > max.getZ() + 1
                || local.getY() < min.getY() || local.getY() > max.getY()) {
            return 15;
        }

        if (dirty) recompute(blocks, min, max);

        return light.get(local.asLong());
    }

    private static int opacity(BlockState state) {
        return state.isAir() ? 0 : state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    private void recompute(Map<BlockPos, ShipEntity.ShipBlock> blocks, BlockPos min, BlockPos max) {
        dirty = false;
        light.clear();

        final int x0 = min.getX() - 1, x1 = max.getX() + 1;
        final int z0 = min.getZ() - 1, z1 = max.getZ() + 1;
        final int y0 = min.getY(), y1 = max.getY();

        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

        // 1. Свет сверху вниз по каждому столбцу.
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int level = 15;

                for (int y = y1; y >= y0 && level > 0; y--) {
                    ShipEntity.ShipBlock block = blocks.get(m.set(x, y, z));
                    level = Math.max(0, level - (block == null ? 0 : opacity(block.state())));

                    if (level > 0) {
                        long key = m.asLong();
                        light.put(key, (byte) level);
                        queue.enqueue(key);
                    }
                }
            }
        }

        // 2. Растекание в стороны и вниз (затухание минимум 1 за блок).
        while (!queue.isEmpty()) {
            long cur = queue.dequeueLong();
            int curLevel = light.get(cur);
            if (curLevel <= 1) continue;

            int cx = BlockPos.getX(cur);
            int cy = BlockPos.getY(cur);
            int cz = BlockPos.getZ(cur);

            for (Direction d : DIRECTIONS) {
                int nx = cx + d.getStepX();
                int ny = cy + d.getStepY();
                int nz = cz + d.getStepZ();

                if (nx < x0 || nx > x1 || nz < z0 || nz > z1 || ny < y0 || ny > y1) continue;

                ShipEntity.ShipBlock neighbor = blocks.get(m.set(nx, ny, nz));
                int op = neighbor == null ? 0 : opacity(neighbor.state());
                int next = curLevel - Math.max(1, op);

                long key = m.asLong();
                if (next > light.get(key)) {
                    light.put(key, (byte) next);
                    queue.enqueue(key);
                }
            }
        }
    }
}