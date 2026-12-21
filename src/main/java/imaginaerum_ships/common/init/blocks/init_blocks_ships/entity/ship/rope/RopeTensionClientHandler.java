package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        value = Dist.CLIENT
)
public final class RopeTensionClientHandler {

    private static final int PACKET_INTERVAL = 3;

    private static BlockPos lastPos;
    private static boolean lastSlack;
    private static int packetCooldown;

    private RopeTensionClientHandler() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Pre event) {

        Minecraft mc = Minecraft.getInstance();

        LocalPlayer player = mc.player;

        if (player == null
                || mc.level == null
                || mc.screen != null
                || !mc.options.keyUse.isDown()
                || !player.getMainHandItem().isEmpty()
                || !player.getOffhandItem().isEmpty()) {

            reset();
            return;
        }

        if (!(mc.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) {

            reset();
            return;
        }

        BlockPos pos = hit.getBlockPos();

        if (!(mc.level.getBlockState(pos).getBlock() instanceof KxentBlock)) {
            reset();
            return;
        }

        if (!isConnectedWorld(pos)) {
            reset();
            return;
        }

        // Shift — ослабление, обычное удержание — натяжение.
        boolean slack = player.isShiftKeyDown();

        boolean changedTarget =
                lastPos == null
                        || !lastPos.equals(pos)
                        || lastSlack != slack;

        if (packetCooldown > 0) {
            packetCooldown--;
        }

        if (!changedTarget && packetCooldown > 0) {
            return;
        }

        PacketDistributor.sendToServer(
                new RopeTensionPayload(
                        pos.immutable(),
                        slack
                )
        );

        lastPos = pos.immutable();
        lastSlack = slack;
        packetCooldown = PACKET_INTERVAL;
    }

    private static boolean isConnectedWorld(BlockPos pos) {

        for (RopeSyncPayload.Link link :
                ClientRopeConnections.getLinks()) {

            if (link.first().shipUuid() == null
                    && link.first().storagePos().equals(pos)) {
                return true;
            }

            if (link.second().shipUuid() == null
                    && link.second().storagePos().equals(pos)) {
                return true;
            }
        }

        return false;
    }

    private static void reset() {
        lastPos = null;
        packetCooldown = 0;
    }
}