package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * На сервере Level.addParticle ничего не делает: частицы существуют только на клиенте.
 * Код блоков и предметов, который вызывает addParticle без проверки стороны, на корабле
 * выполняется только на сервере, поэтому его частицы пропадают.
 *
 * Если позиция лежит в plot'е корабля, превращаем вызов в обычный пакет частицы
 * (count = 0: смещения в пакете читаются как точная скорость).
 */
public final class ShipServerParticles {

    private ShipServerParticles() {}

    public static void relay(Level level, ParticleOptions options,
                             double x, double y, double z, double xd, double yd, double zd) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        if (ShipRegistry.findByPlotPos(serverLevel, x, z) == null) return;

        serverLevel.sendParticles(options, x, y, z, 0, xd, yd, zd, 1.0);
    }
}