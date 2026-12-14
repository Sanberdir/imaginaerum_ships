package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.render;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        value = Dist.CLIENT
)
public final class ShipHitboxRenderer {

    private static final double RENDER_DISTANCE = 128.0;

    private ShipHitboxRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {

        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.level == null) {
            return;
        }
        if (!minecraft.getEntityRenderDispatcher().shouldRenderHitBoxes()) {
            return;
        }
        PoseStack poseStack = event.getPoseStack();

        if (poseStack == null) {
            return;
        }

        Vec3 camera = event.getCamera().getPosition();

        AABB renderArea = new AABB(
                camera.x - RENDER_DISTANCE,
                camera.y - RENDER_DISTANCE,
                camera.z - RENDER_DISTANCE,
                camera.x + RENDER_DISTANCE,
                camera.y + RENDER_DISTANCE,
                camera.z + RENDER_DISTANCE
        );

        MultiBufferSource.BufferSource buffers =
                minecraft.renderBuffers().bufferSource();

        VertexConsumer lines = buffers.getBuffer(RenderType.lines());

        poseStack.pushPose();

        // Переводим координаты мира относительно камеры.
        poseStack.translate(-camera.x, -camera.y, -camera.z);

        for (ShipEntity ship : ShipRegistry.ships(minecraft.level)) {

            if (ship.isRemoved()) {
                continue;
            }

            if (!ship.getSweptShipBounds().intersects(renderArea)) {
                continue;
            }

            renderShip(
                    poseStack,
                    lines,
                    ship,
                    camera
            );
        }

        poseStack.popPose();

        buffers.endBatch(RenderType.lines());
    }

    private static void renderShip(
            PoseStack poseStack,
            VertexConsumer lines,
            ShipEntity ship,
            Vec3 camera
    ) {

        // 1. Зелёный: swept AABB — охватывает движение корабля.
        renderWorldBox(
                poseStack,
                lines,
                ship.getSweptShipBounds(),
                0.0F, 1.0F, 0.0F
        );

        // 2. Голубой: обычный мировой AABB корабля.
        renderWorldBox(
                poseStack,
                lines,
                ship.getWorldShipBounds(),
                0.0F, 0.8F, 1.0F
        );

        // 3. Жёлтый: ориентированный хитбокс всего корабля.
        renderOrientedBox(
                poseStack,
                lines,
                ship,
                ship.getLocalShipBounds(),
                1.0F, 1.0F, 0.0F
        );
    }

    /**
     * Рисует обычный мировой AABB.
     */
    private static void renderWorldBox(
            PoseStack poseStack,
            VertexConsumer lines,
            AABB box,
            float red,
            float green,
            float blue
    ) {
        LevelRenderer.renderLineBox(
                poseStack,
                lines,
                box,
                red,
                green,
                blue,
                1.0F
        );
    }

    /**
     * Рисует локальный AABB, преобразованный в мировые координаты
     * с учётом позиции, pivot и yaw корабля.
     */
    private static void renderOrientedBox(
            PoseStack poseStack,
            VertexConsumer lines,
            ShipEntity ship,
            AABB localBox,
            float red,
            float green,
            float blue
    ) {
        Vec3 pivot = ship.getPivot();

        poseStack.pushPose();

        // Позиция корабля относительно камеры.
        poseStack.translate(
                ship.getX(),
                ship.getY(),
                ship.getZ()
        );

        // Поворот должен соответствовать localToWorld().
        poseStack.mulPose(
                Axis.YP.rotationDegrees(-ship.getShipYaw())
        );

        // Вращение выполняется вокруг pivot.
        poseStack.translate(
                -pivot.x,
                -pivot.y,
                -pivot.z
        );

        LevelRenderer.renderLineBox(
                poseStack,
                lines,
                localBox,
                red,
                green,
                blue,
                1.0F
        );

        poseStack.popPose();
    }
}