package imaginaerum_ships.common.init.blocks.init_blocks_ships;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.*;
import imaginaerum_ships.common.init.item.InitItemsShips;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class InitBlocksShips {
    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(ImaginaerumShips.MOD_ID);
    public static final DeferredBlock<Block> SHIPYARD = registerBlock("shipyard",
            () -> new ShipyardBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F)
                    .sound(SoundType.NETHER_WOOD)));
    public static final DeferredBlock<Block> STEERING_WHEEL = registerBlock("steering_wheel",
            () -> new SteeringWheelBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F)
                    .sound(SoundType.NETHER_WOOD)));

    public static final DeferredBlock<Block> KXENT = registerBlock("kxent",
            () -> new KxentBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F)
                    .sound(SoundType.METAL)));
    public static final DeferredBlock<Block> MAST = registerBlock("mast",
            () -> new MastBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F)
                    .sound(SoundType.NETHER_WOOD)));
    public static final DeferredBlock<Block> PULLEY =
            BLOCKS.register("pulley", () -> new PulleyBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(0.3F)
                    .sound(SoundType.WOOD)));

    private static <T extends Block> DeferredBlock<T> registerBlock(String name, Supplier<T> block) {
        DeferredBlock<T> toReturn = BLOCKS.register(name, block);
        registerBlockItem(name, toReturn);
        return toReturn;
    }
    private static <T extends Block> void registerBlockItem(String name, DeferredBlock<T> block) {
        InitItemsShips.ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
    }
}
