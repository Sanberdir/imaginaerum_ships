package imaginaerum_ships.common.init.blocks.init_blocks_ships.custom;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopeConnectionsSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class MastBlock extends RotatedPillarBlock {

    public static final BooleanProperty ROPE =
            BooleanProperty.create("rope");

    private static final VoxelShape SHAPE_Y =
            Block.box(4, 0, 4, 12, 16, 12);

    private static final VoxelShape SHAPE_X =
            Block.box(0, 4, 4, 16, 12, 12);

    private static final VoxelShape SHAPE_Z =
            Block.box(4, 4, 0, 12, 12, 16);

    public MastBlock(Properties properties) {
        super(properties);

        this.registerDefaultState(
                this.stateDefinition.any()
                        .setValue(AXIS, Direction.Axis.Y)
                        .setValue(ROPE, false)
        );
    }
    @Override
    public void onRemove(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockState newState,
            boolean movedByPiston
    ) {
        if (state.getBlock() != newState.getBlock()
                && level instanceof ServerLevel serverLevel) {

            RopeConnectionsSavedData connections =
                    RopeConnectionsSavedData.get(serverLevel);

            if (connections.isConnected(pos)) {
                connections.removeConnection(
                        serverLevel,
                        pos
                );
            }
        }

        super.onRemove(
                state,
                level,
                pos,
                newState,
                movedByPiston
        );
    }
    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        super.createBlockStateDefinition(builder);
        builder.add(ROPE);
    }

    @Override
    protected VoxelShape getShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return getMastShape(state);
    }

    @Override
    protected VoxelShape getCollisionShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return getMastShape(state);
    }

    private static VoxelShape getMastShape(BlockState state) {
        return switch (state.getValue(AXIS)) {
            case X -> SHAPE_X;
            case Y -> SHAPE_Y;
            case Z -> SHAPE_Z;
        };
    }

    /**
     * Мачта не является прозрачным блоком для соседних блоков.
     */
    @Override
    protected boolean skipRendering(
            BlockState state,
            BlockState adjacentBlockState,
            Direction direction
    ) {
        return false;
    }

    public static void setRope(Level level, BlockPos pos, boolean attached) {
        if (level.isClientSide) {
            return;
        }

        BlockState state = level.getBlockState(pos);

        if (!(state.getBlock() instanceof MastBlock)) {
            return;
        }

        if (state.getValue(ROPE) == attached) {
            return;
        }

        level.setBlock(
                pos,
                state.setValue(ROPE, attached),
                Block.UPDATE_ALL
        );
    }

    public static boolean hasRope(BlockState state) {
        return state.getBlock() instanceof MastBlock
                && state.getValue(ROPE);
    }
}