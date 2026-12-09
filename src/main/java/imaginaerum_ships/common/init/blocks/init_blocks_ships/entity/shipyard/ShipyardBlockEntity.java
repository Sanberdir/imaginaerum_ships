package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.shipyard;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.InitBlockEntitiesShips;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class ShipyardBlockEntity extends BlockEntity {
    /** Позиции верфей, загруженных на клиенте */
    public static final Set<BlockPos> CLIENT_SHIPYARDS = ConcurrentHashMap.newKeySet();

    public ShipyardBlockEntity(BlockPos pos, BlockState state) {
        super(InitBlockEntitiesShips.SHIPYARD.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) {
            CLIENT_SHIPYARDS.add(worldPosition.immutable());
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide) {
            CLIENT_SHIPYARDS.remove(worldPosition);
        }
    }
}