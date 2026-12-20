package imaginaerum_ships.client.wind;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import imaginaerum_ships.common.wind.WindSample;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

import java.util.Random;

/** Lightweight client-only wind streak renderer. It renders quads, not entities or particles. */
public final class WindRenderer {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "imaginaerum_ships",
            "textures/environment/wind_streak.png"
    );

    private static final double RADIUS = 28.0;
    private static final int MIN_STREAKS = 18;
    private static final int MAX_STREAKS = 74;

    private WindRenderer() {
    }

    public static void render(RenderLevelStageEvent event, WindSample wind) {
        PoseStack poseStack = event.getPoseStack();
        if (poseStack == null) {
            return;
        }

        Camera camera = event.getCamera();

        Vec3 cameraLook = toVec3(camera.getLookVector()).normalize();
        Vec3 cameraUp = toVec3(camera.getUpVector()).normalize();

        Vec3 along = wind.direction().subtract(
                cameraLook.scale(wind.direction().dot(cameraLook))
        );

        if (along.lengthSqr() < 1.0E-5) {
            along = cameraUp;
        }

        along = along.normalize();

        Vec3 across = along.cross(cameraLook);

        if (across.lengthSqr() < 1.0E-5) {
            across = cameraUp;
        }

        across = across.normalize();

        Vec3 normal = along.cross(across).normalize();

        if (normal.lengthSqr() < 1.0E-5) {
            normal = cameraLook;
        }

        double strength = Math.max(0.0, Math.min(1.0,
                (wind.speed() - WindSample.VISUAL_THRESHOLD) / 80.0));
        int streakCount = MIN_STREAKS + (int) Math.round((MAX_STREAKS - MIN_STREAKS) * strength);
        int alpha = 10 + (int) Math.round(34.0 * strength);

        // Animation advances along the wind direction. Positions wrap around the camera,
        // so the renderer does not need to create or retain any entities/particles.
        double travel = event.getRenderTick() * (0.08 + wind.speed() * 0.008);
        PoseStack.Pose pose = poseStack.last();

        RenderType renderType = RenderType.entityTranslucent(TEXTURE);
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(renderType);

        for (int i = 0; i < streakCount; i++) {
            Random random = new Random(0x51A7L + i * 0x9E3779B9L);

            double x = wrap(random.nextDouble() * RADIUS * 2.0 - RADIUS + wind.direction().x * travel, RADIUS);
            double y = random.nextDouble() * 24.0 - 12.0;
            double z = wrap(random.nextDouble() * RADIUS * 2.0 - RADIUS + wind.direction().z * travel, RADIUS);

            Vec3 center = new Vec3(x, y, z);
            double length = 1.0 + random.nextDouble() * (1.4 + strength * 2.2);
            double width = 0.035 + random.nextDouble() * 0.045;

            Vec3 start = center.subtract(along.scale(length * 0.5));
            Vec3 end = center.add(along.scale(length * 0.5));
            Vec3 halfWidth = across.scale(width * 0.5);

            Vec3 v0 = start.subtract(halfWidth);
            Vec3 v1 = end.subtract(halfWidth);
            Vec3 v2 = end.add(halfWidth);
            Vec3 v3 = start.add(halfWidth);

            addVertex(consumer, pose, v0, alpha, 0.0F, 1.0F, normal);
            addVertex(consumer, pose, v1, alpha, 1.0F, 1.0F, normal);
            addVertex(consumer, pose, v2, alpha, 1.0F, 0.0F, normal);
            addVertex(consumer, pose, v3, alpha, 0.0F, 0.0F, normal);
        }

        buffers.endBatch(renderType);
    }
    private static Vec3 toVec3(Vector3f vector) {
        return new Vec3(
                vector.x(),
                vector.y(),
                vector.z()
        );
    }
    private static double wrap(double value, double radius) {
        double diameter = radius * 2.0;
        return ((value + radius) % diameter + diameter) % diameter - radius;
    }

    private static void addVertex(
            VertexConsumer consumer,
            PoseStack.Pose pose,
            Vec3 position,
            int alpha,
            float u,
            float v,
            Vec3 normal
    ) {
        consumer.addVertex(pose, (float) position.x, (float) position.y, (float) position.z)
                .setColor(255, 255, 255, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
    }
}
