package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.interaction;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockEntityUpdatePayload;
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
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.HoneycombItem;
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

        // Переводим координаты попадания в plot.
        BlockPos plotPos = ship.toPlotPos(p.pos());
        Vec3 plotHit = ship.getPlot().toPlot(p.hit());

        BlockHitResult hit = new BlockHitResult(
                plotHit,
                p.face(),
                plotPos,
                false
        );

        BlockState clicked = level.getBlockState(plotPos);

        if (clicked.isAir()) return;

        boolean holdingSomething =
                !player.getMainHandItem().isEmpty()
                        || !player.getOffhandItem().isEmpty();

        boolean skipBlockUse =
                player.isSecondaryUseActive() && holdingSomething;

        // Определяем попадание по жидкости до изменения yaw.
        BlockHitResult fluidHit =
                stack.getItem() instanceof net.minecraft.world.item.BucketItem
                        ? traceFluid(level, player, ship)
                        : null;

        float originalYaw = player.getYRot();

        try {

            // Направление взгляда относительно корабля.
            player.setYRot(originalYaw - ship.getShipYaw());

            // 1. Сначала обрабатываем взаимодействие с блоком.
            if (!skipBlockUse) {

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

                // Ванильное взаимодействие с блоком без предмета.
                if (stack.isEmpty()
                        || itemResult == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {

                    // Кровать на корабле устанавливает точку возрождения
                    // непосредственно в координатах ShipPlot.
                    if (clicked.is(BlockTags.BEDS)
                            && level.dimensionType().bedWorks()) {

                        player.setRespawnPosition(
                                level.dimension(),
                                plotPos,
                                player.getYRot(),
                                false,
                                true
                        );
                        System.out.println(
                                "[SHIP RESPAWN] SET"
                                        + " player=" + player.getGameProfile().getName()
                                        + " ship=" + ship.getId()
                                        + " bed=" + plotPos
                                        + " yaw=" + player.getYRot()
                        );
                        player.swing(hand, true);
                        return;
                    }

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

            if (stack.isEmpty()) return;

            // 2. Обработка ведер.
            if (stack.getItem() instanceof net.minecraft.world.item.BucketItem bucket) {

                InteractionResult result = useBucket(
                        level,
                        player,
                        ship,
                        hand,
                        stack,
                        bucket,
                        hit,
                        fluidHit
                );

                if (result.consumesAction()) {
                    player.swing(hand, true);
                }

                return;
            }

            // 3. Отдельная обработка культур.
            if (stack.getItem() instanceof BlockItem blockItem
                    && blockItem.getBlock() instanceof CropBlock) {

                InteractionResult result = placeCropDirect(
                        level,
                        player,
                        ship,
                        hand,
                        stack,
                        blockItem,
                        hit
                );

                if (result.consumesAction()) {
                    player.swing(hand, true);
                }

                return;
            }

            // 4. Обычная установка блока или использование предмета.
            InteractionResult result = stack.useOn(
                    new UseOnContext(level, player, hand, stack, hit)
            );

            if (result.consumesAction()) {
                player.swing(hand, true);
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

    public static void handleBlockEntityUpdate(
            ShipBlockEntityUpdatePayload payload,
            IPayloadContext ctx
    ) {
        if (ctx.player().level().getEntity(payload.shipId())
                instanceof ShipEntity ship) {

            ship.applyServerBlockEntity(
                    payload.pos(),
                    payload.tag()
            );
        }
    }

    public static void broadcastBlockEntity(
            ShipEntity ship,
            BlockPos pos,
            net.minecraft.nbt.CompoundTag tag
    ) {
        PacketDistributor.sendToPlayersTrackingEntity(
                ship,
                new ShipBlockEntityUpdatePayload(
                        ship.getId(),
                        pos.immutable(),
                        tag.copy()
                )
        );
    }

}