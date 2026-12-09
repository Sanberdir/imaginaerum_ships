package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.shipyard;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public record ShipyardStructure(
        BlockPos origin,
        BlockPos min,
        BlockPos max,
        List<CollectedBlock> blocks
) {

    public ShipyardStructure {
        origin = origin.immutable();
        min = min.immutable();
        max = max.immutable();
        blocks = List.copyOf(blocks);
    }

    public record CollectedBlock(
            BlockPos pos,
            BlockState state,
            CompoundTag blockEntityData
    ) {
        public CollectedBlock {
            pos = pos.immutable();

            if (blockEntityData != null) {
                blockEntityData = blockEntityData.copy();
            }
        }
    }

    public int getBlockCount() {
        return blocks.size();
    }

    public boolean isEmpty() {
        return blocks.isEmpty();
    }
}