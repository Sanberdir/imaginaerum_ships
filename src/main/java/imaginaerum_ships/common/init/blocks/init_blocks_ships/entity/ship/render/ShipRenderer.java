package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;


import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipSelectionRenderer;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipMiningRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

public class ShipRenderer extends EntityRenderer<ShipEntity> {

    private final BlockRenderDispatcher blockRenderer;

    public ShipRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blockRenderer = context.getBlockRenderDispatcher();
    }


    @Override
    public void render(ShipEntity ship, float entityYaw, float partialTick,
                       PoseStack pose, MultiBufferSource buffers, int light) {
        float shipYaw = Mth.lerp(partialTick, ship.getShipYawO(), ship.getShipYaw());

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-shipYaw));
        pose.translate(-ship.getPivot().x, -ship.getPivot().y, -ship.getPivot().z);

        for (ShipEntity.ShipBlock block : ship.getBlocks()) {
            if (block.state().isAir()) continue;

            pose.pushPose();

            BlockPos p = block.pos();
            pose.translate(p.getX(), p.getY(), p.getZ());

            // Обычный рендер блока
            blockRenderer.renderSingleBlock(
                    block.state(),
                    pose,
                    buffers,
                    light,
                    OverlayTexture.NO_OVERLAY
            );

            // Рендер трещин разрушения
            ShipMiningRender.renderCrack(
                    ship,
                    p,
                    pose,
                    buffers
            );

            pose.popPose();
        }

        pose.popPose();

        // Хитбоксы (F3+B)
        if (Minecraft.getInstance().getEntityRenderDispatcher().shouldRenderHitBoxes()) {
            VertexConsumer lines = buffers.getBuffer(RenderType.lines());

            // Статичный AABB
            AABB staticBox = ship.getWorldShipBounds()
                    .move(-ship.getX(), -ship.getY(), -ship.getZ());

            LevelRenderer.renderLineBox(
                    pose, lines, staticBox,
                    1.0F, 1.0F, 1.0F, 1.0F
            );

            // Вращающийся бокс
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-shipYaw));
            pose.translate(-ship.getPivot().x, -ship.getPivot().y, -ship.getPivot().z);

            LevelRenderer.renderLineBox(
                    pose, lines, ship.getLocalShipBounds(),
                    1.0F, 1.0F, 0.0F, 1.0F
            );

            pose.popPose();
        }
        ShipSelectionRenderer.render(
                pose,
                buffers,
                partialTick
        );
        super.render(ship, entityYaw, partialTick, pose, buffers, light);
    }


    @Override
    public ResourceLocation getTextureLocation(ShipEntity entity) {
        return ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    }
}