package imaginaerum_ships.common.init.blocks.init_blocks_ships.custom;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopeConnectionsSavedData;
import imaginaerum_ships.common.init.item.InitItemsShips;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class KxentBlock extends Block {

    // Направление установки: все 6 сторон
    public static final DirectionProperty FACING =
            BlockStateProperties.FACING;
    public static final IntegerProperty ROTATION =
            BlockStateProperties.ROTATION_16;
    // false = обычный, true = обмотанный канатом
    public static final BooleanProperty ROPE =
            BooleanProperty.create("rope");

    public KxentBlock(Properties properties) {
        super(properties);

        registerDefaultState(
                stateDefinition.any()
                        .setValue(FACING, Direction.UP)
                        .setValue(ROTATION, 0)
                        .setValue(ROPE, false)
        );
    }
    private static final VoxelShape SHAPE = Shapes.or(
            // Нижнее основание
            Block.box(3, 0, 5, 13, 1, 11),

            // Центральная стойка
            Block.box(6.5, 1, 7, 9.5, 5, 9),

            // Центральная верхняя часть
            Block.box(6, 5, 6.5, 10, 8, 9.5),

            // Правый рог
            Block.box(9, 4, 6.5, 16, 8, 9.5),

            // Левый рог
            Block.box(0, 4, 6.5, 7, 8, 9.5)
    );
    // Кэш форм для разных FACING и ROTATION
    private static final Map<Integer, VoxelShape> ROTATED_SHAPES =
            new ConcurrentHashMap<>();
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
                connections.removeConnection(serverLevel, pos);
            }
        }

        super.onRemove(state, level, pos, newState, movedByPiston);
    }
    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        if (level.isClientSide) {
            return InteractionResult.sidedSuccess(true);
        }

        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(serverLevel);

        if (!connections.isConnected(pos)) {
            return InteractionResult.PASS;
        }

        boolean slack = player.isShiftKeyDown();

        boolean changed = connections.setSlack(
                serverLevel,
                pos,
                slack
        );

        if (changed) {
            player.displayClientMessage(
                    Component.literal(
                            slack
                                    ? "Канат ослаблен."
                                    : "Канат натянут."
                    ),
                    true
            );
        } else {
            player.displayClientMessage(
                    Component.literal(
                            slack
                                    ? "Не удалось ослабить канат."
                                    : "Нельзя натянуть канат: длина должна быть не более 6 блоков."
                    ),
                    true
            );
        }

        return InteractionResult.CONSUME;
    }
    private static VoxelShape getShapeForState(BlockState state) {
        Direction facing = state.getValue(FACING);
        int rotation = state.getValue(ROTATION);

        int key = facing.ordinal() * 16 + rotation;

        return ROTATED_SHAPES.computeIfAbsent(
                key,
                k -> createRotatedShape(facing, rotation)
        );
    }

    private static VoxelShape createRotatedShape(
            Direction facing,
            int rotation
    ) {
        int xRotation;
        int yRotation;

        // Повторяем углы из kxent.json
        switch (facing) {
            case UP -> {
                xRotation = 0;
                yRotation = getRotationDegrees(rotation);
            }

            case DOWN -> {
                xRotation = 180;
                yRotation = getRotationDegrees(rotation);
            }

            case NORTH -> {
                xRotation = 90;
                yRotation = 0;
            }

            case SOUTH -> {
                xRotation = 90;
                yRotation = 180;
            }

            case EAST -> {
                xRotation = 90;
                yRotation = 90;
            }

            case WEST -> {
                xRotation = 90;
                yRotation = 270;
            }

            default -> {
                xRotation = 0;
                yRotation = 0;
            }
        }

        VoxelShape result = Shapes.empty();

        // Получаем составные коробки исходной формы
        for (AABB box : SHAPE.toAabbs()) {

            double minX = Double.POSITIVE_INFINITY;
            double minY = Double.POSITIVE_INFINITY;
            double minZ = Double.POSITIVE_INFINITY;

            double maxX = Double.NEGATIVE_INFINITY;
            double maxY = Double.NEGATIVE_INFINITY;
            double maxZ = Double.NEGATIVE_INFINITY;

            // Поворачиваем все 8 углов каждой коробки
            for (int ix = 0; ix <= 1; ix++) {
                for (int iy = 0; iy <= 1; iy++) {
                    for (int iz = 0; iz <= 1; iz++) {

                        double x = (ix == 0 ? box.minX : box.maxX) * 16.0;
                        double y = (iy == 0 ? box.minY : box.maxY) * 16.0;
                        double z = (iz == 0 ? box.minZ : box.maxZ) * 16.0;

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
                    Block.box(minX, minY, minZ, maxX, maxY, maxZ)
            );
        }

        return result.optimize();
    }

    // ROTATION_16: используем только 0, 4, 8, 12
    private static int getRotationDegrees(int rotation) {
        return switch (rotation) {
            case 4 -> 90;
            case 8 -> 180;
            case 12 -> 270;
            default -> 0;
        };
    }

    // Поворот относительно центра блока (8, 8, 8).
// Сначала X, затем Y — как в вариантах модели.
    private static double[] rotatePoint(
            double x,
            double y,
            double z,
            int xRotation,
            int yRotation
    ) {
        // Поворот вокруг X
        switch (xRotation) {
            case 90 -> {
                double oldY = y;
                y = z;
                z = 16.0 - oldY;
            }

            case 180 -> {
                y = 16.0 - y;
                z = 16.0 - z;
            }

            case 270 -> {
                double oldY = y;
                y = 16.0 - z;
                z = oldY;
            }
        }

        // Поворот вокруг Y
        switch (yRotation) {
            case 90 -> {
                double oldX = x;
                x = 16.0 - z;
                z = oldX;
            }

            case 180 -> {
                x = 16.0 - x;
                z = 16.0 - z;
            }

            case 270 -> {
                double oldX = x;
                x = z;
                z = 16.0 - oldX;
            }
        }

        return new double[]{x, y, z};
    }
    // Направление определяется гранью, на которую ставим блок
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getClickedFace();

        // На стенах поворот всегда 0.
        int rotation = 0;

        // Дополнительный поворот нужен только на полу и потолке.
        if (facing == Direction.UP || facing == Direction.DOWN) {
            Direction playerFacing = context.getHorizontalDirection();

            rotation = switch (playerFacing) {
                case NORTH -> 0;
                case EAST  -> 4;
                case SOUTH -> 8;
                case WEST  -> 12;
                default -> 0;
            };
        }

        return defaultBlockState()
                .setValue(FACING, facing)
                .setValue(ROTATION, rotation)
                .setValue(ROPE, false);
    }

    // Проверяем наличие опорного блока
    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);

        BlockPos supportPos = pos.relative(facing.getOpposite());

        BlockState supportState = level.getBlockState(supportPos);

        return supportState.isFaceSturdy(
                level,
                supportPos,
                facing
        );
    }

    // Удаляем кнехт, если опора разрушена
    @Override
    public BlockState updateShape(
            BlockState state,
            Direction direction,
            BlockState neighborState,
            LevelAccessor level,
            BlockPos pos,
            BlockPos neighborPos
    ) {
        if (!canSurvive(state, level, pos)) {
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

    // Поворот при вращении структуры
    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(
                FACING,
                rotation.rotate(state.getValue(FACING))
        );
    }

    // Зеркальное отражение
    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(
                mirror.getRotation(state.getValue(FACING))
        );
    }
    @Override
    public VoxelShape getShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return getShapeForState(state);
    }

    @Override
    public VoxelShape getCollisionShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            CollisionContext context
    ) {
        return getShapeForState(state);
    }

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
    // Регистрация состояний
    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder
    ) {
        builder.add(FACING, ROTATION, ROPE);
    }
}