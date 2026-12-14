
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipPicker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ShipSelectionRenderer {

    private ShipSelectionRenderer() {}

    public static void render(
            ShipEntity ship,
            PoseStack pose,
            MultiBufferSource buffers,
            float partialTick
    ) {
        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null || mc.level == null) return;

        if (mc.options.hideGui) return;

        ShipPicker.Hit hit = ShipPicker.pick(
                mc.player,
                mc.player.blockInteractionRange()
        );

        if (hit == null || hit.ship() != ship) return;

        BlockPos pos = hit.pos();

        BlockState state = ship.getShipBlockState(pos);

        if (state.isAir()) return;

        VoxelShape shape = state.getShape(
                new ShipBlockGetter(ship),
                pos
        );

        if (shape.isEmpty()) return;

        VertexConsumer consumer = buffers.getBuffer(RenderType.lines());

        // Рисуем настоящую форму блока:
        // полублоки, ступеньки, заборы и прочие нестандартные формы.
        for (AABB box : shape.toAabbs()) {
            AABB localBox = box.move(pos);

            LevelRenderer.renderLineBox(
                    pose,
                    consumer,
                    localBox,
                    0.0F,
                    0.0F,
                    0.0F,
                    0.4F
            );
        }
    }
}
