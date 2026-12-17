
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.mixin.client.LevelRendererInvoker;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        value = Dist.CLIENT
)
public final class ShipHangingRenderEvents {

    private static final double MAX_RENDER_DISTANCE_SQR =
            128.0 * 128.0;

    private ShipHangingRenderEvents() {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {

        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        ClientLevel level = minecraft.level;
        PoseStack poseStack = event.getPoseStack();

        if (level == null || poseStack == null) {
            return;
        }

        float partialTick =
                minecraft.getTimer().getGameTimeDeltaPartialTick(false);

        Vec3 cameraPosition = event.getCamera().getPosition();

        MultiBufferSource.BufferSource buffers =
                minecraft.renderBuffers().bufferSource();

        LevelRendererInvoker levelRenderer =
                (LevelRendererInvoker) (Object) minecraft.levelRenderer;

        boolean rendered = false;

        for (ShipHangingClientRegistry.ClientEntry entry :
                ShipHangingClientRegistry.entries(level)) {

            if (!(level.getEntity(entry.shipId()) instanceof ShipEntity ship)) {
                continue;
            }

            if (ship.isRemoved() || ship.getPlot() == null) {
                continue;
            }

            var hanging = entry.entity();

            if (hanging.isRemoved()) {
                continue;
            }

            Vec3 plotPosition = hanging.getPosition(partialTick);

            Vec3 worldPosition = ShipHangingTransform.plotToWorld(
                    ship,
                    plotPosition,
                    partialTick
            );

            if (worldPosition.distanceToSqr(cameraPosition)
                    > MAX_RENDER_DISTANCE_SQR) {
                continue;
            }

            /*
             * Вызываем штатный LevelRenderer.
             *
             * ShipHangingLevelRendererMixin перехватит его
             * EntityRenderDispatcher.render() и выполнит
             * преобразование координат корабля.
             */
            levelRenderer.imaginaerum$invokeRenderEntity(
                    hanging,
                    cameraPosition.x,
                    cameraPosition.y,
                    cameraPosition.z,
                    partialTick,
                    poseStack,
                    buffers
            );

            rendered = true;
        }

        if (rendered) {
            buffers.endBatch();
        }
    }
}
