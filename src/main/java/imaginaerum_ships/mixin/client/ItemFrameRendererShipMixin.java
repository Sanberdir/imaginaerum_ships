package imaginaerum_ships.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.core.BlockPos;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ItemFrameRenderer.class)
public abstract class ItemFrameRendererShipMixin {

    /**
     * В ItemFrameRenderer:
     *
     * 1. Первое translate — render offset сущности.
     * 2. Второе translate — смещение по Direction рамки.
     *
     * Перехватываем второе и поворачиваем его
     * по ориентации корабля.
     */
    @Redirect(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(DDD)V",
                    ordinal = 1
            ),
            require = 1
    )
    private void imaginaerum$rotateFrameOffset(
            PoseStack poseStack,
            double x,
            double y,
            double z,
            ItemFrame frame,
            float entityYaw,
            float partialTicks,
            PoseStack originalPoseStack,
            MultiBufferSource buffers,
            int packedLight
    ) {

        // Находим Plot, которому принадлежит рамка.
        BlockPos framePos = frame.getPos();

        ShipPlot plot = ShipPlotManager.get(frame.level()).plotAtChunk(
                framePos.getX() >> 4,
                framePos.getZ() >> 4
        );

        if (plot == null) {
            poseStack.translate(x, y, z);
            return;
        }

        ShipEntity ship = plot.getShip();

        if (ship == null || ship.isRemoved()) {
            poseStack.translate(x, y, z);
            return;
        }

        // Поворачиваем локальный вектор направления рамки
        // по мировому углу корабля.
        double radians = Math.toRadians(ship.getShipYaw());

        double cos = Math.cos(radians);
        double sin = Math.sin(radians);

        double rotatedX = x * cos - z * sin;
        double rotatedZ = x * sin + z * cos;

        poseStack.translate(rotatedX, y, rotatedZ);
    }
}