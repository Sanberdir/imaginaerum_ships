package imaginaerum_ships.common.init.item.custom;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.MastBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.PulleyBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopeConnectionsSavedData;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public class HelmRopeItem extends Item {

    private static final String PENDING_KEY = "ImaginaerumPendingKxent";
    private static final String DIMENSION_KEY = "Dimension";

    public HelmRopeItem(Properties properties) {
        super(properties);
    }
    private static boolean isRopeAnchor(BlockState state) {
        return state.getBlock() instanceof KxentBlock
                || state.getBlock() instanceof MastBlock
                || state.getBlock() instanceof PulleyBlock;
    }

    private static boolean hasRope(BlockState state) {
        if (state.getBlock() instanceof KxentBlock) {
            return state.getValue(KxentBlock.ROPE);
        }

        if (state.getBlock() instanceof MastBlock) {
            return state.getValue(MastBlock.ROPE);
        }

        if (state.getBlock() instanceof PulleyBlock) {
            return state.getValue(PulleyBlock.ROPE);
        }

        return false;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {

        Level level = context.getLevel();

        BlockPos clickedPos = context.getClickedPos().immutable();

        BlockState clickedState = level.getBlockState(clickedPos);

        // Кнехты и мачты являются точками крепления.
        if (!isRopeAnchor(clickedState)) {
            return InteractionResult.PASS;
        }

        if (level.isClientSide) {
            return InteractionResult.sidedSuccess(true);
        }

        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.FAIL;
        }

        Player player = context.getPlayer();

        if (player == null) {
            return InteractionResult.FAIL;
        }

        ItemStack stack = context.getItemInHand();

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(serverLevel);

        CompoundTag root = readCustomData(stack);

        // -------------------------------------------------
        // FIRST ENDPOINT
        // -------------------------------------------------

        if (!root.contains(PENDING_KEY, Tag.TAG_COMPOUND)) {

            if (!connections.canAcceptConnection(
                    serverLevel,
                    clickedPos
            )) {

                player.displayClientMessage(
                        Component.literal("Эта точка крепления уже соединена."),
                        true
                );

                return InteractionResult.FAIL;
            }

            CompoundTag pending = new CompoundTag();

            pending.putString(
                    DIMENSION_KEY,
                    serverLevel.dimension().location().toString()
            );

            pending.putInt("X", clickedPos.getX());
            pending.putInt("Y", clickedPos.getY());
            pending.putInt("Z", clickedPos.getZ());

            root.put(PENDING_KEY, pending);

            stack.set(
                    DataComponents.CUSTOM_DATA,
                    CustomData.of(root)
            );

            player.displayClientMessage(
                    Component.literal("Первая точка крепления выбрана. Выбери вторую."),
                    true
            );

            return InteractionResult.SUCCESS;
        }

        // -------------------------------------------------
        // SECOND ENDPOINT
        // -------------------------------------------------

        CompoundTag pending = root.getCompound(PENDING_KEY);

        String selectedDimension = pending.getString(DIMENSION_KEY);

        String currentDimension =
                serverLevel.dimension().location().toString();

        if (!currentDimension.equals(selectedDimension)) {

            clearPending(stack);

            player.displayClientMessage(
                    Component.literal(
                            "Выбор сброшен: точки крепления должны находиться в одном измерении."
                    ),
                    true
            );

            return InteractionResult.FAIL;
        }

        BlockPos firstPos = new BlockPos(
                pending.getInt("X"),
                pending.getInt("Y"),
                pending.getInt("Z")
        );

        if (firstPos.equals(clickedPos)) {

            clearPending(stack);

            player.displayClientMessage(
                    Component.literal("Выбор первой точки отменён."),
                    true
            );

            return InteractionResult.SUCCESS;
        }

        BlockState firstState = serverLevel.getBlockState(firstPos);

        if (!isRopeAnchor(firstState)
                || !connections.canAcceptConnection(
                serverLevel,
                firstPos
        )) {

            clearPending(stack);

            player.displayClientMessage(
                    Component.literal(
                            "Первая точка крепления больше недоступна. Выбор сброшен."
                    ),
                    true
            );

            return InteractionResult.FAIL;
        }

        if (!connections.canAcceptConnection(
                serverLevel,
                clickedPos
        )) {

            player.displayClientMessage(
                    Component.literal("Вторая точка крепления уже соединена."),
                    true
            );

            return InteractionResult.FAIL;
        }

        // -------------------------------------------------
        // CREATE CONNECTION
        // -------------------------------------------------

        if (!connections.addConnection(
                serverLevel,
                firstPos,
                clickedPos
        )) {

            player.displayClientMessage(
                    Component.literal(
                            "Не удалось создать соединение: точка занята или расстояние слишком велико."
                    ),
                    true
            );

            return InteractionResult.FAIL;
        }

        clearPending(stack);

        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }

        player.awardStat(Stats.ITEM_USED.get(this));

        player.displayClientMessage(
                Component.literal("Верёвка закреплена. Точки соединены."),
                true
        );

        return InteractionResult.SUCCESS;
    }
    @Override
    public void inventoryTick(
            ItemStack stack,
            Level level,
            Entity entity,
            int slotId,
            boolean isSelected
    ) {
        super.inventoryTick(
                stack,
                level,
                entity,
                slotId,
                isSelected
        );

        // Изменяем состояние только на сервере.
        if (level.isClientSide) {
            return;
        }

        if (!(entity instanceof Player player)) {
            return;
        }

        // Канат всё ещё находится в выбранном слоте.
        if (isSelected) {
            return;
        }

        CompoundTag root = readCustomData(stack);

        // У этого предмета нет выбранной первой точки.
        if (!root.contains(PENDING_KEY, Tag.TAG_COMPOUND)) {
            return;
        }

        // Игрок переключился на другой слот.
        clearPending(stack);

        player.displayClientMessage(
                Component.literal(
                        "Выбор первой точки крепления отменён: выбран другой слот."
                ),
                true
        );

        System.out.println(
                "[ROPE] Pending endpoint cancelled"
                        + " player=" + player.getName().getString()
                        + " slot=" + slotId
        );
    }
    private static CompoundTag readCustomData(ItemStack stack) {
        return stack.getOrDefault(
                DataComponents.CUSTOM_DATA,
                CustomData.EMPTY
        ).copyTag();
    }

    private static void clearPending(ItemStack stack) {

        CompoundTag root = readCustomData(stack);

        root.remove(PENDING_KEY);

        if (root.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(
                    DataComponents.CUSTOM_DATA,
                    CustomData.of(root)
            );
        }
    }
}