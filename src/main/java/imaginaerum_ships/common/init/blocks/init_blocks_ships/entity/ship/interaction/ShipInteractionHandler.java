package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.interaction;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockUpdatePayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.place.ShipPlacePayload;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class ShipInteractionHandler {

    private ShipInteractionHandler() {}
    private static final java.util.Map<java.util.UUID, Long> LAST_PLACE = new java.util.HashMap<>();
    // ------------------------------------------------------------------
    // Взаимодействие с кораблём
    // ------------------------------------------------------------------
    private static boolean canBuild(ServerPlayer player) {
        return !player.isSpectator()
                && player.gameMode.getGameModeForPlayer() != GameType.ADVENTURE;
    }
    public static void handlePlace(ShipPlacePayload p, IPayloadContext ctx) {

        if (!(ctx.player() instanceof ServerPlayer player)) return;

        ServerLevel level = player.serverLevel();

        if (!(level.getEntity(p.shipId()) instanceof ShipEntity ship)) return;
        if (ship.getPlot() == null) return;

        if (!canBuild(player)) return;
        if (!inReach(player, ship, p.pos())) return;
        long now = level.getGameTime();
        Long last = LAST_PLACE.put(player.getUUID(), now);
        if (last != null && last == now) return;
        InteractionHand hand = p.hand();
        ItemStack stack = player.getItemInHand(hand);

        // Позиция блока в plot.
        BlockPos plotPos = ship.toPlotPos(p.pos());

        // Точка попадания также переводится в plot.
        Vec3 plotHit = ship.getPlot().toPlot(p.hit());

        BlockHitResult hit = new BlockHitResult(
                plotHit,
                p.face(),
                plotPos,
                false
        );

        /*
         * Важно: получаем блок непосредственно из настоящего Level.
         * Level.getBlockState обращается к plot-чанку через существующие Mixin.
         */
        BlockState clicked = level.getBlockState(plotPos);
        System.out.println(
                "[SHIP PLACE] " +
                        "localPos=" + p.pos() +
                        " plotPos=" + plotPos +
                        " face=" + p.face() +
                        " localHit=" + p.hit() +
                        " plotHit=" + plotHit +
                        " clicked=" + clicked +
                        " item=" + stack
        );
        if (clicked.isAir()) return;

        boolean holdingSomething =
                !player.getMainHandItem().isEmpty()
                        || !player.getOffhandItem().isEmpty();

        boolean skipBlockUse =
                player.isSecondaryUseActive() && holdingSomething;

        // Поворачиваем взгляд относительно корабля на время взаимодействия.
        float originalYaw = player.getYRot();
        float localYaw = originalYaw - ship.getShipYaw();
        BlockHitResult fluidHit = stack.getItem() instanceof net.minecraft.world.item.BucketItem
                ? traceFluid(level, player, ship) : null;
        try {
            player.setYRot(localYaw);

            if (!skipBlockUse) {

                /*
                 * Сначала штатное взаимодействие предмета с блоком.
                 */
                ItemInteractionResult itemResult = clicked.useItemOn(
                        stack,
                        level,
                        player,
                        hand,
                        hit
                );

                if (itemResult.consumesAction()) {
                    player.swing(hand, true);
                    return;
                }

                /*
                 * Если предмет пустой или блок передал взаимодействие
                 * стандартному обработчику блока, вызываем useWithoutItem.
                 */
                if (stack.isEmpty()
                        || itemResult == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {

                    InteractionResult blockResult = clicked.useWithoutItem(
                            level,
                            player,
                            hit
                    );

                    if (blockResult.consumesAction()) {
                        player.swing(hand, true);
                        return;
                    }
                }
            }

            if (stack.isEmpty()) {
                return;
            }

            /*
             * Не вызываем ServerPlayerGameMode.useItemOn:
             * он проверяет дистанцию в координатах plot.
             *
             * ItemStack.useOn запускает обычный путь использования предмета.
             * Для семян это приводит к BlockItem.place и штатной проверке
             * возможности установки растения.
             */
            if (stack.getItem() instanceof net.minecraft.world.item.BlockItem blockItem) {
                net.minecraft.world.item.context.BlockPlaceContext placeContext =
                        new net.minecraft.world.item.context.BlockPlaceContext(
                                new UseOnContext(level, player, hand, stack, hit)
                        );

                BlockPos placementPos = placeContext.getClickedPos();

                if (!level.getBlockState(placementPos).canBeReplaced(placeContext)) {
                    placementPos = placementPos.relative(placeContext.getClickedFace());
                }

                BlockState placementState = blockItem.getBlock().defaultBlockState();
                BlockState belowState = level.getBlockState(placementPos.below());

                System.out.println("[SHIP SEED DEBUG] below=" + belowState);
                System.out.println("[SHIP SEED DEBUG] isFarmland="
                        + belowState.is(Blocks.FARMLAND));
                System.out.println("[SHIP SEED DEBUG] isDirtTag="
                        + belowState.is(BlockTags.DIRT));
                System.out.println("[SHIP SEED DEBUG] sameFarmlandBlock="
                        + (belowState.getBlock() == Blocks.FARMLAND));
                System.out.println("[SHIP SEED DEBUG] worldBorder="
                        + level.getWorldBorder().isWithinBounds(placementPos));
                System.out.println("[SHIP SEED DEBUG] buildHeight="
                        + level.isOutsideBuildHeight(placementPos));
                BlockPos belowPos = placementPos.below();

                var chunk = level.getChunk(
                        placementPos.getX() >> 4,
                        placementPos.getZ() >> 4
                );

                System.out.println("[SHIP SEED DEBUG] chunkClass="
                        + chunk.getClass().getName());

                System.out.println("[SHIP SEED DEBUG] chunkBelow="
                        + chunk.getBlockState(belowPos));

                System.out.println("[SHIP SEED DEBUG] levelBelow="
                        + level.getBlockState(belowPos));

                System.out.println("[SHIP SEED DEBUG] sameChunkAndLevel="
                        + chunk.getBlockState(belowPos).equals(level.getBlockState(belowPos)));

                System.out.println("[SHIP SEED DEBUG] farmlandSturdyUp="
                        + belowState.isFaceSturdy(
                        level,
                        belowPos,
                        net.minecraft.core.Direction.UP
                ));

                System.out.println("[SHIP SEED DEBUG] wheatCanSurvive="
                        + Blocks.WHEAT.defaultBlockState().canSurvive(level, placementPos));
                System.out.println("[SHIP SEED DEBUG] farmlandDefaultIsDirt="
                        + Blocks.FARMLAND.defaultBlockState().is(BlockTags.DIRT));

                System.out.println("[SHIP SEED DEBUG] farmlandDefault="
                        + Blocks.FARMLAND.defaultBlockState());

                System.out.println("[SHIP SEED DEBUG] wheatClass="
                        + Blocks.WHEAT.getClass().getName());

                System.out.println("[SHIP SEED DEBUG] wheatCanSurviveAt="
                        + Blocks.WHEAT.defaultBlockState().canSurvive(
                        level,
                        placementPos
                ));
            }
            if (stack.getItem() instanceof net.minecraft.world.item.BucketItem bucket) {
                InteractionResult r = useBucket(level, player, ship, hand, stack, bucket, hit, fluidHit);
                if (r.consumesAction()) player.swing(hand, true);
                return;
            }
            if (stack.getItem() instanceof BlockItem blockItem
                    && blockItem.getBlock() instanceof CropBlock) {

                InteractionResult result = placeCropDirect(
                        level, player, ship, hand, stack, blockItem, hit
                );

                if (result.consumesAction()) {
                    player.swing(hand, true);
                }

                return;
            }
            BlockPlaceContext placeContext = new BlockPlaceContext(
                    new UseOnContext(level, player, hand, stack, hit)
            );
            BlockPos placementPos = placeContext.getClickedPos();

            if (!level.getBlockState(placementPos).canBeReplaced(placeContext)) {
                placementPos = placementPos.relative(placeContext.getClickedFace());
            }

            BlockPos localPlacementPos = ship.getPlot().toLocal(placementPos);

            InteractionResult result = stack.useOn(
                    new UseOnContext(level, player, hand, stack, hit)
            );

            if (result.consumesAction()) {
                player.swing(hand, true);

                BlockState placedState = level.getBlockState(placementPos);

                playPlacementSound(
                        level,
                        ship,
                        localPlacementPos,
                        placedState
                );
                for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    BlockPos p2 = placementPos.relative(dir);
                    BlockState s2 = level.getBlockState(p2);
                    if (s2.getBlock() instanceof net.minecraft.world.level.block.BedBlock) {
                        System.out.println("[SHIP BED] local=" + ship.getPlot().toLocal(p2) + " state=" + s2
                                + " be=" + level.getBlockEntity(p2));
                    }
                }
                System.out.println("[SHIP BED] placed=" + placedState + " be=" + level.getBlockEntity(placementPos));
            }

        } finally {
            player.setYRot(originalYaw);
        }
    }
    private static BlockHitResult traceFluid(ServerLevel level, ServerPlayer player, ShipEntity ship) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(player.blockInteractionRange()));

        return level.clip(new net.minecraft.world.level.ClipContext(
                ship.worldToPlot(eye), ship.worldToPlot(end),
                net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY,
                player));
    }
    private static InteractionResult useBucket(ServerLevel level, ServerPlayer player, ShipEntity ship,
                                               InteractionHand hand, ItemStack stack,
                                               net.minecraft.world.item.BucketItem bucket,
                                               BlockHitResult hit,
                                               BlockHitResult fluidHit) {
        BlockPos clickedPos = hit.getBlockPos();
        BlockState clicked = level.getBlockState(clickedPos);
       Fluid content = bucket.content;

        // Пустое ведро: забираем жидкость из waterlogged-блока (или из самого блока жидкости).
        if (content == Fluids.EMPTY) {
            if (fluidHit == null || fluidHit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
                return InteractionResult.PASS;
            }
            clickedPos = fluidHit.getBlockPos();
            clicked = level.getBlockState(clickedPos);
            if (clicked.getBlock() instanceof net.minecraft.world.level.block.BucketPickup pickup) {
                ItemStack filled = pickup.pickupBlock(player, level, clickedPos, clicked);
                if (filled.isEmpty()) return InteractionResult.FAIL;

                Vec3 w = ship.plotToWorld(Vec3.atCenterOf(clickedPos));
                pickup.getPickupSound(clicked).ifPresent(s ->
                        level.playSound(null, w.x, w.y, w.z, s, SoundSource.BLOCKS, 1.0F, 1.0F));

                player.awardStat(Stats.ITEM_USED.get(stack.getItem()));
                player.setItemInHand(hand,
                        net.minecraft.world.item.ItemUtils.createFilledResult(stack, player, filled));
                return InteractionResult.CONSUME;
            }
            return InteractionResult.PASS;
        }

        // Полное ведро: выливаем как в ванили.
        BlockPos target = clicked.getBlock() instanceof net.minecraft.world.level.block.LiquidBlockContainer
                && content == net.minecraft.world.level.material.Fluids.WATER
                ? clickedPos
                : clickedPos.relative(hit.getDirection());

        if (!ship.canHoldBlockAt(ship.getPlot().toLocal(target))) return InteractionResult.FAIL;
        if (!bucket.emptyContents(player, level, target, hit)) return InteractionResult.FAIL;

        player.awardStat(Stats.ITEM_USED.get(stack.getItem()));
        player.setItemInHand(hand, net.minecraft.world.item.ItemUtils.createFilledResult(
                stack, player, new ItemStack(net.minecraft.world.item.Items.BUCKET)));
        return InteractionResult.CONSUME;
    }
    private static void playPlacementSound(
            ServerLevel level,
            ShipEntity ship,
            BlockPos localPos,
            BlockState state
    ) {
        Vec3 worldPos = ship.localToWorld(Vec3.atCenterOf(localPos));
        SoundType sound = state.getSoundType();

        level.playSound(
                null,
                worldPos.x,
                worldPos.y,
                worldPos.z,
                sound.getPlaceSound(),
                SoundSource.BLOCKS,
                (sound.getVolume() + 1.0F) / 2.0F,
                sound.getPitch() * 0.8F
        );
    }
    private static InteractionResult placeCropDirect(
            ServerLevel level,
            ServerPlayer player,
            ShipEntity ship,
            InteractionHand hand,
            ItemStack stack,
            BlockItem blockItem,
            BlockHitResult hit
    ) {
        BlockPlaceContext context = new BlockPlaceContext(
                new UseOnContext(level, player, hand, stack, hit)
        );

        // Позиция размещения в координатах plot.
        BlockPos plotPos = context.getClickedPos();

        // Для ванильных культур требуется пашня.
        if (!level.getBlockState(plotPos.below()).is(Blocks.FARMLAND)) {
            return InteractionResult.FAIL;
        }

        if (!context.canPlace()) {
            return InteractionResult.FAIL;
        }

        // Переводим координаты plot в локальные координаты корабля.
        BlockPos localPos = ship.getPlot().toLocal(plotPos);

        if (!ship.canHoldBlockAt(localPos)) {
            return InteractionResult.FAIL;
        }

        BlockState state = blockItem.getBlock().getStateForPlacement(context);

        if (state == null) {
            return InteractionResult.FAIL;
        }

        // Устанавливаем культуру в настоящем ShipPlotChunk.
        if (!level.setBlock(plotPos, state, Block.UPDATE_ALL)) {
            return InteractionResult.FAIL;
        }

        // Воспроизводим звук в мировых координатах корабля.
        playPlacementSound(level, ship, localPos, state);

        player.awardStat(Stats.ITEM_USED.get(stack.getItem()));

        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }

        return InteractionResult.CONSUME;
    }
    // ------------------------------------------------------------------
    // Проверка расстояния
    // ------------------------------------------------------------------

    private static boolean inReach(
            ServerPlayer player,
            ShipEntity ship,
            BlockPos local
    ) {
        Vec3 center = ship.localToWorld(Vec3.atCenterOf(local));

        double range = player.blockInteractionRange() + 2.0;

        return player.getEyePosition().distanceToSqr(center)
                <= range * range;
    }

    // ------------------------------------------------------------------
    // Синхронизация блоков
    // ------------------------------------------------------------------

    public static void handleUpdate(
            ShipBlockUpdatePayload p,
            IPayloadContext ctx
    ) {
        if (ctx.player().level().getEntity(p.shipId()) instanceof ShipEntity ship) {
            ship.applyServerBlock(p.pos(), p.state());
        }
    }

    public static void broadcast(
            ShipEntity ship,
            BlockPos pos,
            BlockState state
    ) {
        PacketDistributor.sendToPlayersTrackingEntity(
                ship,
                new ShipBlockUpdatePayload(ship.getId(), pos, state)
        );
    }
}