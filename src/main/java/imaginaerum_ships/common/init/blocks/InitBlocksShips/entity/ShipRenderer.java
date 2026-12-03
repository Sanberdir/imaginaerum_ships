package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Map;

public class ShipRenderer extends EntityRenderer<ShipEntity> {
    public ShipRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

    @Override
    public void render(ShipEntity ship, float yaw, float partialTick, PoseStack ps,
                       MultiBufferSource buffers, int packedLight) {
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        BlockPos lightPos = BlockPos.containing(ship.getX() + ship.getSizeX() / 2.0,
                ship.getY() + ship.getSizeY(), ship.getZ() + ship.getSizeZ() / 2.0);
        int light = LevelRenderer.getLightColor(ship.level(), lightPos);

        for (Map.Entry<BlockPos, BlockState> e : ship.getBlocks().entrySet()) {
            BlockPos p = e.getKey();
            ps.pushPose();
            ps.translate(p.getX(), p.getY(), p.getZ());
            dispatcher.renderSingleBlock(e.getValue(), ps, buffers, light, OverlayTexture.NO_OVERLAY);
            ps.popPose();
        }
        if (ship.crackStage >= 0 && ship.crackPos != null) {
            BlockState cs = ship.getBlocks().get(ship.crackPos);
            if (cs != null) {
                ps.pushPose();
                ps.translate(ship.crackPos.getX(), ship.crackPos.getY(), ship.crackPos.getZ());
                VertexConsumer base = buffers.getBuffer(ModelBakery.DESTROY_TYPES.get(Math.min(ship.crackStage, 9)));
                VertexConsumer decal = new SheetedDecalTextureGenerator(base, ps.last(), 1.0F);
                BlockPos wp = BlockPos.containing(ship.position()).offset(ship.crackPos);
                dispatcher.renderBreakingTexture(cs, wp, ship.level(), ps, decal);
                ps.popPose();
            }
        }
    }

    @Override
    public ResourceLocation getTextureLocation(ShipEntity entity) { return InventoryMenu.BLOCK_ATLAS; }
}