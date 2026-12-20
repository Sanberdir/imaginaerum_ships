package imaginaerum_ships.client;

import imaginaerum_ships.ImaginaerumShips;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipBreakPayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipPicker;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.place.ShipPlacePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID, value = Dist.CLIENT)
public final class ShipClientInteraction {

    /** Блок корабля, на который сейчас смотрит игрок (null — не смотрит). */
    public static ShipPicker.Hit target;

    private static int breakShip = -1;
    private static BlockPos breakPos;
    private static float progress;
    private static int delay;

    private ShipClientInteraction() {}

    @SubscribeEvent
    public static void onTickPre(ClientTickEvent.Pre event) {
        if (delay > 0) delay--;
        target = null;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null
                || mc.screen != null || player.isSpectator()) {
            resetBreak();
            return;
        }

        ShipPicker.Hit hit = ShipPicker.pick(player, player.blockInteractionRange());
        if (hit == null) {
            resetBreak();
            return;
        }

        // Ванильная цель ближе корабля — корабль не трогаем
        HitResult vanilla = mc.hitResult;
        if (vanilla != null && vanilla.getType() != HitResult.Type.MISS
                && vanilla.getLocation().distanceToSqr(player.getEyePosition()) < hit.distSq()) {
            resetBreak();
            return;
        }
        target = hit;

        // Pick block: забираем клик до ванили
        while (mc.options.keyPickItem.consumeClick()) {
            pickShipBlock(hit);
        }

        // Прячем ванильную цель, чтобы ваниль не ломала и не ставила блоки за кораблём
        mc.hitResult = BlockHitResult.miss(hit.worldHit(), Direction.UP, BlockPos.containing(hit.worldHit()));

        tickBreaking(mc, player, hit);
    }

    private static void tickBreaking(Minecraft mc, LocalPlayer player, ShipPicker.Hit hit) {
        if (!mc.options.keyAttack.isDown()) {
            resetBreak();
            return;
        }
        if (delay > 0) return;

        GameType mode = mc.gameMode.getPlayerMode();
        if (mode == GameType.ADVENTURE) return;

        BlockState state = hit.ship().getShipBlockState(hit.pos());
        if (!player.getMainHandItem().getItem().canAttackBlock(state, mc.level, hit.pos(), player)) return;

        if (mode.isCreative()) {
            sendBreak(hit);
            delay = 5;
            return;
        }

        if (hit.ship().getId() != breakShip || !hit.pos().equals(breakPos)) {
            breakShip = hit.ship().getId();
            breakPos = hit.pos();
            progress = 0.0F;
        }

        float speed = state.getDestroyProgress(player, new ShipBlockGetter(hit.ship()), hit.pos());
        if (speed <= 0.0F) return;

        player.swing(InteractionHand.MAIN_HAND);
        progress += speed;

        if (progress >= 1.0F) {
            sendBreak(hit);
            resetBreak();
            delay = 5;
        }
    }

    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {

        if (!event.isUseItem()) {
            return;
        }

        // NeoForge вызывает событие для обеих рук.
        // Отправляем пакет только один раз.
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;

        if (player == null || mc.level == null) {
            return;
        }

        // Получаем актуальное попадание по кораблю.
        ShipPicker.Hit hit = ShipPicker.pick(
                player,
                player.blockInteractionRange()
        );

        if (hit == null) {
            System.out.println("[SHIP ROPE CLIENT] No ship target on right click");
            return;
        }

        // Если обычный блок находится ближе корабля,
        // оставляем взаимодействие ванильному Minecraft.
        HitResult vanilla = mc.hitResult;

        if (vanilla != null
                && vanilla.getType() != HitResult.Type.MISS
                && vanilla.getLocation().distanceToSqr(
                player.getEyePosition()
        ) < hit.distSq()) {

            return;
        }

        target = hit;

        System.out.println(
                "[SHIP PLACE CLIENT] Sending interaction:"
                        + " ship=" + hit.ship().getId()
                        + ", pos=" + hit.pos()
                        + ", hand=" + event.getHand()
                        + ", sneaking=" + player.isShiftKeyDown()
        );

        PacketDistributor.sendToServer(new ShipPlacePayload(
                hit.ship().getId(),
                hit.pos(),
                hit.face(),
                hit.localHit(),
                InteractionHand.MAIN_HAND
        ));

        event.setSwingHand(true);
        event.setCanceled(true);
    }
    /** Аналог Minecraft.pickBlock() для блока корабля. */
    private static void pickShipBlock(ShipPicker.Hit hit) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null) return;

        BlockState state = hit.ship().getShipBlockState(hit.pos());
        if (state.isAir()) return;

        // Для getCloneItemStack нужны координаты plot'а — именно там реально лежит блок.
        BlockPos plotPos = hit.ship().toPlotPos(hit.pos());
        BlockHitResult plotHit = new BlockHitResult(
                hit.ship().getPlot().toPlot(hit.localHit()),
                hit.face(),
                plotPos,
                false
        );

        ItemStack picked = state.getCloneItemStack(plotHit, mc.level, plotPos, player);
        if (picked.isEmpty()) return;

        Inventory inventory = player.getInventory();

        if (player.getAbilities().instabuild) {
            // Креатив: кладём предмет в выбранный слот хотбара и синхронизируем с сервером.
            inventory.setPickedItem(picked);
            mc.gameMode.handleCreativeModeItemAdd(
                    player.getItemInHand(InteractionHand.MAIN_HAND),
                    36 + inventory.selected
            );
            return;
        }

        // Выживание: ищем такой предмет в инвентаре.
        int slot = inventory.findSlotMatchingItem(picked);
        if (slot == -1) return;

        if (Inventory.isHotbarSlot(slot)) {
            inventory.selected = slot;
        } else {
            mc.gameMode.handlePickItem(slot);
        }
    }
    private static void sendBreak(ShipPicker.Hit hit) {
        PacketDistributor.sendToServer(new ShipBreakPayload(hit.ship().getId(), hit.pos()));
    }

    private static void resetBreak() {
        breakShip = -1;
        breakPos = null;
        progress = 0.0F;
    }
}