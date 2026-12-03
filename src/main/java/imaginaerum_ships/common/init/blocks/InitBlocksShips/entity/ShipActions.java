package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ShipActions {

    public static void place(ServerPlayer player, PlaceOnShipPayload p) {
        ServerLevel level = player.serverLevel();
        if (!(level.getEntity(p.shipId()) instanceof ShipEntity ship)) return;

        InteractionHand hand = p.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof BlockItem item) || item.getBlock() instanceof EntityBlock) return;
        if (!ship.getShipBox().inflate(8).contains(player.getEyePosition())) return;
        if (!ship.canAdd(p.target())) return;

        Vec3 cellOrigin = ship.position().add(p.target().getX(), p.target().getY(), p.target().getZ());
        Vec3 center = cellOrigin.add(0.5, 0.5, 0.5);

        BlockState state = stateFor(player, hand, stack, item.getBlock(), center, p.face());

        // не ставим блок в игрока
        VoxelShape coll = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (!coll.isEmpty() && coll.bounds().move(cellOrigin).intersects(player.getBoundingBox())) return;

        if (!ship.addBlock(p.target(), state)) return;

        level.playSound(null, BlockPos.containing(center), state.getSoundType().getPlaceSound(),
                SoundSource.BLOCKS, 1.0F, 0.8F);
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