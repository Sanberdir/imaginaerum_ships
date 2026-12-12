package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.fluid;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class ShipFluids {
    private ShipFluids() {}

    /** Глубина жидкости над ногами сущности в кораблях рядом; -1, если жидкости нет. */
    public static double depthInShips(Level level, AABB box, TagKey<Fluid> tag) {
        double best = -1.0;

        for (ShipPlot plot : ShipPlotManager.get(level).getAllPlots()) {
            ShipEntity ship = plot.getShip();
            if (ship.isRemoved() || !ship.getWorldShipBounds().inflate(0.5).intersects(box)) continue;

            double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
            double maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
            double footY = 0.0;

            double[][] corners = {{box.minX, box.minZ}, {box.maxX, box.minZ},
                    {box.maxX, box.maxZ}, {box.minX, box.maxZ}};
            for (double[] c : corners) {
                Vec3 p = ship.worldToPlot(new Vec3(c[0], box.minY, c[1]));
                minX = Math.min(minX, p.x); maxX = Math.max(maxX, p.x);
                minZ = Math.min(minZ, p.z); maxZ = Math.max(maxZ, p.z);
                footY = p.y;
            }

            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = Mth.floor(minX); x <= Mth.floor(maxX); x++)
                for (int z = Mth.floor(minZ); z <= Mth.floor(maxZ); z++)
                    for (int y = Mth.floor(footY); y <= Mth.floor(footY + box.getYsize()); y++) {
                        pos.set(x, y, z);
                        FluidState fs = level.getFluidState(pos);
                        if (!fs.is(tag)) continue;

                        double surface = y + fs.getHeight(level, pos);
                        if (surface >= footY) best = Math.max(best, surface - footY);
                    }
        }
        return best;
    }
}