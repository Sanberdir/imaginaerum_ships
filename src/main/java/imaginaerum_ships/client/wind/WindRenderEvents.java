package imaginaerum_ships.client.wind;

import imaginaerum_ships.common.wind.WindManager;
import imaginaerum_ships.common.wind.WindSample;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = "imaginaerum_ships", value = Dist.CLIENT)
public final class WindRenderEvents {
    private WindRenderEvents() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || event.getPoseStack() == null) {
            return;
        }

        Vec3 cameraPosition = event.getCamera().getPosition();
        WindSample sample = WindManager.getWind(level, cameraPosition);
        if (!sample.shouldRenderStreaks()) {
            return;
        }

        WindRenderer.render(event, sample);
    }
}
