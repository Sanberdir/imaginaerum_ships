package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/**
 * Свет для блоков, лежащих в plot'е корабля.
 *
 * Plot-чанки не зарегистрированы в ChunkMap, поэтому ванильный световой движок
 * для них ничего осмысленного не считает. Растения же спрашивают свет у Level
 * (getRawBrightness / getMaxLocalRawBrightness / canSeeSky), и все эти запросы
 * сходятся в LightEngine.getLightValue — туда и подключается LightEngineMixin.
 *
 * BLOCK: свет от источников корабля (факелы, лава, светокамень...).
 * SKY:   min(небо внутри корабля, небо мира в реальной точке, где сейчас стоит блок).
 *        Первое учитывает палубы и навесы корабля, второе — пещеры, мосты, воду.
 *
 * Ночь и гроза вычитаются потребителем (amount в getRawBrightness), как в ваниле.
 */
public final class ShipPlotLight {

    private ShipPlotLight() {}

    /**
     * @return уровень света 0..15 или -1, если позиция не принадлежит живому кораблю
     *         (тогда остаётся ванильное поведение).
     */
    public static int get(Level level, LightLayer layer, BlockPos plotPos) {
        ShipPlot plot = ShipPlotManager.get(level)
                .plotAtChunk(plotPos.getX() >> 4, plotPos.getZ() >> 4);
        if (plot == null) return -1;

        ShipEntity ship = plot.getShip();
        if (ship.isRemoved()) return -1;

        BlockPos local = plot.toLocal(plotPos);

        return layer == LightLayer.BLOCK
                ? ship.getShipBlockLightExact(local)
                : ship.getShipSkyLight(local);
    }
}