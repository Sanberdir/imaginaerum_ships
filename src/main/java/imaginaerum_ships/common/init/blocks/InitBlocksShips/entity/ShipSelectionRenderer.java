package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ShipClientInteraction;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ShipEntity;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ShipPicker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID, value = Dist.CLIENT)
public final class ShipSelectionRenderer {

    private ShipSelectionRenderer() {}

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;

        ShipPicker.Hit hit = ShipClientInteraction.target;
        if (hit == null || hit.ship().isRemoved()) return;

        ShipEntity ship = hit.ship();
        BlockState state = ship.getShipBlockState(hit.pos());
        if (state.isAir()) return;

        Minecraft mc = Minecraft.getInstance();
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Vec3 cam = event.getCamera().getPosition();
        Vec3 pivot = ship.getPivot();

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(
                Mth.lerp(pt, ship.xo, ship.getX()) - cam.x,
                Mth.lerp(pt, ship.yo, ship.getY()) - cam.y,
                Mth.lerp(pt, ship.zo, ship.getZ()) - cam.z);
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.lerp(pt, ship.getShipYawO(), ship.getShipYaw())));
        pose.translate(-pivot.x, -pivot.y, -pivot.z);

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());

        for (AABB box : state.getShape(new ShipBlockGetter(ship), hit.pos()).toAabbs()) {
            LevelRenderer.renderLineBox(pose, lines, box.move(hit.pos()).inflate(0.002),
                    0.0F, 0.0F, 0.0F, 0.4F);
        }

        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }
}