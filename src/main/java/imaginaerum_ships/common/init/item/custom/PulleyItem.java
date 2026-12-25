package imaginaerum_ships.common.init.item.custom;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.PulleyBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopePulleyPlacement;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

public final class PulleyItem extends BlockItem {

    public PulleyItem(Block block, Item.Properties properties) {
        super(block, properties);
    }

    // =====================================================
    // RIGHT CLICK ON BLOCK
    // =====================================================

    @Override
    public InteractionResult useOn(UseOnContext context) {

        Level level = context.getLevel();
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();

        if (player != null) {

            RopePulleyPlacement.Hit hit =
                    RopePulleyPlacement.findNearest(level, player);

            if (hit != null) {

                if (level.isClientSide) {
                    return InteractionResult.SUCCESS;
                }

                if (!(level instanceof ServerLevel serverLevel)
                        || !RopePulleyPlacement.place(
                        serverLevel,
                        player,
                        stack,
                        hit
                )) {
                    return InteractionResult.FAIL;
                }

                return InteractionResult.CONSUME;
            }
        }

        // Если канат не найден, обычная установка PulleyBlock.
        return super.useOn(context);
    }

    // =====================================================
    // RIGHT CLICK IN AIR
    // =====================================================

    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level,
            Player player,
            InteractionHand hand
    ) {
        ItemStack stack = player.getItemInHand(hand);

        RopePulleyPlacement.Hit hit =
                RopePulleyPlacement.findNearest(level, player);

        if (hit != null) {

            if (level.isClientSide) {
                return InteractionResultHolder.success(stack);
            }

            if (!(level instanceof ServerLevel serverLevel)
                    || !RopePulleyPlacement.place(
                    serverLevel,
                    player,
                    stack,
                    hit
            )) {
                return InteractionResultHolder.fail(stack);
            }

            return InteractionResultHolder.consume(stack);
        }

        // Обычное поведение BlockItem.
        return super.use(level, player, hand);
    }
}