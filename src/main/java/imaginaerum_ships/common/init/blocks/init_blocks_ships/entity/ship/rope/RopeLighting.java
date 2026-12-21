
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;

import net.minecraft.core.BlockPos;

import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;


final class RopeLighting {

    private RopeLighting() {}


    static int getPackedLight(
            ClientLevel level,
            ShipEntity ship,
            Vec3 worldPosition
    ) {
        // -----------------------------------------------------
        // SHIP LIGHT
        // -----------------------------------------------------

        if (ship != null
                && !ship.isRemoved()
                && ship.getPlot() != null) {

            BlockPos localPos = BlockPos.containing(
                    ship.worldToLocal(worldPosition)
            );

            int blockLight =
                    ship.getShipBlockLight(localPos);

            int skyLight =
                    ship.getShipSkyLight(localPos);

            return LightTexture.pack(
                    blockLight,
                    skyLight
            );
        }

        // -----------------------------------------------------
        // NORMAL WORLD LIGHT
        // -----------------------------------------------------

        BlockPos pos =
                BlockPos.containing(worldPosition);

        return LightTexture.pack(
                level.getBrightness(LightLayer.BLOCK, pos),
                level.getBrightness(LightLayer.SKY, pos)
        );
    }
}
