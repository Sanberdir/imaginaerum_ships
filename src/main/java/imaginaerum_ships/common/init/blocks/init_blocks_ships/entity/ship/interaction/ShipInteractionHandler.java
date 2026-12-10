package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.interaction;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockUpdatePayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipBreakPayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.place.ShipPlaceContext;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.place.ShipPlacePayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Клики по блокам корабля. Блоки лежат в настоящих чанках, поэтому всё делает ваниль:
 * двери, люки, калитки, котлы, сундуки — BlockState.useItemOn / useWithoutItem;
 * установка — BlockItem.place; ломание — ServerPlayerGameMode.destroyBlock (дропы, инструмент,
 * block entity). Мы лишь переводим координаты клика в plot.
 */
public final class ShipInteractionHandler {

    private ShipInteractionHandler() {}

    // ------------------------------------------------------------------ ломание

    public static void handleBreak(ShipBreakPayload p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();

        if (!(level.getEntity(p.shipId()) instanceof ShipEntity ship) || ship.getPlot() == null) return;
        if (!canBuild(player) || !inReach(player, ship, p.pos())) return;

        BlockState state = ship.getShipBlockState(p.pos());
        if (state.isAir()) return;

        BlockPos plotPos = ship.toPlotPos(p.pos());

        boolean creative = player.getAbilities().instabuild;
        if (!creative && state.getDestroySpeed(level, plotPos) < 0) return;

        // Дропы вылетают в координатах plot'а — ShipPlotEvents переносит их к кораблю;
        // звук и частицы разрушения переносит ServerLevelMixin.
        player.gameMode.destroyBlock(plotPos);

        if (ship.getBlockCount() == 0) ship.discard();
    }

    // ------------------------------------------------------------------ использование / установка

    public static void handlePlace(ShipPlacePayload p, IPayloadContext ctx) {

        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        System.out.println(
                "[SHIP PLACE] RECEIVED"
                        + " hand=" + p.hand()
                        + " pos=" + p.pos()
                        + " main=" + player.getMainHandItem()
                        + " off=" + player.getOffhandItem()
                        + " secondary=" + player.isSecondaryUseActive()
        );
        if (!(level.getEntity(p.shipId()) instanceof ShipEntity ship) || ship.getPlot() == null) return;
        if (!canBuild(player) || !inReach(player, ship, p.pos())) return;

        BlockPos clickedLocal = p.pos();
        BlockState clicked = ship.getShipBlockState(clickedLocal);
        if (clicked.isAir()) return;

        BlockHitResult hit = new BlockHitResult(
                ship.getPlot().toPlot(p.hit()),
                p.face(),
                ship.toPlotPos(clickedLocal),
                false);

        InteractionHand hand = p.hand();
        ItemStack stack = player.getItemInHand(hand);

        boolean holdingSomething =
                !player.getMainHandItem().isEmpty()
                        || !player.getOffhandItem().isEmpty();

        boolean skipBlockUse =
                player.isSecondaryUseActive() && holdingSomething;
        System.out.println(
                "[SHIP PLACE] BLOCK USE"
                        + " clicked=" + clicked
                        + " stackEmpty=" + stack.isEmpty()
                        + " skipBlockUse=" + skipBlockUse
        );
        if (!skipBlockUse) {
            // Пустая основная рука: сразу вызываем обычное взаимодействие блока.
            if (hand == InteractionHand.MAIN_HAND && stack.isEmpty()) {
                System.out.println("[SHIP PLACE] EMPTY HAND -> useWithoutItem");

                InteractionResult plain = clicked.useWithoutItem(level, player, hit);

                System.out.println("[SHIP PLACE] EMPTY HAND RESULT=" + plain);

                if (plain.consumesAction()) {
                    player.swing(hand, true);
                    return;
                }
            } else {
                ItemInteractionResult withItem =
                        clicked.useItemOn(stack, level, player, hand, hit);

                if (withItem.consumesAction()) {
                    player.swing(hand, true);
                    return;
                }

                if (hand == InteractionHand.MAIN_HAND
                        && (stack.isEmpty()
                        || withItem == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION)) {

                    InteractionResult plain = clicked.useWithoutItem(level, player, hit);

                    if (plain.consumesAction()) {
                        player.swing(hand, true);
                        return;
                    }
                }
            }
        }

        if (stack.isEmpty()) {
            return;
        }


        InteractionResult result;

        if (stack.getItem() instanceof BlockItem blockItem) {
            ShipPlaceContext placeContext =
                    new ShipPlaceContext(ship, player, hand, stack, hit);

            result = blockItem.place(placeContext);

            if (result.consumesAction()) {
                // Реальная позиция установленного блока в plot.
                BlockPos placedPos = placeContext.getClickedPos();

                BlockState placedState = level.getBlockState(placedPos);

                if (!placedState.isAir()) {
                    var sound = placedState.getSoundType();

                    // Переводим координаты plot в координаты настоящего мира.
                    Vec3 worldPos = ShipPlotManager.plotToWorld(
                            level,
                            placedPos.getX() + 0.5,
                            placedPos.getY() + 0.5,
                            placedPos.getZ() + 0.5
                    );

                    if (worldPos != null) {
                        level.playSound(
                                null,
                                worldPos.x,
                                worldPos.y,
                                worldPos.z,
                                sound.getPlaceSound(),
                                net.minecraft.sounds.SoundSource.BLOCKS,
                                (sound.getVolume() + 1.0F) / 2.0F,
                                sound.getPitch() * 0.8F
                        );
                    }
                }
            }
        } else {
            result = stack.useOn(
                    new UseOnContext(level, player, hand, stack, hit)
            );
        }

        if (result.consumesAction()) player.swing(hand, true);
    }

    // ------------------------------------------------------------------ клиент и рассылка

    /** Клиент: применяет изменение, пришедшее с сервера. */
    public static void handleUpdate(ShipBlockUpdatePayload p, IPayloadContext ctx) {
        if (ctx.player().level().getEntity(p.shipId()) instanceof ShipEntity ship) {
            ship.applyServerBlock(p.pos(), p.state());
        }
    }

    public static void broadcast(ShipEntity ship, BlockPos pos, BlockState state) {
        PacketDistributor.sendToPlayersTrackingEntity(ship,
                new ShipBlockUpdatePayload(ship.getId(), pos, state));
    }

    private static boolean canBuild(ServerPlayer player) {
        return !player.isSpectator() && player.gameMode.getGameModeForPlayer() != GameType.ADVENTURE;
    }

    private static boolean inReach(ServerPlayer player, ShipEntity ship, BlockPos local) {
        Vec3 center = ship.localToWorld(Vec3.atCenterOf(local));
        double range = player.blockInteractionRange() + 2.0;
        return player.getEyePosition().distanceToSqr(center) <= range * range;
    }
}