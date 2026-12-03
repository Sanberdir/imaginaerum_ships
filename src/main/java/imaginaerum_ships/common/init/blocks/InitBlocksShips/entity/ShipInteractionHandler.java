package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID, value = Dist.CLIENT)
public class ShipInteractionHandler {

    @SubscribeEvent
    public static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null) return;

        ShipRaycast.ShipHit hit = ShipRaycast.cast(mc.level, player);
        if (hit == null) return;

        // обычный блок мира ближе корабля: даём ставить на него как обычно
        Vec3 eye = player.getEyePosition();
        if (mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS
                && mc.hitResult.getLocation().distanceToSqr(eye) < hit.location().distanceToSqr(eye)) return;

        InteractionHand hand = event.getHand();
        ItemStack stack = player.getItemInHand(hand);

        if (stack.isEmpty() && player.isShiftKeyDown() && hand == InteractionHand.MAIN_HAND) {
            PacketDistributor.sendToServer(new DisassembleShipPayload(hit.ship().getId()));
        } else if (stack.getItem() instanceof BlockItem bi && !(bi.getBlock() instanceof EntityBlock)) {
            PacketDistributor.sendToServer(new PlaceOnShipPayload(
                    hit.ship().getId(), hit.pos().relative(hit.face()), hit.face(), hand == InteractionHand.OFF_HAND));
        } else {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(true);
    }
}