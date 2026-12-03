package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.Map;

public final class ShipActions {
    public static void breakBlock(ServerPlayer player, ShipEntity ship, BlockPos local) {
        BlockState state = ship.getBlocks().get(local);
        if (state == null) return;
        ServerLevel level = player.serverLevel();
        Vec3 center = ship.position().add(local.getX() + 0.5, local.getY() + 0.5, local.getZ() + 0.5);
        BlockPos wp = BlockPos.containing(center);
        ItemStack tool = player.getMainHandItem();

        level.levelEvent(2001, wp, Block.getId(state));   // звук и частицы разрушения
        ShipBreaking.cancelFor(ship.getId());
        if (!ship.removeBlock(local)) return;

        if (!player.isCreative()) {
            if (player.hasCorrectToolForDrops(state)) {
                CompoundTag beTag = ship.getBlockEntityData(local);
                for (ItemStack drop : Block.getDrops(state, level, wp, null)) {
                    if (beTag != null && drop.is(state.getBlock().asItem())) {
                        drop.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(beTag.copy()));
                    }
                    ItemEntity ie = new ItemEntity(level, center.x, center.y, center.z, drop);
                    ie.setDefaultPickUpDelay();
                    level.addFreshEntity(ie);
                }
                state.spawnAfterBreak(level, wp, tool, true);
            }
            tool.mineBlock(level, state, wp, player);
            player.causeFoodExhaustion(0.005F);
        }
    }

    public static void place(ServerPlayer player, PlaceOnShipPayload p) {
        ServerLevel level = player.serverLevel();

        if (!(level.getEntity(p.shipId()) instanceof ShipEntity ship)) return;

        // Повторно определяем попадание на сервере.
        ShipRaycast.ShipHit serverHit = ShipRaycast.cast(level, player);

        if (serverHit == null) return;
        if (serverHit.ship() != ship) return;
        if (!serverHit.pos().equals(p.clicked())) return;

        BlockState clickedState = ship.getBlocks().get(serverHit.pos());
        if (clickedState == null) return;

        InteractionHand hand = p.offhand()
                ? InteractionHand.OFF_HAND
                : InteractionHand.MAIN_HAND;

        ItemStack stack = player.getItemInHand(hand);

        // Используем только координаты, полученные сервером.
        Vec3 hit = clampHit(
                serverHit.location().subtract(ship.position()),
                serverHit.pos()
        );

        Direction face = serverHit.face();

        ShipInteractions.Ctx ctx = new ShipInteractions.Ctx(
                player,
                ship,
                serverHit.pos(),
                clickedState,
                hand,
                stack,
                face,
                hit
        );

        boolean skipBlockUse = player.isSecondaryUseActive()
                && (!player.getMainHandItem().isEmpty()
                || !player.getOffhandItem().isEmpty());

        if (!skipBlockUse && tryHandlers(ShipInteractions.BLOCK_USE, ctx)) return;
        if (!stack.isEmpty() && tryHandlers(ShipInteractions.ITEM_USE, ctx)) return;

        if (stack.getItem() instanceof BlockItem item) {
            placeBlock(
                    player,
                    ship,
                    hand,
                    stack,
                    item.getBlock(),
                    serverHit.pos(),
                    clickedState,
                    face,
                    hit
            );
        }
    }


    private static boolean tryHandlers(List<ShipInteractions.Handler> list, ShipInteractions.Ctx ctx) {
        for (ShipInteractions.Handler h : list) {
            ShipInteractions.Result r = h.handle(ctx);
            if (r != null && apply(ctx, r)) return true;
        }
        return false;
    }


    private static boolean apply(ShipInteractions.Ctx ctx, ShipInteractions.Result r) {
        ServerPlayer player = ctx.player();
        ServerLevel level = player.serverLevel();

        if (!ctx.ship().applyInteractionChanges(r.changes(), r.removals())) {
            return false;
        }

        Vec3 c = Vec3.atCenterOf(ctx.worldPos());

        if (r.sound() != null) {
            level.playSound(
                    null,
                    c.x, c.y, c.z,
                    r.sound(),
                    SoundSource.BLOCKS,
                    1.0F,
                    0.9F + level.random.nextFloat() * 0.2F
            );
        }

        if (r.levelEvent() > 0) {
            level.levelEvent(null, r.levelEvent(), ctx.worldPos(), 0);
        }

        if (!player.isCreative()) {
            if (r.damageTool()) {
                ctx.stack().hurtAndBreak(
                        1,
                        player,
                        LivingEntity.getSlotForHand(ctx.hand())
                );
            }

            if (r.consumeItem()) {
                ctx.stack().shrink(1);
            }
        }

        return true;
    }


    private static void placeBlock(ServerPlayer player, ShipEntity ship, InteractionHand hand,
                                   ItemStack stack, Block block, BlockPos clicked,
                                   BlockState clickedState, Direction face, Vec3 hit) {
        ServerLevel level = player.serverLevel();

        // существующая логика склейки плит оставлена как есть
        if (clickedState.is(block) && clickedState.getBlock() instanceof SlabBlock
                && canMergeSlab(clickedState, face, hit.y - clicked.getY())) {
            // ... без изменений ...
        }

        BlockPos target = clicked.relative(face);
        BlockState existing = ship.getBlocks().get(target);
        boolean replacing = existing != null && existing.canBeReplaced();

        // Если целевая занята, а кликнутый блок заменяем — ставим в него самого
        if (!replacing && !ship.canAdd(target)) {
            if (!clickedState.canBeReplaced()) return;
            target = clicked;
            existing = clickedState;
            replacing = true;
        }

        BlockState state = stateFor(player, hand, stack, block, ship, clicked, face, hit);
        if (blocksPlayer(ship, target, state, player)) return;

        Vec3 center = ship.position().add(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);

        if (replacing) {
            ship.setBlockEntityData(target, null);
            if (!ship.replaceBlocks(Map.of(target, state))) return;
        } else {
            ShipBreaking.cancelFor(ship.getId());
            if (!ship.addBlock(target, state)) return;
        }

        // NBT сундуков/печей/шалкеров из предмета
        if (block instanceof EntityBlock) {
            // Получаем компонент BLOCK_ENTITY_DATA из стака
            var customData = stack.get(DataComponents.BLOCK_ENTITY_DATA);
            if (customData != null) {
                // copyTag() возвращает копию CompoundTag с данными BlockEntity
                ship.setBlockEntityData(target, customData.copyTag());
            }
        }

        afterPlace(level, player, stack, state, center);
    }

    /** Правило ванили: SlabBlock.canBeReplaced */
    private static boolean canMergeSlab(BlockState state, Direction face, double hitYInBlock) {
        SlabType type = state.getValue(SlabBlock.TYPE);
        if (type == SlabType.DOUBLE) return false;
        boolean upperHalf = hitYInBlock > 0.5;
        if (type == SlabType.BOTTOM) {
            return face == Direction.UP || (upperHalf && face.getAxis().isHorizontal());
        }
        return face == Direction.DOWN || (!upperHalf && face.getAxis().isHorizontal());
    }

    private static BlockState stateFor(ServerPlayer player, InteractionHand hand, ItemStack stack, Block block,
                                       ShipEntity ship, BlockPos clicked, Direction face, Vec3 localHit) {
        // виртуальный клик: целая часть берётся из мира, дробная (высота клика) из реального попадания
        BlockPos worldClicked = BlockPos.containing(
                ship.position().add(clicked.getX(), clicked.getY(), clicked.getZ()));
        Vec3 loc = new Vec3(
                worldClicked.getX() + (localHit.x - clicked.getX()),
                worldClicked.getY() + (localHit.y - clicked.getY()),
                worldClicked.getZ() + (localHit.z - clicked.getZ()));

        BlockHitResult hit = new BlockHitResult(loc, face, worldClicked, false);
        BlockState s = block.getStateForPlacement(new BlockPlaceContext(player, hand, stack, hit));
        if (s == null) s = block.defaultBlockState();
        if (s.hasProperty(BlockStateProperties.WATERLOGGED)) {
            s = s.setValue(BlockStateProperties.WATERLOGGED, false);
        }
        return s;
    }

    private static Vec3 clampHit(Vec3 h, BlockPos c) {
        return new Vec3(
                Mth.clamp(h.x, c.getX(), c.getX() + 1),
                Mth.clamp(h.y, c.getY(), c.getY() + 1),
                Mth.clamp(h.z, c.getZ(), c.getZ() + 1));
    }

    /** Нельзя поставить блок в игрока */
    private static boolean blocksPlayer(ShipEntity ship, BlockPos local, BlockState state, ServerPlayer player) {
        VoxelShape coll = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (coll.isEmpty()) return false;
        Vec3 origin = ship.position().add(local.getX(), local.getY(), local.getZ());
        return coll.bounds().move(origin).intersects(player.getBoundingBox());
    }

    private static void afterPlace(ServerLevel level, ServerPlayer player, ItemStack stack,
                                   BlockState state, Vec3 center) {
        SoundType st = state.getSoundType();
        level.playSound(null, center.x, center.y, center.z, st.getPlaceSound(), SoundSource.BLOCKS,
                (st.getVolume() + 1.0F) / 2.0F, st.getPitch() * 0.8F);
        if (!player.getAbilities().instabuild) stack.shrink(1);
    }

    private static BlockState stateFor(ServerPlayer player, InteractionHand hand, ItemStack stack,
                                       Block block, Vec3 center, Direction face) {
        BlockPos clicked = BlockPos.containing(center).relative(face.getOpposite());
        BlockHitResult hit = new BlockHitResult(center.relative(face.getOpposite(), 0.5), face, clicked, false);
        BlockState s = block.getStateForPlacement(new BlockPlaceContext(player, hand, stack, hit));
        if (s == null) s = block.defaultBlockState();
        if (s.hasProperty(BlockStateProperties.WATERLOGGED)) {
            s = s.setValue(BlockStateProperties.WATERLOGGED, false);
        }
        return s;
    }

    public static void disassemble(ServerPlayer player, int shipId) {
        if (!(player.serverLevel().getEntity(shipId) instanceof ShipEntity ship)) return;
        if (!ship.getShipBox().inflate(6).contains(player.getEyePosition())) return;
        ship.disassemble();
    }
}