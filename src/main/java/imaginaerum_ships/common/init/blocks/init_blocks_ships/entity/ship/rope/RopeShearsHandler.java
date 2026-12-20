package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        bus = EventBusSubscriber.Bus.GAME
)
public final class RopeShearsHandler {

    // ID предмета каната в реестре.
    private static final ResourceLocation ROPE_ITEM_ID =
            ResourceLocation.fromNamespaceAndPath(
                    ImaginaerumShips.MOD_ID,
                    "helm_rope"
            );

    private RopeShearsHandler() {}

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {

        // Обрабатываем только сервер.
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        // Только первое нажатие, а не удержание кнопки.
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) {
            return;
        }

        var player = event.getEntity();

        // Обязательно Shift.
        if (!player.isShiftKeyDown()) {
            return;
        }

        if (!event.getItemStack().isEmpty()) {
            return;
        }

        BlockPos pos = event.getPos();

        // Только кнехт.
        if (!(level.getBlockState(pos).getBlock() instanceof KxentBlock)) {
            return;
        }

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        // Нет каната — обычное взаимодействие.
        if (!connections.isConnected(pos)) {
            return;
        }

        // Запрещаем обычное разрушение блока.
        event.setCanceled(true);

// Удаляем соединение и сбрасываем ROPE у обоих кнехтов.
        connections.removeConnection(level, pos);

        // Возвращаем предмет каната.
        Item ropeItem = BuiltInRegistries.ITEM.get(ROPE_ITEM_ID);

        if (ropeItem != Items.AIR) {
            ItemStack ropeStack = new ItemStack(ropeItem);

            // Сначала пробуем положить в инвентарь.
            if (!player.getInventory().add(ropeStack)) {
                // Если места нет — выбрасываем рядом с игроком.
                player.drop(ropeStack, false);
            }
        } else {
            System.out.println(
                    "[SHIP ROPE] ERROR: Rope item not found: " + ROPE_ITEM_ID
            );
        }

    }

    @SubscribeEvent
    public static void onKxentBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        BlockPos pos = event.getPos();

        if (!(event.getState().getBlock() instanceof KxentBlock)) {
            return;
        }

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        // Если кнехт не был соединён — ничего не выдаём.
        if (!connections.isConnected(pos)) {
            return;
        }

        var player = event.getPlayer();

        ItemStack ropeStack =
                new ItemStack(imaginaerum_ships.common.init.item.InitItemsShips.HELM_ROPE.get());

        if (!player.getInventory().add(ropeStack)) {
            player.drop(ropeStack, false);
        }

        // Удаляем соединение и сбрасываем ROPE у обоих кнехтов.
        connections.removeConnection(level, pos);

        System.out.println("[SHIP ROPE] Rope returned to player: " + pos);
    }
}