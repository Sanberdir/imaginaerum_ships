
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class ShipSoundManager {

    private ShipSoundManager() {}

    /**
     * Переводит позицию звука из координат plot
     * в мировые координаты корабля.
     *
     * @return мировая позиция или null, если точка не принадлежит кораблю.
     */
    @Nullable
    public static Vec3 remap(
            ServerLevel level,
            double x,
            double y,
            double z
    ) {
        ShipPlot plot = ShipPlotManager.findPlot(level, x, z);

        if (plot == null) {
            return null;
        }

        ShipEntity ship = plot.getShip();

        if (ship == null || ship.isRemoved()) {
            return null;
        }

        return ship.plotToWorld(new Vec3(x, y, z));
    }
}
