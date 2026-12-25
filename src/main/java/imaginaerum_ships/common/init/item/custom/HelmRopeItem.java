package imaginaerum_ships.common.init.item.custom;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.MastBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.PulleyBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopeConnectionsSavedData;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopePulleyPlacement;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopeSyncPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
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
        Player player = context.getPlayer();

        if (player == null) {
            return InteractionResult.PASS;
        }

        // Сначала проверяем, не наведён ли игрок на подвесной шкив.
        RopePulleyPlacement.PulleyHit pulleyHit =
                RopePulleyPlacement.findNearestSuspendedPulley(
                        level,
                        player
                );

        if (pulleyHit != null) {

            if (level.isClientSide) {
                return InteractionResult.sidedSuccess(true);
            }

            if (!(level instanceof ServerLevel serverLevel)) {
                return InteractionResult.FAIL;
            }

            RopeConnectionsSavedData connections =
                    RopeConnectionsSavedData.get(serverLevel);

            RopeSyncPayload.Endpoint endpoint =
                    connections.createSuspendedPulleyEndpoint(
                            pulleyHit.pulleyId()
                    );

            return handleEndpoint(
                    serverLevel,
                    player,
                    context.getItemInHand(),
                    endpoint
            );
        }

        // Обычная установка на блоки остаётся прежней.
        BlockPos clickedPos = context.getClickedPos().immutable();

        BlockState clickedState = level.getBlockState(clickedPos);

        if (!isRopeAnchor(clickedState)) {
            return InteractionResult.PASS;
        }

        if (level.isClientSide) {
            return InteractionResult.sidedSuccess(true);
        }

        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.FAIL;
        }

        RopeSyncPayload.Endpoint endpoint =
                RopeConnectionsSavedData.get(serverLevel)
                        .createBlockEndpoint(serverLevel, clickedPos);

        return handleEndpoint(
                serverLevel,
                player,
                context.getItemInHand(),
                endpoint
        );
    }
    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level,
            Player player,
            InteractionHand hand
    ) {
        ItemStack stack = player.getItemInHand(hand);

        RopePulleyPlacement.PulleyHit hit =
                RopePulleyPlacement.findNearestSuspendedPulley(
                        level,
                        player
                );

        if (hit == null) {
            return InteractionResultHolder.pass(stack);
        }

        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }

        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.fail(stack);
        }

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(serverLevel);

        RopeSyncPayload.Endpoint endpoint =
                connections.createSuspendedPulleyEndpoint(
                        hit.pulleyId()
                );

        InteractionResult result = handleEndpoint(
                serverLevel,
                player,
                stack,
                endpoint
        );

        return new InteractionResultHolder<>(result, stack);
    }
    private InteractionResult handleEndpoint(
            ServerLevel level,
            Player player,
            ItemStack stack,
            RopeSyncPayload.Endpoint clickedEndpoint
    ) {
        if (clickedEndpoint == null) {
            return InteractionResult.FAIL;
        }

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        CompoundTag root = readCustomData(stack);

        // -------------------------------------------------
        // FIRST ENDPOINT
        // -------------------------------------------------

        if (!root.contains(PENDING_KEY, Tag.TAG_COMPOUND)) {

            if (!connections.canAcceptConnection(
                    level,
                    clickedEndpoint
            )) {
                player.displayClientMessage(
                        Component.literal("Эта точка крепления недоступна."),
                        true
                );

                return InteractionResult.FAIL;
            }

            CompoundTag pending = new CompoundTag();

            pending.putString(
                    DIMENSION_KEY,
                    level.dimension().location().toString()
            );

            pending.putBoolean(
                    "SuspendedPulley",
                    clickedEndpoint.isSuspendedPulley()
            );

            if (clickedEndpoint.isSuspendedPulley()) {

                pending.putUUID(
                        "PulleyId",
                        clickedEndpoint.pulleyId()
                );

            } else {

                BlockPos pos = clickedEndpoint.storagePos();

                pending.putInt("X", pos.getX());
                pending.putInt("Y", pos.getY());
                pending.putInt("Z", pos.getZ());
            }

            root.put(PENDING_KEY, pending);

            stack.set(
                    DataComponents.CUSTOM_DATA,
                    CustomData.of(root)
            );

            player.displayClientMessage(
                    Component.literal("Первая точка выбрана. Выбери вторую."),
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
                level.dimension().location().toString();

        if (!currentDimension.equals(selectedDimension)) {

            clearPending(stack);

            player.displayClientMessage(
                    Component.literal(
                            "Точки крепления должны находиться в одном измерении."
                    ),
                    true
            );

            return InteractionResult.FAIL;
        }

        RopeSyncPayload.Endpoint firstEndpoint;

        if (pending.getBoolean("SuspendedPulley")) {

            firstEndpoint = connections.createSuspendedPulleyEndpoint(
                    pending.getUUID("PulleyId")
            );

        } else {

            BlockPos firstPos = new BlockPos(
                    pending.getInt("X"),
                    pending.getInt("Y"),
                    pending.getInt("Z")
            );

            firstEndpoint = connections.createBlockEndpoint(
                    level,
                    firstPos
            );
        }

        if (firstEndpoint == null
                || !connections.canAcceptConnection(level, firstEndpoint)) {

            clearPending(stack);

            player.displayClientMessage(
                    Component.literal("Первая точка крепления больше недоступна."),
                    true
            );

            return InteractionResult.FAIL;
        }

        if (firstEndpoint.equals(clickedEndpoint)) {

            clearPending(stack);

            player.displayClientMessage(
                    Component.literal("Выбор первой точки отменён."),
                    true
            );

            return InteractionResult.SUCCESS;
        }

        if (!connections.canAcceptConnection(
                level,
                clickedEndpoint
        )) {
            player.displayClientMessage(
                    Component.literal("Вторая точка крепления недоступна."),
                    true
            );

            return InteractionResult.FAIL;
        }

        // -------------------------------------------------
        // CREATE CONNECTION
        // -------------------------------------------------

        if (!connections.addConnection(
                level,
                firstEndpoint,
                clickedEndpoint
        )) {
            player.displayClientMessage(
                    Component.literal(
                            "Не удалось создать соединение: проверь расстояние и положение шкива."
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