package imaginaerum_ships.common.init.blocks.init_blocks_ships.screens;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

public class ClientScreens {
    public static void openShipyard(BlockPos pos) {
        Minecraft.getInstance().setScreen(new ShipyardScreen(pos));
    }
}