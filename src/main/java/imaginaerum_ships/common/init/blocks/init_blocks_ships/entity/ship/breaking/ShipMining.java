
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

public final class ShipMining {

    private ShipMining() {}

    /**
     * Прогресс разрушения за один игровой тик.
     * Использует стандартные формулы Minecraft.
     */
    public static float getDestroyProgress(
            Player player,
            ShipEntity ship,
            BlockPos localPos
    ) {
        BlockState state = ship.getShipBlockState(localPos);

        if (state.isAir()) {
            return 0.0F;
        }

        ShipBlockGetter getter = new ShipBlockGetter(ship);

        float destroySpeed = state.getDestroySpeed(getter, localPos);

        // Неразрушаемый блок.
        if (destroySpeed < 0.0F) {
            return 0.0F;
        }

        // Блок с нулевой прочностью (культуры, цветы и т. п.)
        // должен разрушаться мгновенно.
        if (destroySpeed == 0.0F) {
            return 1.0F;
        }

        float progress = state.getDestroyProgress(
                player,
                getter,
                localPos
        );

        // Защита от Infinity и NaN.
        if (Float.isNaN(progress) || progress <= 0.0F) {
            return 0.0F;
        }

        if (Float.isInfinite(progress)) {
            return 1.0F;
        }

        return Math.min(progress, 1.0F);
    }

    /**
     * Проверка возможности получения дропа.
     */
    public static boolean canHarvest(
            Player player,
            ShipEntity ship,
            BlockPos localPos
    ) {
        BlockState state = ship.getShipBlockState(localPos);

        return !state.isAir()
                && player.hasCorrectToolForDrops(state);
    }
}
