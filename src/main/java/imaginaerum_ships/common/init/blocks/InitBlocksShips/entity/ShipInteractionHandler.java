
package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        value = Dist.CLIENT
)
public class ShipInteractionHandler {

    @SubscribeEvent
    public static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem()) return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;

        if (mc.level == null || player == null) return;

        ShipRaycast.ShipHit hit = ShipRaycast.cast(mc.level, player);
        if (hit == null) return;

        // Если обычный блок мира находится ближе корабля,
        // оставляем взаимодействие ванильной игре.
        Vec3 eye = player.getEyePosition();

        if (mc.hitResult != null
                && mc.hitResult.getType() != HitResult.Type.MISS
                && mc.hitResult.getLocation().distanceToSqr(eye)
                < hit.location().distanceToSqr(eye)) {
            return;
        }

        InteractionHand hand = event.getHand();
        ItemStack stack = player.getItemInHand(hand);

        // Не перехватываем пустую основную руку,
        // если предмет находится во второй руке.
        if (hand == InteractionHand.MAIN_HAND
                && stack.isEmpty()
                && !player.getOffhandItem().isEmpty()) {
            return;
        }

        if (!hit.ship().getBlocks().containsKey(hit.pos())) return;

        Vec3 localHit = hit.location().subtract(hit.ship().position());

        PacketDistributor.sendToServer(
                new PlaceOnShipPayload(
                        hit.ship().getId(),
                        hit.pos(),
                        hit.face(),
                        localHit,
                        hand == InteractionHand.OFF_HAND
                )
        );

        event.setCanceled(true);
        event.setSwingHand(true);
    }
}
