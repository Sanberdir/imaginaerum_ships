package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ShipInteractions {
    private ShipInteractions() {}

    /** Что изменить в корабле и как это показать */
    public record Result(Map<BlockPos, BlockState> changes, SoundEvent sound, int levelEvent,
                         boolean damageTool, boolean consumeItem) {
        public static Result single(BlockPos pos, BlockState state, SoundEvent sound, int event,
                                    boolean damageTool, boolean consume) {
            return new Result(Map.of(pos, state), sound, event, damageTool, consume);
        }
    }

    public record Ctx(ServerPlayer player, ShipEntity ship, BlockPos local, BlockState state,
                      InteractionHand hand, ItemStack stack, Direction face, Vec3 hit) {
        /** Эквивалентная позиция в мире (для контекстов и частиц) */
        public BlockPos worldPos() {
            return BlockPos.containing(ship.position().add(local.getX() + 0.5, local.getY() + 0.5, local.getZ() + 0.5));
        }
        public Vec3 worldHit() { return ship.position().add(hit); }
    }

    /** Вернуть null, если обработчик не подходит */
    public interface Handler { Result handle(Ctx ctx); }

    public static final List<Handler> BLOCK_USE = new ArrayList<>();  // клик без учёта предмета
    public static final List<Handler> ITEM_USE = new ArrayList<>();   // клик предметом (инструменты)

    /** Клиент: стоит ли вообще отправлять клик на сервер с этим предметом */
    public static boolean isInteractive(ItemStack s) {
        if (s.isEmpty()) return true;
        if (s.getItem() instanceof BlockItem bi) return !(bi.getBlock() instanceof EntityBlock);
        return s.is(Items.HONEYCOMB)
                || s.canPerformAction(ItemAbilities.AXE_STRIP)
                || s.canPerformAction(ItemAbilities.AXE_SCRAPE)
                || s.canPerformAction(ItemAbilities.AXE_WAX_OFF);
    }

    static {
        // --- инструменты ---
        ITEM_USE.add(c -> tool(c, ItemAbilities.AXE_STRIP, SoundEvents.AXE_STRIP, 0));       // обтесать кору
        ITEM_USE.add(c -> tool(c, ItemAbilities.AXE_SCRAPE, SoundEvents.AXE_SCRAPE, 3005));  // соскоблить окисление
        ITEM_USE.add(c -> tool(c, ItemAbilities.AXE_WAX_OFF, SoundEvents.AXE_WAX_OFF, 3004)); // снять воск
        ITEM_USE.add(c -> {                                                                   // вощить медь
            if (!c.stack().is(Items.HONEYCOMB)) return null;
            return HoneycombItem.getWaxed(c.state())
                    .map(s -> Result.single(c.local(), s, SoundEvents.HONEYCOMB_WAX_ON, 3003, false, true))
                    .orElse(null);
        });

        // --- двери, люки, калитки ---
        BLOCK_USE.add(c -> {
            BlockState s = c.state();
            if (s.is(BlockTags.WOODEN_DOORS) && s.hasProperty(DoorBlock.OPEN)) {
                boolean open = !s.getValue(DoorBlock.OPEN);
                Map<BlockPos, BlockState> ch = new HashMap<>();
                ch.put(c.local(), s.setValue(DoorBlock.OPEN, open));
                BlockPos other = c.local().relative(
                        s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN);
                BlockState os = c.ship().getBlocks().get(other);
                if (os != null && os.is(s.getBlock())) ch.put(other, os.setValue(DoorBlock.OPEN, open));
                return new Result(ch, open ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE, 0, false, false);
            }
            if (s.is(BlockTags.WOODEN_TRAPDOORS) && s.hasProperty(TrapDoorBlock.OPEN)) {
                boolean open = !s.getValue(TrapDoorBlock.OPEN);
                return Result.single(c.local(), s.setValue(TrapDoorBlock.OPEN, open),
                        open ? SoundEvents.WOODEN_TRAPDOOR_OPEN : SoundEvents.WOODEN_TRAPDOOR_CLOSE, 0, false, false);
            }
            if (s.is(BlockTags.FENCE_GATES) && s.hasProperty(FenceGateBlock.OPEN)) {
                boolean open = !s.getValue(FenceGateBlock.OPEN);
                if (open) {
                    Direction pd = c.player().getDirection();
                    if (s.getValue(FenceGateBlock.FACING) == pd.getOpposite()) s = s.setValue(FenceGateBlock.FACING, pd);
                }
                return Result.single(c.local(), s.setValue(FenceGateBlock.OPEN, open),
                        open ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE, 0, false, false);
            }
            return null;
        });
    }

    /** Любая способность инструмента, которая меняет состояние блока (ваниль и моды) */
    private static Result tool(Ctx c, ItemAbility ability, SoundEvent sound, int levelEvent) {
        if (!c.stack().canPerformAction(ability)) return null;
        UseOnContext uc = new UseOnContext(c.player().serverLevel(), c.player(), c.hand(), c.stack(),
                new BlockHitResult(c.worldHit(), c.face(), c.worldPos(), false));
        BlockState out = c.state().getToolModifiedState(uc, ability, false);
        if (out == null || out == c.state()) return null;
        return Result.single(c.local(), out, sound, levelEvent, true, false);
    }
}
