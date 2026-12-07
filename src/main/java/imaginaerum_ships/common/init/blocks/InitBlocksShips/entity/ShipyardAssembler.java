package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.InitBlocksShips;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.area_ships.ShipyardArea;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.custom.ShipyardBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import java.util.ArrayList;
import java.util.List;

/**
 * Собирает блоки из области верфи в Sable sub-level (физическую сущность).
 * Вызывать ТОЛЬКО на серверном потоке.
 */
public final class ShipyardAssembler {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Защита от случайной сборки гигантской области. */
    public static final int MAX_BLOCKS = 16384;
    private static final double EPS = 1.0E-4;

    public enum Result {
        SUCCESS, NOT_SHIPYARD, NOT_LOADED, NO_BLOCKS, TOO_MANY_BLOCKS, FAILED;

        public Component message() {
            return Component.translatable("message.imaginaerum_ships.shipyard." + name().toLowerCase());
        }
    }

    private ShipyardAssembler() {}

    public static Result assemble(ServerLevel level, BlockPos yardPos) {
        BlockState yard = level.getBlockState(yardPos);
        if (!yard.is(InitBlocksShips.SHIPYARD.get())) return Result.NOT_SHIPYARD;

        // 1. Область верфи -> целочисленные границы блоков (включительно)
        AABB area = ShipyardArea.getBox(yardPos, yard.getValue(ShipyardBlock.FACING));
        BlockPos min = BlockPos.containing(area.minX + EPS, area.minY + EPS, area.minZ + EPS);
        BlockPos max = new BlockPos(
                Mth.ceil(area.maxX - EPS) - 1,
                Mth.ceil(area.maxY - EPS) - 1,
                Mth.ceil(area.maxZ - EPS) - 1);

        if (!level.hasChunksAt(min, max)) return Result.NOT_LOADED;

        // 2. Собираем блоки
        Vec3 center = area.getCenter();
        List<BlockPos> blocks = new ArrayList<>();
        BlockPos anchor = null;
        double bestDist = Double.MAX_VALUE;

        for (BlockPos p : BlockPos.betweenClosed(min, max)) {
            BlockState state = level.getBlockState(p);
            if (!canAssemble(level, p, state, yardPos)) continue;

            if (blocks.size() >= MAX_BLOCKS) return Result.TOO_MANY_BLOCKS;

            BlockPos pos = p.immutable(); // betweenClosed переиспользует один и тот же объект!
            blocks.add(pos);

            // Якорь ОБЯЗАН быть одним из переносимых блоков -> берём ближайший к центру области
            double d = pos.distToCenterSqr(center);
            if (d < bestDist) { bestDist = d; anchor = pos; }
        }

        if (blocks.isEmpty() || anchor == null) return Result.NO_BLOCKS;
        try {
            BoundingBox3i bounds = BoundingBox3i.from(blocks);

            // Создаём физический корабль.
            ServerSubLevel subLevel =
                    SubLevelAssemblyHelper.assembleBlocks(
                            level,
                            anchor,
                            blocks,
                            bounds
                    );

            CompoundTag shipData = new CompoundTag();
            shipData.putBoolean("imaginaerum_ships_ship", true);
            shipData.putBoolean("floating_ship", true);
            shipData.putDouble("draft", 0.25);
            subLevel.setUserDataTag(shipData);

            LOGGER.info(
                    "Shipyard {} assembled {} blocks into sub-level {}",
                    yardPos,
                    blocks.size(),
                    subLevel
            );

            return Result.SUCCESS;

        } catch (RuntimeException e) {
            LOGGER.error("Shipyard {} failed to assemble", yardPos, e);
            return Result.FAILED;
        }
    }

    /** Какие блоки НЕ берём в корабль. Здесь можно добавить свой чёрный список / тег. */
    private static boolean canAssemble(ServerLevel level, BlockPos pos, BlockState state, BlockPos yardPos) {
        if (state.isAir()) return false;
        if (pos.equals(yardPos)) return false;                      // сама верфь остаётся в мире
        if (state.getBlock() instanceof LiquidBlock) return false;   // чистая вода/лава
        if (state.getDestroySpeed(level, pos) < 0) return false;     // бедрок и прочее неразрушаемое
        return true;
    }
}
