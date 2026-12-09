
package imaginaerum_ships.client;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipBreakPayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipPicker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(
        modid = "imaginaerum_ships",
        value = Dist.CLIENT
)
public final class ShipMiningClientEvents {

    private static final int HEARTBEAT_INTERVAL = 5;

    private static boolean mining;
    private static int activeShipId = -1;
    private static BlockPos activePos;
    private static int heartbeatTicks;

    private ShipMiningClientEvents() {}

    // Начало разрушения.
    @SubscribeEvent
    public static void onAttack(
            InputEvent.InteractionKeyMappingTriggered event
    ) {
        if (!event.isAttack()) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null
                || minecraft.level == null
                || minecraft.gameMode == null
                || minecraft.screen != null) {
            return;
        }

        if (player.isSpectator()
                || !player.getAbilities().mayBuild) {
            return;
        }

        ShipPicker.Hit hit = ShipPicker.pick(
                player,
                player.blockInteractionRange()
        );

        if (hit == null || !isShipFirstHit(minecraft, player, hit)) {
            return;
        }

        // Не даём стандартной системе Minecraft
        // начать разрушать сущность корабля.
        event.setCanceled(true);
        event.setSwingHand(true);

        // Креатив: мгновенное разрушение.
        if (player.isCreative()) {
            sendStart(hit);
            return;
        }

        // Выживание: запускаем серверную добычу.
        beginMining(hit);
    }

    // Поддержание серверной сессии.
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!mining) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;

        if (player == null
                || minecraft.level == null
                || minecraft.screen != null
                || !minecraft.options.keyAttack.isDown()) {
            stopMining();
            return;
        }

        ShipPicker.Hit hit = ShipPicker.pick(
                player,
                player.blockInteractionRange()
        );

        if (hit == null || !isShipFirstHit(minecraft, player, hit)) {
            stopMining();
            return;
        }

        // Игрок перевёл прицел на другой блок.
        if (hit.ship().getId() != activeShipId
                || !hit.pos().equals(activePos)) {

            stopMining();
            beginMining(hit);
            return;
        }

        heartbeatTicks++;

        if (heartbeatTicks >= HEARTBEAT_INTERVAL) {
            sendStart(hit);
            heartbeatTicks = 0;
        }
    }

    private static void beginMining(ShipPicker.Hit hit) {
        mining = true;
        activeShipId = hit.ship().getId();
        activePos = hit.pos().immutable();
        heartbeatTicks = 0;

        sendStart(hit);
    }

    private static void sendStart(ShipPicker.Hit hit) {
        PacketDistributor.sendToServer(
                new ShipBreakPayload(
                        hit.ship().getId(),
                        hit.pos(),
                        true
                )
        );
    }

    private static void stopMining() {
        if (!mining) {
            return;
        }
        System.out.println(
                "[SHIP MINING CLIENT SEND] shipId=" + activeShipId +
                        " pos=" + activePos
        );
        PacketDistributor.sendToServer(ShipBreakPayload.stop());

        mining = false;
        activeShipId = -1;
        activePos = null;
        heartbeatTicks = 0;
    }

    private static boolean isShipFirstHit(
            Minecraft minecraft,
            LocalPlayer player,
            ShipPicker.Hit hit
    ) {
        HitResult vanillaHit = minecraft.hitResult;

        if (vanillaHit == null
                || vanillaHit.getType() == HitResult.Type.MISS) {
            return true;
        }

        boolean sameShip = vanillaHit instanceof EntityHitResult entityHit
                && entityHit.getEntity() == hit.ship();

        if (sameShip) {
            return true;
        }

        double vanillaDistance = player.getEyePosition()
                .distanceToSqr(vanillaHit.getLocation());

        return vanillaDistance >= hit.distSq();
    }
}
