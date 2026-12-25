package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.MastBlock;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.PulleyBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipPicker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.UUID;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID
)
public final class RopeShearsHandler {

    private static final ResourceLocation ROPE_ITEM_ID =
            ResourceLocation.fromNamespaceAndPath(
                    ImaginaerumShips.MOD_ID,
                    "helm_rope"
            );

    private RopeShearsHandler() {}

    private static boolean isRopeAnchor(BlockState state) {
        return RopeAnchorSupport.isAnchor(state);
    }
    private static Item getRopeItem() {
        return BuiltInRegistries.ITEM.get(ROPE_ITEM_ID);
    }

    private static void giveRope(Player player) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(
                ImaginaerumShips.MOD_ID,
                "helm_rope"
        );

        giveItem(player, BuiltInRegistries.ITEM.get(id));
    }



    // =====================================================
    // MAST TARGET
    // =====================================================
    public static void handleSuspendedPulleyRemove(ServerPlayer player) {
        if (!player.isAlive()
                || player.isSpectator()
                || !player.isShiftKeyDown()
                || !player.getMainHandItem().isEmpty()) {
            return;
        }

        tryRemoveSuspendedPulley(player.serverLevel(), player);
    }

    private static boolean tryRemoveSuspendedPulley(
            ServerLevel level,
            ServerPlayer player
    ) {
        // Используем полноценный поиск по кривой каната.
        RopePulleyPlacement.PulleyHit hit =
                RopePulleyPlacement.findNearestSuspendedPulley(level, player);

        if (hit == null) {
            return false;
        }

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        RopeConnectionsSavedData.RemovalResult result =
                connections.removeSuspendedPulley(level, hit.pulleyId());

        if (result.pulleysRemoved() <= 0)
            return false;

        giveRemovalDrops(player, result);

        System.out.println("[ROPE SHEARS] Removed suspended pulley"
                + " id=" + hit.pulleyId()
                + " position=" + hit.position()
                + " ropes=" + result.ropesRemoved()
                + " pulleys=" + result.pulleysRemoved());

        return true;
    }
    private record MastTarget(
            ShipEntity ship,
            BlockPos localPos,
            BlockPos storagePos,
            BlockState state
    ) {
        boolean setWrapped(ServerLevel level, boolean wrapped) {

            BlockState newState =
                    state.setValue(MastBlock.ROPE, wrapped);

            // Мачта находится на корабле.
            if (ship != null) {
                return ship.setShipBlock(localPos, newState);
            }

            // Мачта находится в обычном мире.
            return level.setBlock(
                    storagePos,
                    newState,
                    Block.UPDATE_ALL
            );
        }
    }

    private static MastTarget findMastTarget(
            ServerLevel level,
            ServerPlayer player,
            BlockPos worldPos
    ) {

        double range = player.blockInteractionRange() + 2.0;

        // Сначала проверяем корабль.
        ShipPicker.Hit shipHit = ShipPicker.pick(
                player,
                range
        );

        if (shipHit != null) {

            ShipEntity ship = shipHit.ship();

            if (ship == null
                    || ship.isRemoved()
                    || ship.getPlot() == null) {
                return null;
            }

            BlockPos localPos = shipHit.pos().immutable();

            BlockState state =
                    ship.getShipBlockState(localPos);

            if (!(state.getBlock() instanceof MastBlock)) {
                return null;
            }

            BlockPos plotPos =
                    ship.getPlot().toPlot(localPos);

            return new MastTarget(
                    ship,
                    localPos,
                    plotPos,
                    state
            );
        }

        // Обычный мир.
        if (!level.isLoaded(worldPos)) {
            return null;
        }

        BlockState state = level.getBlockState(worldPos);

        if (!(state.getBlock() instanceof MastBlock)) {
            return null;
        }

        BlockPos pos = worldPos.immutable();

        return new MastTarget(
                null,
                pos,
                pos,
                state
        );
    }

    // =====================================================
    // SHIFT + RIGHT CLICK WITH HELM_ROPE
    // ПОЛНАЯ ОБМОТКА МАЧТЫ
    // =====================================================
    private static void cancelRightClick(
            PlayerInteractEvent.RightClickBlock event
    ) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    private static void cancelLeftClick(
            PlayerInteractEvent.LeftClickBlock event
    ) {
        event.setCanceled(true);
    }
    @SubscribeEvent
    public static void onRightClickMast(
            PlayerInteractEvent.RightClickBlock event
    ) {

        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        if (!player.isAlive()
                || player.isSpectator()
                || !player.isShiftKeyDown()) {
            return;
        }

        ItemStack stack = event.getItemStack();

        Item ropeItem = getRopeItem();

        if (ropeItem == Items.AIR
                || !stack.is(ropeItem)) {
            return;
        }

        MastTarget target = findMastTarget(
                level,
                player,
                event.getPos()
        );

        if (target == null) {
            return;
        }

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        // Не позволяем обматывать уже подключённую точку:
        // у неё ROPE используется существующим соединением.
        if (connections.isConnected(target.storagePos())) {
            cancelRightClick(event);
            return;
        }

        // Мачта уже полностью обвязана.
        if (target.state().getValue(MastBlock.ROPE)) {
            cancelRightClick(event);
            return;
        }

        // Включаем полную обмотку.
        if (!target.setWrapped(level, true)) {
            return;
        }

        // Расходуем один канат.
        stack.shrink(1);

        cancelRightClick(event);

        System.out.println(
                "[ROPE MAST] Wrapped mast at "
                        + target.storagePos()
        );
    }

    // =====================================================
    // LEFT CLICK
    // СНЯТИЕ ОБМОТКИ И ОБЫЧНЫХ СОЕДИНЕНИЙ
    // =====================================================

    @SubscribeEvent
    public static void onLeftClickBlock(
            PlayerInteractEvent.LeftClickBlock event
    ) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        if (event.getAction()
                != PlayerInteractEvent.LeftClickBlock.Action.START) {
            return;
        }

        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        if (!player.getItemInHand(event.getHand()).isEmpty()) {
            return;
        }

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        boolean shift = player.isShiftKeyDown();

        double range = player.blockInteractionRange() + 2.0;
        if (shift && tryRemoveSuspendedPulley(level, player)) {
            cancelLeftClick(event);
            return;
        }
// Сначала проверяем подвесной шкив.
// Это виртуальный объект, а не настоящий блок.
        if (shift && tryRemoveSuspendedPulley(
                level,
                player,
                connections,
                range,
                event
        )) {
            return;
        }
        // =====================================================
        // 1. КОРАБЛЬ
        // =====================================================

        ShipPicker.Hit shipHit = ShipPicker.pick(
                player,
                range
        );

        if (shipHit != null) {

            ShipEntity ship = shipHit.ship();

            if (ship == null
                    || ship.isRemoved()
                    || ship.getPlot() == null) {
                return;
            }

            BlockPos localPos = shipHit.pos().immutable();

            BlockState state = ship.getShipBlockState(localPos);

            if (!isRopeAnchor(state)) {
                return;
            }

            BlockPos storagePos = ship.getPlot().toPlot(localPos);

            if (shift && state.getBlock() instanceof PulleyBlock) {
                RopeConnectionsSavedData.RemovalResult result =
                        connections.removeAllConnectionsDetailed(level, storagePos);

                // Первый этап: снимаем канаты, шкив оставляем.
                if (result.ropesRemoved() > 0 || result.pulleysRemoved() > 0) {
                    cancelLeftClick(event);
                    giveRemovalDrops(player, result);

                    System.out.println("[ROPE SHEARS] Removed ropes from ship pulley"
                            + " ship=" + ship.getUUID()
                            + " pos=" + localPos
                            + " ropes=" + result.ropesRemoved()
                            + " pulleys=" + result.pulleysRemoved());

                    return;
                }

                // Второй этап: канатов больше нет — снимаем шкив.
                if (!ship.setShipBlock(localPos, Blocks.AIR.defaultBlockState()))
                    return;

                cancelLeftClick(event);
                givePulley(player);

                System.out.println("[ROPE SHEARS] Removed ship pulley"
                        + " ship=" + ship.getUUID()
                        + " pos=" + localPos);

                return;
            }
            // -------------------------------------------------
            // SHIFT + ЛКМ — УДАЛЕНИЕ СОЕДИНЕНИЯ
            // -------------------------------------------------
            if (shift) {
                boolean removed = connections.removeShipConnection(
                        level,
                        ship,
                        localPos
                );

                // Вторая попытка — по найденной координате
                // конечной точки в ShipPlot.
                if (!removed) {

                    BlockPos endpointStoragePos =
                            connections.findShipEndpointStoragePos(
                                    ship,
                                    localPos
                            );

                    if (endpointStoragePos != null) {

                        connections.removeConnection(
                                level,
                                endpointStoragePos
                        );

                        removed = true;
                    }
                }

                // Последняя попытка — по координате якоря
                // в хранилище корабля.
                if (!removed && connections.isConnected(storagePos)) {

                    connections.removeConnection(
                            level,
                            storagePos
                    );

                    removed = true;
                }

                if (removed) {

                    cancelLeftClick(event);

                    giveRope(player);

                    System.out.println(
                            "[ROPE SHIP] Removed connection"
                                    + " ship=" + ship.getUUID()
                                    + " block=" + state.getBlock()
                                    + " localPos=" + localPos
                                    + " storagePos=" + storagePos
                    );

                } else {

                    System.out.println(
                            "[ROPE SHIP] FAILED to remove connection"
                                    + " ship=" + ship.getUUID()
                                    + " block=" + state.getBlock()
                                    + " localPos=" + localPos
                                    + " storagePos=" + storagePos
                                    + " connected=" + connections.isConnected(storagePos)
                    );
                }

                return;
            }

            // -------------------------------------------------
            // ЛКМ — СНЯТИЕ ОТДЕЛЬНОЙ ОБМОТКИ МАЧТЫ
            // -------------------------------------------------

            if (state.getBlock() instanceof MastBlock
                    && state.getValue(MastBlock.ROPE)
                    && connections.findShipEndpointStoragePos(
                    ship,
                    localPos
            ) == null) {

                BlockState newState = state.setValue(
                        MastBlock.ROPE,
                        false
                );

                if (ship.setShipBlock(localPos, newState)) {

                    cancelLeftClick(event);

                    giveRope(player);

                    System.out.println(
                            "[ROPE SHIP] Unwrapped mast"
                                    + " ship=" + ship.getUUID()
                                    + " pos=" + localPos
                    );
                }
            }

            return;
        }

        // =====================================================
        // 2. ОБЫЧНЫЙ МИР
        // =====================================================

        BlockPos pos = event.getPos();

        if (!level.isLoaded(pos)) {
            return;
        }

        BlockState state = level.getBlockState(pos);

// Shift + ЛКМ — снятие обычного шкива.
        if (shift && state.getBlock() instanceof PulleyBlock) {
            RopeConnectionsSavedData.RemovalResult result =
                    connections.removeAllConnectionsDetailed(level, pos);

            // Первый этап: удаляем канаты, но сохраняем блок.
            if (result.ropesRemoved() > 0 || result.pulleysRemoved() > 0) {
                cancelLeftClick(event);
                giveRemovalDrops(player, result);

                System.out.println("[ROPE SHEARS] Removed ropes from world pulley"
                        + " pos=" + pos
                        + " ropes=" + result.ropesRemoved()
                        + " pulleys=" + result.pulleysRemoved());

                return;
            }

            // Второй этап: удаляем сам шкив.
            if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL))
                return;

            cancelLeftClick(event);
            givePulley(player);

            System.out.println("[ROPE SHEARS] Removed world pulley at " + pos);
            return;
        }

        if (!isRopeAnchor(state)) {
            return;
        }

        // -----------------------------------------------------
        // СНЯТИЕ ОТДЕЛЬНОЙ ОБМОТКИ МАЧТЫ
        // -----------------------------------------------------

        if (state.getBlock() instanceof MastBlock
                && state.getValue(MastBlock.ROPE)
                && !connections.isConnected(pos)) {

            if (level.setBlock(
                    pos,
                    state.setValue(MastBlock.ROPE, false),
                    Block.UPDATE_ALL
            )) {

                cancelLeftClick(event);

                giveRope(player);
            }

            return;
        }

        // -----------------------------------------------------
        // SHIFT + ЛКМ — УДАЛЕНИЕ СОЕДИНЕНИЯ
        // -----------------------------------------------------

        if (!shift || !connections.isConnected(pos)) {
            return;
        }

        cancelLeftClick(event);

        connections.removeConnection(
                level,
                pos
        );

        giveRope(player);

        System.out.println(
                "[ROPE WORLD] Removed connection at " + pos
        );
    }

    // =====================================================
    // BLOCK BREAK
    // =====================================================

    @SubscribeEvent
    public static void onAnchorBreak(
            BlockEvent.BreakEvent event
    ) {

        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        BlockPos pos = event.getPos();

        BlockState state = event.getState();

        if (!isRopeAnchor(state)) {
            return;
        }

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);
        if (state.getBlock() instanceof PulleyBlock) {
            RopeConnectionsSavedData.RemovalResult result =
                    connections.removeAllConnectionsDetailed(level, pos);

            if (result.ropesRemoved() > 0 || result.pulleysRemoved() > 0) {
                event.setCanceled(true);
                giveRemovalDrops(event.getPlayer(), result);

                System.out.println("[ROPE BREAK] Removed pulley connections"
                        + " pos=" + pos
                        + " ropes=" + result.ropesRemoved()
                        + " pulleys=" + result.pulleysRemoved());
            }

            return;
        }
        // При разрушении отдельно обмотанной мачты
        // возвращаем потраченный канат.
        if (state.getBlock() instanceof MastBlock
                && state.getValue(MastBlock.ROPE)
                && !connections.isConnected(pos)) {

            giveRope(event.getPlayer());
            return;
        }

        // Старое поведение для соединений.
        if (!connections.isConnected(pos)) {
            return;
        }

        connections.removeConnection(
                level,
                pos
        );

        giveRope(event.getPlayer());
    }
    private static void giveItem(Player player, Item item) {
        if (player == null || item == Items.AIR) return;

        ItemStack stack = new ItemStack(item);

        if (!player.getInventory().add(stack))
            player.drop(stack, false);
    }

    private static void givePulley(Player player) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(
                ImaginaerumShips.MOD_ID,
                "pulley"
        );

        giveItem(player, BuiltInRegistries.ITEM.get(id));
    }

    private static void giveRemovalDrops(
            Player player,
            RopeConnectionsSavedData.RemovalResult result
    ) {
        for (int i = 0; i < result.ropesRemoved(); i++)
            giveRope(player);

        for (int i = 0; i < result.pulleysRemoved(); i++)
            givePulley(player);
    }
    private static boolean tryRemoveSuspendedPulley(
            ServerLevel level,
            ServerPlayer player,
            RopeConnectionsSavedData connections,
            double range,
            PlayerInteractEvent.LeftClickBlock event
    ) {
        UUID pulleyId = connections.findNearestSuspendedPulley(
                level,
                player,
                range
        );

        if (pulleyId == null) {
            return false;
        }

        System.out.println("[ROPE SHEARS] Found suspended pulley " + pulleyId);

        RopeConnectionsSavedData.RemovalResult result =
                connections.removeSuspendedPulley(level, pulleyId);

        if (result.ropesRemoved() <= 0 && result.pulleysRemoved() <= 0)
            return false;

        cancelLeftClick(event);
        giveRemovalDrops(player, result);

        System.out.println("[ROPE SHEARS] Removed suspended pulley"
                + " id=" + pulleyId
                + " ropes=" + result.ropesRemoved()
                + " pulleys=" + result.pulleysRemoved());

        return true;
    }
}