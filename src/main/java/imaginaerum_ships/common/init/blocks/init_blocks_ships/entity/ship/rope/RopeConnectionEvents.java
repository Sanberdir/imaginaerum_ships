package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.item.InitItemsShips;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public final class RopeConnectionEvents {

    private RopeConnectionEvents() {}

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {

        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        if (!(event.getState().getBlock() instanceof KxentBlock)) {
            return;
        }

        BlockPos pos = event.getPos();

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        // Если кнехт не соединён — ничего не выдаём.
        if (!connections.isConnected(pos)) {
            return;
        }

        System.out.println("[SHIP ROPE] Connected kxent broken: " + pos);

        // Выдаём канат игроку.
        if (event.getPlayer() instanceof ServerPlayer player) {

            ItemStack ropeStack =
                    new ItemStack(InitItemsShips.HELM_ROPE.get());

            if (!player.getInventory().add(ropeStack)) {
                player.drop(ropeStack, false);
            }

            System.out.println("[SHIP ROPE] Rope returned to: "
                    + player.getName().getString());
        }

        // Удаляем соединение и сбрасываем ROPE у обоих кнехтов.
        connections.removeConnection(level, pos);
    }

    @SubscribeEvent
    public static void onPlayerLogin(
            PlayerEvent.PlayerLoggedInEvent event
    ) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RopeConnectionsSavedData.get(player.serverLevel())
                    .syncTo(player);
        }
    }
    @SubscribeEvent
    public static void onRopeRightClick(
            PlayerInteractEvent.RightClickBlock event
    ) {
        // Только основная рука.
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        var player = event.getEntity();

        // Только пустая основная рука.
        if (!player.getMainHandItem().isEmpty()) {
            return;
        }

        BlockPos pos = event.getPos();

        // Проверяем, что нажали именно на кнехт.
        if (!(event.getLevel().getBlockState(pos).getBlock()
                instanceof KxentBlock)) {
            return;
        }

        // -----------------------------------------------------
        // CLIENT
        // -----------------------------------------------------

        if (event.getLevel().isClientSide()) {

            boolean connected = ClientRopeConnections.getLinks()
                    .stream()
                    .anyMatch(link ->
                            link.first().storagePos().equals(pos)
                                    || link.second().storagePos().equals(pos)
                    );

            if (connected) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }

            return;
        }

        // -----------------------------------------------------
        // SERVER
        // -----------------------------------------------------

        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        if (!connections.isConnected(pos)) {
            return;
        }

        boolean slack = player.isShiftKeyDown();

        System.out.println(
                "[SHIP ROPE WORLD] Right click:"
                        + " pos=" + pos
                        + ", shift=" + slack
        );

        boolean changed = connections.setSlack(
                level,
                pos,
                slack
        );

        System.out.println(
                "[SHIP ROPE WORLD] State changed="
                        + changed
                        + ", requestedSlack=" + slack
        );

        if (changed) {
            player.displayClientMessage(
                    net.minecraft.network.chat.Component.literal(
                            slack
                                    ? "Канат ослаблен."
                                    : "Канат натянут."
                    ),
                    true
            );
        } else {
            player.displayClientMessage(
                    net.minecraft.network.chat.Component.literal(
                            slack
                                    ? "Не удалось ослабить канат."
                                    : "Нельзя натянуть канат: длина превышает 6 блоков."
                    ),
                    true
            );
        }

        // Не допускаем повторной стандартной обработки клика.
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }
    @SubscribeEvent
    public static void onDimensionChange(
            PlayerEvent.PlayerChangedDimensionEvent event
    ) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RopeConnectionsSavedData.get(player.serverLevel())
                    .syncTo(player);
        }
    }
}