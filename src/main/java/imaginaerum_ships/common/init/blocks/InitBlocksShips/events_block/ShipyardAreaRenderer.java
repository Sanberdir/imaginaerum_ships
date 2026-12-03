package imaginaerum_ships.common.init.blocks.InitBlocksShips.events_block;

import com.mojang.blaze3d.vertex.VertexConsumer;
import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.InitBlocksShips;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.custom.ShipyardArea;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.custom.ShipyardBlock;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ShipyardBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID, value = Dist.CLIENT)
public class ShipyardAreaRenderer {
    private static final double MAX_DIST_SQ = 64 * 64;
    private static final double INSET = 0.01;

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (mc.level == null || player == null) return;

        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        boolean drawn = false;

        // 1. Уже установленные верфи
        for (BlockPos pos : ShipyardBlockEntity.CLIENT_SHIPYARDS) {
            if (pos.distToCenterSqr(cam) > MAX_DIST_SQ) continue;
            BlockState state = mc.level.getBlockState(pos);
            if (!state.is(InitBlocksShips.SHIPYARD.get())) continue;
            drawBox(event, buffers, ShipyardArea.getBox(pos, state.getValue(ShipyardBlock.FACING)), cam);
            drawn = true;
        }

        // 2. Превью, пока верфь в руке
        AABB preview = getPreviewBox(mc, player);
        if (preview != null) {
            drawBox(event, buffers, preview, cam);
            drawn = true;
        }

        if (drawn) buffers.endBatch(RenderType.debugQuads());
    }

    private static AABB getPreviewBox(Minecraft mc, Player player) {
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;

        Item item = InitBlocksShips.SHIPYARD.asItem();
        InteractionHand hand;
        if (player.getMainHandItem().is(item)) hand = InteractionHand.MAIN_HAND;
        else if (player.getOffhandItem().is(item)) hand = InteractionHand.OFF_HAND;
        else return null;

        BlockPlaceContext ctx = new BlockPlaceContext(player, hand, player.getItemInHand(hand), hit);
        if (!ctx.canPlace()) return null;

        return ShipyardArea.getBox(ctx.getClickedPos(), ctx.getHorizontalDirection().getOpposite());
    }

    private static void drawBox(RenderLevelStageEvent event, MultiBufferSource buffers, AABB box, Vec3 cam) {
        AABB b = box.deflate(INSET);   // <- новая строка, дальше везде используется b

        VertexConsumer vc = buffers.getBuffer(RenderType.debugQuads());
        Matrix4f m = event.getPoseStack().last().pose();

        float x1 = (float) (b.minX - cam.x), y1 = (float) (b.minY - cam.y), z1 = (float) (b.minZ - cam.z);
        float x2 = (float) (b.maxX - cam.x), y2 = (float) (b.maxY - cam.y), z2 = (float) (b.maxZ - cam.z);
        // низ и верх
        quad(vc, m, x1, y1, z1,  x2, y1, z1,  x2, y1, z2,  x1, y1, z2);
        quad(vc, m, x1, y2, z1,  x1, y2, z2,  x2, y2, z2,  x2, y2, z1);
        // север и юг
        quad(vc, m, x1, y1, z1,  x1, y2, z1,  x2, y2, z1,  x2, y1, z1);
        quad(vc, m, x1, y1, z2,  x2, y1, z2,  x2, y2, z2,  x1, y2, z2);
        // запад и восток
        quad(vc, m, x1, y1, z1,  x1, y1, z2,  x1, y2, z2,  x1, y2, z1);
        quad(vc, m, x2, y1, z1,  x2, y2, z1,  x2, y2, z2,  x2, y1, z2);
    }

    private static void quad(VertexConsumer vc, Matrix4f m,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        final float r = 0.2F, g = 0.4F, bl = 1.0F, a = 0.25F;
        vc.addVertex(m, ax, ay, az).setColor(r, g, bl, a);
        vc.addVertex(m, bx, by, bz).setColor(r, g, bl, a);
        vc.addVertex(m, cx, cy, cz).setColor(r, g, bl, a);
        vc.addVertex(m, dx, dy, dz).setColor(r, g, bl, a);
    }

    // при выходе из мира чистим список
    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ShipyardBlockEntity.CLIENT_SHIPYARDS.clear();
    }
}