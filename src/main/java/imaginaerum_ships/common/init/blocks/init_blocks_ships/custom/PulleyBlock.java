package imaginaerum_ships.common.init.blocks.init_blocks_ships.custom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class PulleyBlock extends Block {
    @Override
    public VoxelShape getOcclusionShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos
    ) {
        return Shapes.empty();
    }
    @Override
    public boolean propagatesSkylightDown(
            BlockState state,
            BlockGetter level,
            BlockPos pos
    ) {
        return true;
    }

    @Override
    protected boolean isOcclusionShapeFullBlock(
            BlockState state,
            BlockGetter level,
            BlockPos pos
    ) {
        return true;
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return false;
    }
    public static final DirectionProperty FACING =
            BlockStateProperties.FACING;
    private static final VoxelShape BASE_SHAPE = combineShapes(
            Block.box(10.5, 1, 4.5, 12.5, 8, 11.5),
            Block.box(3.5, 1, 4.5, 5.5, 8, 11.5),
            Block.box(5.5, 3, 6.5, 10.5, 6, 9.5),

            Block.box(3, 0, 4, 6, 1, 7),
            Block.box(3, 0, 9, 6, 1, 12),
            Block.box(10, 0, 4, 13, 1, 7),
            Block.box(10, 0, 9, 13, 1, 12)
    );

    private static final VoxelShape ROPE_SHAPE =
            Block.box(5.5, 2, 5.5, 10.5, 7, 10.5);
    private static VoxelShape combineShapes(VoxelShape... shapes) {
        VoxelShape result = Shapes.empty();

        for (VoxelShape shape : shapes) {
            result = Shapes.or(result, shape);
        }

        return result;
    }
    private VoxelShape getPulleyShape(BlockState state) {
        VoxelShape shape = state.getValue(ROPE)
                ? Shapes.or(BASE_SHAPE, ROPE_SHAPE)
                : BASE_SHAPE;

        int xRotation = 0;
        int yRotation = 0;

        Direction facing = state.getValue(FACING);

        switch (facing) {
            case UP -> {
                yRotation = state.getValue(ROTATION) * 90;
            }

            case DOWN -> {
                xRotation = 180;
                yRotation = state.getValue(ROTATION) * 90;
            }

            case NORTH -> {
                xRotation = 270;
            }

            case SOUTH -> {
                xRotation = 270;
                yRotation = 180;
            }

            case EAST -> {
                xRotation = 270;
                yRotation = 90;
            }

            case WEST -> {
                xRotation = 270;
                yRotation = 270;
            }
        }

        return rotateShape(shape, xRotation, yRotation);
    }
    private static VoxelShape rotateShape(
            VoxelShape shape,
            int xRotation,
            int yRotation
    ) {
        VoxelShape result = Shapes.empty();

        for (AABB box : shape.toAabbs()) {
            double minX = Double.MAX_VALUE;
            double minY = Double.MAX_VALUE;
            double minZ = Double.MAX_VALUE;

            double maxX = -Double.MAX_VALUE;
            double maxY = -Double.MAX_VALUE;
            double maxZ = -Double.MAX_VALUE;

            double[] xs = {box.minX, box.maxX};
            double[] ys = {box.minY, box.maxY};
            double[] zs = {box.minZ, box.maxZ};

            for (double x : xs) {
                for (double y : ys) {
                    for (double z : zs) {
                        double[] point = rotatePoint(
                                x, y, z,
                                xRotation,
                                yRotation
                        );

                        minX = Math.min(minX, point[0]);
                        minY = Math.min(minY, point[1]);
                        minZ = Math.min(minZ, point[2]);

                        maxX = Math.max(maxX, point[0]);
                        maxY = Math.max(maxY, point[1]);
                        maxZ = Math.max(maxZ, point[2]);
                    }
                }
            }

            result = Shapes.or(
                    result,
                    Shapes.box(minX, minY, minZ, maxX, maxY, maxZ)
            );
        }

        return result;
    }

    private static double[] rotatePoint(
            double x,
            double y,
            double z,
            int xRotation,
            int yRotation
    ) {
        switch (xRotation) {
            case 90 -> {
                double oldY = y;
                y = 1.0 - z;
                z = oldY;
            }
            case 180 -> {
                y = 1.0 - y;
                z = 1.0 - z;
            }
            case 270 -> {
                double oldY = y;
                y = z;
                z = 1.0 - oldY;
            }
        }

        switch (yRotation) {
            case 90 -> {
                double oldX = x;
                x = 1.0 - z;
                z = oldX;
            }
            case 180 -> {
                x = 1.0 - x;
                z = 1.0 - z;
            }
            case 270 -> {
                double oldX = x;
                x = z;
                z = 1.0 - oldX;
            }
        }

        return new double[]{x, y, z};
    }
    // 0, 1, 2, 3 — четыре горизонтальных направления.
    public static final IntegerProperty ROTATION =
            IntegerProperty.create("rotation", 0, 3);

    public static final BooleanProperty ROPE =
            BooleanProperty.create("rope");

    public PulleyBlock(Properties properties) {
        super(properties);

        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.UP)
                .setValue(ROTATION, 0)
                .setValue(ROPE, false));
    }
    @Override
    public VoxelShape getShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return getPulleyShape(state);
    }

    @Override
    public VoxelShape getCollisionShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return getPulleyShape(state);
    }


    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(FACING, ROTATION, ROPE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();

        int rotation = 0;

        // На полу и потолке поворачиваем шкив
        // в одно из четырёх горизонтальных направлений.
        if (face == Direction.UP || face == Direction.DOWN) {
            rotation = Mth.floor(
                    context.getRotation() / 90.0F + 0.5F
            ) & 3;
        }

        return defaultBlockState()
                .setValue(FACING, face)
                .setValue(ROTATION, rotation)
                .setValue(ROPE, false);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);

        BlockPos supportPos = pos.relative(facing.getOpposite());

        return level.getBlockState(supportPos)
                .isFaceSturdy(level, supportPos, facing);
    }

    @Override
    public BlockState updateShape(
            BlockState state,
            Direction direction,
            BlockState neighborState,
            LevelAccessor level,
            BlockPos pos,
            BlockPos neighborPos
    ) {
        if (direction == state.getValue(FACING).getOpposite()
                && !canSurvive(state, level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }

        return super.updateShape(
                state,
                direction,
                neighborState,
                level,
                pos,
                neighborPos
        );
    }

    public static boolean hasRope(BlockState state) {
        return state.getBlock() instanceof PulleyBlock
                && state.getValue(ROPE);
    }

    public static void setRope(
            LevelAccessor level,
            BlockPos pos,
            boolean attached
    ) {
        BlockState state = level.getBlockState(pos);

        if (state.getBlock() instanceof PulleyBlock) {
            level.setBlock(
                    pos,
                    state.setValue(ROPE, attached),
                    Block.UPDATE_ALL
            );
        }
    }
}