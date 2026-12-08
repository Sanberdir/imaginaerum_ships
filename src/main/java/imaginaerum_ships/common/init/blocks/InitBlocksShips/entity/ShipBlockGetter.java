package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ShipEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

public final class ShipBlockGetter implements BlockGetter {
    private final ShipEntity ship;

    public ShipBlockGetter(ShipEntity ship) { this.ship = ship; }

    @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
    @Override public BlockState getBlockState(BlockPos pos) { return ship.getShipBlockState(pos); }
    @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override public int getHeight() { return 1024; }
    @Override public int getMinBuildHeight() { return -512; }
}