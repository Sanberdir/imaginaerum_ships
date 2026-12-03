package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class ShipCollision {

    private ShipCollision() {}

    /**
     * Один AABB на каждый элемент формы коллизии блока.
     * Координаты — локальные для корабля (угол корабля = 0,0,0).
     *
     * @param blocks карта локальных позиций -> состояний
     * @return список локальных AABB
     */
    public static List<AABB> boxes(Map<BlockPos, BlockState> blocks) {
        if (blocks.isEmpty()) return Collections.emptyList();

        List<AABB> result = new ArrayList<>();
        LocalBlockGetter getter = new LocalBlockGetter(blocks);
        CollisionContext ctx = CollisionContext.empty();

        for (Map.Entry<BlockPos, BlockState> entry : blocks.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState state = entry.getValue();

            // Воздух / блоки без коллизии пропускаем сразу
            if (state.isAir()) continue;

            // Полностью закрытые блоки не нужны — их куб никто не заденет
            if (isBuried(blocks, getter, pos)) continue;

            // Форма запрашивается у ЛОКАЛЬНОГО геттера и с ЛОКАЛЬНОЙ позицией,
            // поэтому соединения заборов/стен/шалкеров считаются корректно.
            VoxelShape shape = state.getCollisionShape(getter, pos, ctx);
            if (shape.isEmpty()) continue;

            for (AABB box : shape.toAabbs()) {
                result.add(box.move(pos.getX(), pos.getY(), pos.getZ()));
            }
        }

        return result;
    }

    /**
     * Блок закрыт полными коллизионными блоками со всех шести сторон.
     * Использует локальный геттер, чтобы формы соседей считались
     * в системе координат корабля, а не реального мира.
     */
    private static boolean isBuried(Map<BlockPos, BlockState> blocks,
                                    BlockGetter getter,
                                    BlockPos pos) {
        for (Direction d : Direction.values()) {
            BlockPos n = pos.relative(d);
            BlockState ns = blocks.get(n);
            if (ns == null) return false;                                  // край корабля
            if (!ns.isCollisionShapeFullBlock(getter, n)) return false;    // не полный
        }
        return true;
    }

    /**
     * BlockGetter поверх локальной карты блоков корабля.
     * BE намеренно возвращает null — формы коллизии от них не зависят.
     * Отсутствующие позиции трактуются как воздух (за пределами корабля).
     */
    private static final class LocalBlockGetter implements BlockGetter {

        private final Map<BlockPos, BlockState> blocks;

        private final int minY;
        private final int height;

        LocalBlockGetter(Map<BlockPos, BlockState> blocks) {
            this.blocks = blocks;
            int lo = 0, hi = 0;
            for (BlockPos p : blocks.keySet()) {
                lo = Math.min(lo, p.getY());
                hi = Math.max(hi, p.getY() + 1);
            }
            this.minY = lo - 4;              // запас на запросы соседей
            this.height = (hi - lo) + 8;
        }

        @Override public int getHeight()      { return height; }
        @Override public int getMinBuildHeight() { return minY; }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            BlockState s = blocks.get(pos);
            return s != null ? s : Blocks.AIR.defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            BlockState s = blocks.get(pos);
            return s != null ? s.getFluidState() : Fluids.EMPTY.defaultFluidState();
        }
    }
}