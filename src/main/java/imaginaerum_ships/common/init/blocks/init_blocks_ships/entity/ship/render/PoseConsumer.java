package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

/** Применяет матрицу позы к вершинам, которые пишет LiquidBlockRenderer. */
public record PoseConsumer(VertexConsumer inner, PoseStack.Pose pose) implements VertexConsumer {

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        Vector3f v = pose.pose().transformPosition(x, y, z, new Vector3f());
        inner.addVertex(v.x, v.y, v.z);
        // Слои для сущностей требуют overlay, а LiquidBlockRenderer его не пишет.
        inner.setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        return this;
    }

    @Override public VertexConsumer setColor(int r, int g, int b, int a) { inner.setColor(r, g, b, a); return this; }
    @Override public VertexConsumer setUv(float u, float v) { inner.setUv(u, v); return this; }
    @Override public VertexConsumer setUv1(int u, int v) { inner.setUv1(u, v); return this; }
    @Override public VertexConsumer setUv2(int u, int v) { inner.setUv2(u, v); return this; }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        Vector3f n = pose.transformNormal(x, y, z, new Vector3f());
        inner.setNormal(n.x, n.y, n.z);
        return this;
    }
}