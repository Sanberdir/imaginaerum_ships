package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.control;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        value = Dist.CLIENT
)
public final class ShipHelmClientEvents {

    private static boolean dismountSent = false;

    private ShipHelmClientEvents() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null) {
            dismountSent = false;
            return;
        }

        ShipEntity ship = ShipEntity.findPilotingShip(player);

        if (ship == null) {
            dismountSent = false;
            return;
        }

        // Выход из управления по Shift.
        if (minecraft.options.keyShift.isDown()) {

            if (!dismountSent) {
                PacketDistributor.sendToServer(
                        new ShipHelmNetwork.ShipHelmInput(
                                false,
                                ShipHelmNetwork.DISMOUNT
                        )
                );

                dismountSent = true;
            }

            return;
        }

        dismountSent = false;

        // Удерживаем игрока перед штурвалом.
        ship.updatePilotPosition(player);

        boolean canControl = minecraft.screen == null;

        boolean forward = canControl
                && minecraft.options.keyUp.isDown();

        int turn = 0;

        if (canControl) {
            if (minecraft.options.keyLeft.isDown()) {
                turn--;
            }

            if (minecraft.options.keyRight.isDown()) {
                turn++;
            }
        }

        PacketDistributor.sendToServer(
                new ShipHelmNetwork.ShipHelmInput(
                        forward,
                        (byte) turn
                )
        );
    }
}