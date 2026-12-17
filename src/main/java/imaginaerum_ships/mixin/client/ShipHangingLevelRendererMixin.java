
package imaginaerum_ships.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging.ShipHangingClientRegistry;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging.ShipHangingTransform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(net.minecraft.client.renderer.LevelRenderer.class)
public abstract class ShipHangingLevelRendererMixin {

    @Redirect(
            method = "renderEntity",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
            ),
            require = 1
    )
    private void imaginaerum$renderShipHanging(
            EntityRenderDispatcher dispatcher,
            Entity entity,
            double x,
            double y,
            double z,
            float entityYaw,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource buffers,
            int packedLight
    ) {

        ShipHangingClientRegistry.Owner owner =
                ShipHangingClientRegistry.ownerOf(entity);

        // Все обычные сущности Minecraft рендерятся без изменений.
        if (owner == null) {
            dispatcher.render(
                    entity,
                    x, y, z,
                    entityYaw,
                    partialTick,
                    poseStack,
                    buffers,
                    packedLight
            );
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;

        if (level == null) {
            return;
        }

        if (!(level.getEntity(owner.shipId()) instanceof ShipEntity ship)) {
            return;
        }

        if (ship.isRemoved() || ship.getPlot() == null) {
            return;
        }

        /*
         * Позиция зеркала внутри ShipPlot.
         * setOldPosAndRot() в реестре гарантирует корректную
         * интерполяцию для неподвижной hanging-сущности.
         */
        Vec3 plotPosition = entity.getPosition(partialTick);

        /*
         * Получаем текущую позицию камеры.
         */
        Vec3 cameraPosition =
                minecraft.gameRenderer.getMainCamera().getPosition();

        /*
         * Преобразуем локальную позицию сущности в мировой мир.
         */
        Vec3 worldPosition = ShipHangingTransform.plotToWorld(
                ship,
                plotPosition,
                partialTick
        );

        double renderX = worldPosition.x - cameraPosition.x;
        double renderY = worldPosition.y - cameraPosition.y;
        double renderZ = worldPosition.z - cameraPosition.z;

        /*
         * Освещение берётся из локального блока корабля.
         */
        Vec3 localPosition = ship.getPlot().toLocal(plotPosition);

        BlockPos localBlock = BlockPos.containing(localPosition);

        int shipLight = LightTexture.pack(
                ship.getShipBlockLight(localBlock),
                ship.getShipSkyLight(localBlock)
        );

        float shipYaw = ShipHangingTransform.interpolatedYaw(
                ship,
                partialTick
        );

        /*
         * Тот же принцип, что в Sable:
         *
         * rotateAround(orientation, renderX, renderY, renderZ)
         *
         * Матрица вращается вокруг преобразованной точки сущности.
         * Координаты самой сущности и её hitbox не меняются.
         */
        poseStack.pushPose();

        try {
            poseStack.translate(
                    renderX,
                    renderY,
                    renderZ
            );

            poseStack.mulPose(
                    Axis.YP.rotationDegrees(-shipYaw)
            );

            poseStack.translate(
                    -renderX,
                    -renderY,
                    -renderZ
            );

            /*
             * Оригинальный рендерер Minecraft.
             * Здесь будут работать PaintingRenderer и ItemFrameRenderer.
             */
            dispatcher.render(
                    entity,
                    renderX,
                    renderY,
                    renderZ,
                    entityYaw,
                    partialTick,
                    poseStack,
                    buffers,
                    shipLight
            );

        } finally {
            poseStack.popPose();
        }
    }
}
