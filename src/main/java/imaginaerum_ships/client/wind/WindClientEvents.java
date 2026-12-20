package imaginaerum_ships.client.wind;

import imaginaerum_ships.common.wind.WindPhysics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = "imaginaerum_ships", value = Dist.CLIENT)
public final class WindClientEvents {
    private WindClientEvents() {
    }

    @SubscribeEvent
    public static void onLocalPlayerTick(PlayerTickEvent.Post event) {
        LocalPlayer localPlayer = Minecraft.getInstance().player;
        if (localPlayer == null || event.getEntity() != localPlayer) {
            return;
        }

        // Client prediction mirrors the server calculation for the locally controlled player.
        WindPhysics.tick(localPlayer);
    }
}
