package imaginaerum_ships.common.init.item.custom;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopeConnectionsSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public class HelmRopeItem extends Item {
    private static final String PENDING_KEY = "ImaginaerumPendingKxent";
    private static final String DIMENSION_KEY = "Dimension";

    public HelmRopeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos clickedPos = context.getClickedPos().immutable();
        BlockState clickedState = level.getBlockState(clickedPos);

        // Предмет работает только по кнехтам. Для остальных блоков
        // оставляем стандартную обработку Minecraft.
        if (!(clickedState.getBlock() instanceof KxentBlock)) {
            return InteractionResult.PASS;
        }

        // На клиенте только подтверждаем взаимодействие. Все данные
        // о соединении изменяются исключительно на сервере.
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
        RopeConnectionsSavedData connections = RopeConnectionsSavedData.get(serverLevel);
        CompoundTag root = readCustomData(stack);

        // Первый кнехт: сохраняем его координаты прямо в компоненте предмета.
        if (!root.contains(PENDING_KEY, Tag.TAG_COMPOUND)) {
            if (clickedState.getValue(KxentBlock.ROPE) || connections.isConnected(clickedPos)) {
                player.displayClientMessage(
                        Component.literal("Этот кнехт уже соединён."), true
                );
                return InteractionResult.FAIL;
            }

            CompoundTag pending = new CompoundTag();
            pending.putString(DIMENSION_KEY, serverLevel.dimension().location().toString());
            pending.putInt("X", clickedPos.getX());
            pending.putInt("Y", clickedPos.getY());
            pending.putInt("Z", clickedPos.getZ());
            root.put(PENDING_KEY, pending);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));

            player.displayClientMessage(
                    Component.literal("Первый кнехт выбран. Выбери второй кнехт."), true
            );
            return InteractionResult.SUCCESS;
        }

        CompoundTag pending = root.getCompound(PENDING_KEY);
        String selectedDimension = pending.getString(DIMENSION_KEY);
        String currentDimension = serverLevel.dimension().location().toString();

        if (!currentDimension.equals(selectedDimension)) {
            clearPending(stack);
            player.displayClientMessage(
                    Component.literal("Выбор сброшен: кнехты должны находиться в одном измерении."), true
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
                    Component.literal("Выбор первого кнехта отменён."), true
            );
            return InteractionResult.SUCCESS;
        }

        BlockState firstState = serverLevel.getBlockState(firstPos);
        if (!(firstState.getBlock() instanceof KxentBlock)
                || firstState.getValue(KxentBlock.ROPE)
                || connections.isConnected(firstPos)) {
            clearPending(stack);
            player.displayClientMessage(
                    Component.literal("Первый кнехт больше нельзя использовать. Выбор сброшен."), true
            );
            return InteractionResult.FAIL;
        }

        if (clickedState.getValue(KxentBlock.ROPE) || connections.isConnected(clickedPos)) {
            player.displayClientMessage(
                    Component.literal("Второй кнехт уже соединён."), true
            );
            return InteractionResult.FAIL;
        }

        // Сохраняем пару независимо от визуального состояния блоков.
        if (!connections.addConnection(
                serverLevel,
                firstPos,
                clickedPos
        )) {
            player.displayClientMessage(
                    Component.literal("Не удалось создать соединение: кнехт занят или расстояние превышает 6 блоков."), true
            );
            return InteractionResult.FAIL;
        }

        clearPending(stack);

        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }

        player.awardStat(Stats.ITEM_USED.get(this));
        player.displayClientMessage(
                Component.literal("Кнехты соединены."), true
        );
        return InteractionResult.SUCCESS;
    }

    private static CompoundTag readCustomData(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static void clearPending(ItemStack stack) {
        CompoundTag root = readCustomData(stack);
        root.remove(PENDING_KEY);

        if (root.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        }
    }
}
