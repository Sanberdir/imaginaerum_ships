package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

import java.util.*;

public final class ShipInteractions {
    private ShipInteractions() {}

    /** Что изменить в корабле и как это показать */
    public record Result(Map<BlockPos, BlockState> changes, Set<BlockPos> removals,
                         SoundEvent sound, int levelEvent, boolean damageTool, boolean consumeItem) {

        // обратная совместимость с текущими вызовами
        public Result(Map<BlockPos, BlockState> changes, SoundEvent sound, int levelEvent,
                      boolean damageTool, boolean consumeItem) {
            this(changes, Set.of(), sound, levelEvent, damageTool, consumeItem);
        }

        public static Result single(BlockPos pos, BlockState state, SoundEvent sound, int event,
                                    boolean damageTool, boolean consume) {
            return new Result(Map.of(pos, state), Set.of(), sound, event, damageTool, consume);
        }

        public static Result remove(BlockPos pos, SoundEvent sound, int event) {
            return new Result(Map.of(), Set.of(pos), sound, event, false, false);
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
        if (s.getItem() instanceof BlockItem) return true;   // теперь EntityBlock тоже ставим
        return s.is(Items.HONEYCOMB)
                || s.is(Items.FLINT_AND_STEEL)
                || s.is(Items.FIRE_CHARGE)
                || s.canPerformAction(ItemAbilities.AXE_STRIP)
                || s.canPerformAction(ItemAbilities.AXE_SCRAPE)
                || s.canPerformAction(ItemAbilities.AXE_WAX_OFF)
                || s.canPerformAction(ItemAbilities.SHOVEL_DOUSE);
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
// ====== РЕДСТОУН ======
        BLOCK_USE.add(c -> {
            BlockState s = c.state();
            if (!s.is(BlockTags.BUTTONS) || !s.hasProperty(BlockStateProperties.POWERED)) return null;
            boolean on = !s.getValue(BlockStateProperties.POWERED);
            SoundEvent sfx = s.is(Blocks.STONE_BUTTON)
                    ? (on ? SoundEvents.STONE_BUTTON_CLICK_ON : SoundEvents.STONE_BUTTON_CLICK_OFF)
                    : (on ? SoundEvents.WOODEN_BUTTON_CLICK_ON : SoundEvents.WOODEN_BUTTON_CLICK_OFF);
            return Result.single(c.local(), s.setValue(BlockStateProperties.POWERED, on), sfx, 0, false, false);
        });

        BLOCK_USE.add(c -> {
            BlockState s = c.state();
            if (!s.is(Blocks.LEVER) || !s.hasProperty(LeverBlock.POWERED)) return null;
            boolean on = !s.getValue(LeverBlock.POWERED);
            return Result.single(c.local(), s.setValue(LeverBlock.POWERED, on),
                    SoundEvents.LEVER_CLICK, 0, false, false);
        });

        BLOCK_USE.add(c -> {
            BlockState s = c.state();
            if (!s.is(Blocks.REPEATER) || !s.hasProperty(RepeaterBlock.DELAY)) return null;
            return Result.single(c.local(), s.cycle(RepeaterBlock.DELAY),
                    SoundEvents.UI_BUTTON_CLICK.value(), 0, false, false);
        });

        BLOCK_USE.add(c -> {
            BlockState s = c.state();
            if (!s.is(Blocks.COMPARATOR) || !s.hasProperty(ComparatorBlock.MODE)) return null;
            return Result.single(c.local(), s.cycle(ComparatorBlock.MODE),
                    SoundEvents.UI_BUTTON_CLICK.value(), 0, false, false);
        });

        BLOCK_USE.add(c -> {
            BlockState s = c.state();
            if (!s.is(Blocks.DAYLIGHT_DETECTOR) || !s.hasProperty(DaylightDetectorBlock.INVERTED)) return null;
            return Result.single(c.local(),
                    s.setValue(DaylightDetectorBlock.INVERTED, !s.getValue(DaylightDetectorBlock.INVERTED)),
                    SoundEvents.UI_BUTTON_CLICK.value(), 0, false, false);
        });

        BLOCK_USE.add(c -> {
            BlockState s = c.state();
            if (!(s.getBlock() instanceof CopperBulbBlock) || !s.hasProperty(BlockStateProperties.LIT)) return null;
            return Result.single(c.local(),
                    s.setValue(BlockStateProperties.LIT, !s.getValue(BlockStateProperties.LIT)),
                    SoundEvents.LEVER_CLICK, 0, false, false);
        });

        BLOCK_USE.add(c -> {
            BlockState s = c.state();
            if (!s.is(Blocks.NOTE_BLOCK)) return null;
            // без ванильного контекста инструмента и блока под низом просто пилим ноту
            float pitch = (float) Math.pow(2.0, (s.getValue(NoteBlock.NOTE) - 12) / 12.0);
            return new Result(Map.of(c.local(),
                    s.cycle(NoteBlock.NOTE)), Set.of(),
                    SoundEvents.NOTE_BLOCK_HARP.value(), 0, false, false);
        });

        BLOCK_USE.add(c -> {
            BlockState s = c.state();
            if (!s.is(Blocks.BELL)) return null;
            return Result.single(c.local(), s.setValue(BellBlock.POWERED, true),
                    SoundEvents.BELL_BLOCK, 0, false, false);
        });

// ====== ОГОНЬ ======
        BLOCK_USE.add(c -> {
            BlockState s = c.state();
            if (!s.is(BlockTags.CAMPFIRES) || !s.hasProperty(BlockStateProperties.LIT)) return null;
            if (s.getValue(BlockStateProperties.LIT)) return null;
            if (!(c.stack().getItem() instanceof ShovelItem)) return null;
            return Result.single(c.local(), s.setValue(BlockStateProperties.LIT, false),
                    SoundEvents.FIRE_EXTINGUISH, 0, true, false);
        });

        ITEM_USE.add(c -> {
            BlockState s = c.state();
            if (!s.is(BlockTags.CAMPFIRES) || !s.hasProperty(BlockStateProperties.LIT)) return null;
            if (s.getValue(BlockStateProperties.LIT)) return null;
            if (!c.stack().is(Items.FLINT_AND_STEEL) && !c.stack().is(Items.FIRE_CHARGE)) return null;
            boolean charge = c.stack().is(Items.FIRE_CHARGE);
            return Result.single(c.local(), s.setValue(BlockStateProperties.LIT, true),
                    charge ? SoundEvents.FIRECHARGE_USE : SoundEvents.FLINTANDSTEEL_USE, 1008, !charge, charge);
        });

        ITEM_USE.add(c -> {
            BlockState s = c.state();
            if (!s.is(BlockTags.CANDLES) || !s.hasProperty(BlockStateProperties.LIT)) return null;
            if (s.getValue(BlockStateProperties.LIT)) return null;
            if (!c.stack().is(Items.FLINT_AND_STEEL) && !c.stack().is(Items.FIRE_CHARGE)) return null;
            return Result.single(c.local(), s.setValue(BlockStateProperties.LIT, true),
                    SoundEvents.FLINTANDSTEEL_USE, 0, true, false);
        });

// ====== КЕЙК ======
        BLOCK_USE.add(c -> {
            BlockState s = c.state();
            if (!s.is(Blocks.CAKE) || !s.hasProperty(CakeBlock.BITES)) return null;
            if (!c.stack().isEmpty()) return null;
            int bites = s.getValue(CakeBlock.BITES);
            if (bites < 6) {
                return Result.single(c.local(), s.setValue(CakeBlock.BITES, bites + 1),
                        SoundEvents.GENERIC_EAT, 0, false, false);
            }
            return Result.remove(c.local(), SoundEvents.GENERIC_EAT, 0);
        });

// ====== КОСТЁР / ЦВЕТОЧНЫЙ ГОРШОК ======
        ITEM_USE.add(c -> {
            BlockState s = c.state();
            // Нас интересует только пустой горшок и непустой стак
            if (!s.is(Blocks.FLOWER_POT) || c.stack().isEmpty()) return null;
            // Предмет должен быть блоком (растением)
            if (!(c.stack().getItem() instanceof BlockItem bi)) return null;

            Block plantBlock = bi.getBlock();
            // Ищем горшечный блок, соответствующий этому растению
            Block pottedBlock = findPottedBlock(plantBlock);
            if (pottedBlock == null) return null;

            return Result.single(c.local(), pottedBlock.defaultBlockState(),
                    SoundEvents.STONE_PLACE, 0, false, true);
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
    private static Block findPottedBlock(Block plant) {
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof FlowerPotBlock pot && pot.getPotted() == plant) {
                return block;
            }
        }
        return null;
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
