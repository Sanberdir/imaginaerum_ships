package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

public final class ShipMiningRender {

    private ShipMiningRender() {}

    /**
     * Вызывать непосредственно при рендеринге блока корабля,
     * пока PoseStack находится в тех же координатах,
     * что и при обычной отрисовке этого блока.
     */
    public static void renderCrack(
            ShipEntity ship,
            BlockPos localPos,
            PoseStack poseStack,
            MultiBufferSource bufferSource
    ) {
        int stage = ShipMiningVisuals.getStage(
                ship.getId(),
                localPos
        );

        if (stage < 0 || stage > 9) {
            return;
        }

        BlockState state = ship.getShipBlockState(localPos);

        if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) {
            return;
        }

        VertexConsumer consumer = new SheetedDecalTextureGenerator(
                bufferSource.getBuffer(ModelBakery.DESTROY_TYPES.get(stage)),
                poseStack.last(),
                1.0F
        );

        Minecraft.getInstance()
                .getBlockRenderer()
                .renderBreakingTexture(
                        state,
                        localPos,
                        new ShipBlockGetter(ship),
                        poseStack,
                        consumer
                );
    }
}