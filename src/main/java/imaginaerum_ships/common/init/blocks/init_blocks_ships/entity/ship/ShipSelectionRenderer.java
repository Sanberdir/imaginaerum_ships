
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipPicker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ShipSelectionRenderer {

    private ShipSelectionRenderer() {}

    public static void render(
            PoseStack pose,
            MultiBufferSource buffers,
            float partialTick
    ) {
        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null || mc.level == null) {
            return;
        }

        // Если прицел направлен на обычный блок мира,
        // оставляем ванильное выделение Minecraft.
        if (mc.hitResult != null
                && mc.hitResult.getType()
                == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            return;
        }

        double reach = mc.player.blockInteractionRange();

        ShipPicker.Hit hit = ShipPicker.pick(mc.player, reach);

        if (hit == null) {
            return;
        }

        ShipEntity ship = hit.ship();
        BlockPos pos = hit.pos();

        if (ship.isRemoved()) {
            return;
        }

        VoxelShape shape = hitStateShape(ship, pos);

        if (shape.isEmpty()) {
            return;
        }

        float yaw = Mth.lerp(
                partialTick,
                ship.getShipYawO(),
                ship.getShipYaw()
        );

        pose.pushPose();

        // PoseStack уже находится в координатах сущности.
        // Повторно смещать корабль относительно камеры нельзя.
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));

        pose.translate(
                -ship.getPivot().x,
                -ship.getPivot().y,
                -ship.getPivot().z
        );

        pose.translate(
                pos.getX(),
                pos.getY(),
                pos.getZ()
        );

        VertexConsumer lines = buffers.getBuffer(RenderType.lines());

        LevelRenderer.renderLineBox(
                pose,
                lines,
                shape.bounds(),
                0.0F,
                0.0F,
                0.0F,
                0.4F
        );

        pose.popPose();
    }

    private static VoxelShape hitStateShape(
            ShipEntity ship,
            BlockPos pos
    ) {
        var state = ship.getShipBlockState(pos);

        return state.getShape(
                new ShipBlockGetter(ship),
                pos
        );
    }
}
