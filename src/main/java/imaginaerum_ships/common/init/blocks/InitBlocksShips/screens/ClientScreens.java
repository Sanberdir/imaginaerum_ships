package imaginaerum_ships.common.init.blocks.InitBlocksShips.screens;

import net.minecraft.client.Minecraft;

public class ClientScreens {
    public static void openShipyard() {
        Minecraft.getInstance().setScreen(new ShipyardScreen());
    }
}