package imaginaerum_ships.common.init.blocks.init_blocks_ships.custom;

import com.mojang.serialization.MapCodec;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotChunk;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class SteeringWheelBlock extends HorizontalDirectionalBlock {

    public static final MapCodec<SteeringWheelBlock> CODEC =
            simpleCodec(SteeringWheelBlock::new);

    private static final VoxelShape BASE =
            Block.box(4, 0, 4, 12, 1, 12);

    private static final VoxelShape SHAPE_NS =
            Shapes.or(BASE, Block.box(0.5, 1, 6, 15.5, 16, 10));

    private static final VoxelShape SHAPE_EW =
            Shapes.or(BASE, Block.box(6, 1, 0.5, 10, 16, 15.5));

    public SteeringWheelBlock(Properties properties) {
        super(properties);

        registerDefaultState(
                stateDefinition.any().setValue(FACING, Direction.NORTH)
        );
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(
                FACING,
                context.getHorizontalDirection().getOpposite()
        );
    }

    @Override
    protected VoxelShape getShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return state.getValue(FACING).getAxis() == Direction.Axis.X
                ? SHAPE_EW
                : SHAPE_NS;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    // ------------------------------------------------------------
    // УПРАВЛЕНИЕ КОРАБЛЁМ
    // ------------------------------------------------------------

    @Override
    public InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hit
    ) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }

        for (ShipPlot plot : ShipPlotManager.get(level).getAllPlots()) {
            ShipPlotChunk chunk = plot.getChunk(
                    pos.getX() >> 4,
                    pos.getZ() >> 4
            );

            if (chunk == null) {
                continue;
            }

            if (chunk.getBlockState(pos).getBlock() != this) {
                continue;
            }

            ShipEntity ship = plot.getShip();

            if (ship.isPilot(serverPlayer)) {
                ship.stopPiloting(serverPlayer);
                return InteractionResult.CONSUME;
            }

            return ship.startPiloting(
                    serverPlayer,
                    plot.toLocal(pos)
            ) ? InteractionResult.CONSUME : InteractionResult.FAIL;
        }

        return InteractionResult.PASS;
    }
}