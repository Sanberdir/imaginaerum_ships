package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking;

import net.minecraft.core.BlockPos;

import java.util.HashMap;
import java.util.Map;

public final class ShipMiningVisuals {

    private static final Map<Key, Integer> STAGES = new HashMap<>();

    private ShipMiningVisuals() {}

    public static void setStage(int shipId, BlockPos pos, int stage) {
        Key key = new Key(shipId, pos.immutable());

        if (stage < 0) {
            STAGES.remove(key);
            return;
        }

        STAGES.put(key, Math.min(9, stage));
    }

    public static int getStage(int shipId, BlockPos pos) {
        return STAGES.getOrDefault(
                new Key(shipId, pos),
                -1
        );
    }

    public static void clear() {
        STAGES.clear();
    }

    private record Key(int shipId, BlockPos pos) {}
}