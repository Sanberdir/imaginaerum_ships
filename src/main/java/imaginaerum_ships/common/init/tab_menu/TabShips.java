package imaginaerum_ships.common.init.tab_menu;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.InitBlocksShips;
import imaginaerum_ships.common.init.item.InitItemsShips;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class TabShips {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TAB =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ImaginaerumShips.MOD_ID);

    public static final Supplier<CreativeModeTab> WD_TAB = CREATIVE_MODE_TAB.register("tabs_wd",
            () -> CreativeModeTab.builder().icon(() -> new ItemStack(Items.ACACIA_BOAT))
                    .title(Component.translatable("creativetab.ships.tabs"))
                    .displayItems((itemDisplayParameters, output) -> {
                        output.accept(InitBlocksShips.SHIPYARD);
                        output.accept(InitBlocksShips.STEERING_WHEEL);
                        output.accept(InitBlocksShips.KXENT);
                        output.accept(InitItemsShips.HELM_ROPE);
                        output.accept(InitItemsShips.PULLEY);
                        output.accept(InitBlocksShips.MAST);
                    }).build());
}
