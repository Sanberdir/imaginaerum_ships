package imaginaerum_ships.common.init.item;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.item.custom.HelmRopeItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public class InitItemsShips {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ImaginaerumShips.MOD_ID);
    public static final DeferredItem<HelmRopeItem> HELM_ROPE =
            ITEMS.registerItem("helm_rope",HelmRopeItem::new,new Item.Properties());

}
