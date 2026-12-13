package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;


import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipSelectionRenderer;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipMiningRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;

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

        // Проход 1: блоки с моделью, block entity и трещины.
        for (ShipEntity.ShipBlock block : ship.getBlocks()) {
            if (block.state().isAir()) continue;

            pose.pushPose();

            BlockPos p = block.pos();
            int blockLight = combineLight(ship, p, light);
            pose.translate(p.getX(), p.getY(), p.getZ());

            // ENTITYBLOCK_ANIMATED (кровать, сундук...) здесь не рисуем,
            // иначе ваниль выводит предмет целиком для каждой половины.
            if (block.state().getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL) {
                renderTinted(ship, block.state(), p, pose, buffers, blockLight);
            }

            // Блок-сущность (кровать, сундук, табличка, голова, баннер...)
            BlockEntity be = ship.getShipBlockEntity(p);
            if (be != null) {
                @SuppressWarnings({"unchecked", "rawtypes"})
                net.minecraft.client.renderer.blockentity.BlockEntityRenderer renderer =
                        Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(be);

                if (renderer != null) {
                    renderer.render(be, partialTick, pose, buffers, blockLight, OverlayTexture.NO_OVERLAY);
                }
            }

            ShipMiningRender.renderCrack(ship, p, pose, buffers);

            pose.popPose();
        }

        // Проход 2: жидкости. Вода пишет глубину в слое translucent,
        // поэтому её рисуем после всех блоков, иначе она закрывает всё, что за ней.
        for (ShipEntity.ShipBlock block : ship.getBlocks()) {
            FluidState fluid = block.state().getFluidState();
            if (fluid.isEmpty()) continue;

            BlockPos p = block.pos();

            pose.pushPose();
            pose.translate(p.getX(), p.getY(), p.getZ());
            renderFluid(ship, block.state(), fluid, p, pose, buffers, combineLight(ship, p, light));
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
    private void renderFluid(ShipEntity ship, BlockState state, FluidState fluid,
                             BlockPos local, PoseStack pose, MultiBufferSource buffers, int light) {
        BlockPos plotPos = ship.toPlotPos(local);

        RenderType layer = RenderTypeHelper.getEntityRenderType(
                ItemBlockRenderTypes.getRenderLayer(fluid), false);
        VertexConsumer base = buffers.getBuffer(layer);

        pose.pushPose();
        // LiquidBlockRenderer кладёт вершины в координаты секции (pos & 15), убираем этот сдвиг.
        pose.translate(-(plotPos.getX() & 15), -(plotPos.getY() & 15), -(plotPos.getZ() & 15));

        blockRenderer.renderLiquid(
                plotPos, Minecraft.getInstance().level,
                new PoseConsumer(base, pose.last(), light), state, fluid);

        pose.popPose();
    }
    private static int combineLight(ShipEntity ship, BlockPos local, int worldLight) {
        int shipBlock = ship.getShipBlockLight(local);
        if (shipBlock <= LightTexture.block(worldLight)) return worldLight;
        return LightTexture.pack(shipBlock, LightTexture.sky(worldLight));
    }
    private void renderTinted(ShipEntity ship, BlockState state, BlockPos local,
                              PoseStack pose, MultiBufferSource buffers, int light) {
        Minecraft mc = Minecraft.getInstance();

        // Цвет считаем там, где блок реально стоит в мире, а не в plot'е.
        BlockPos worldPos = BlockPos.containing(ship.localToWorld(Vec3.atCenterOf(local)));
        int color = mc.getBlockColors().getColor(state, mc.level, worldPos, 0);

        float r = 1.0F, g = 1.0F, b = 1.0F;
        if (color != -1) {
            r = (color >> 16 & 0xFF) / 255.0F;
            g = (color >> 8 & 0xFF) / 255.0F;
            b = (color & 0xFF) / 255.0F;
        }

        BakedModel model = blockRenderer.getBlockModel(state);

        for (RenderType type : model.getRenderTypes(state, RandomSource.create(42L), ModelData.EMPTY)) {
            blockRenderer.getModelRenderer().renderModel(
                    pose.last(),
                    buffers.getBuffer(RenderTypeHelper.getEntityRenderType(type, false)),
                    state, model, r, g, b, light, OverlayTexture.NO_OVERLAY,
                    ModelData.EMPTY, type);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(ShipEntity entity) {
        return ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    }
}