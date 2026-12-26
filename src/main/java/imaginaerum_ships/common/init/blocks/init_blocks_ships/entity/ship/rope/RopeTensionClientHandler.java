package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.PulleyBlock;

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

        BlockPos pos = BlockPos.ZERO;

        if (mc.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK) {

            pos = hit.getBlockPos().immutable();

            // Шкив не является точкой управления натяжением.
            if (mc.level.getBlockState(pos).getBlock() instanceof PulleyBlock) {
                reset();
                return;
            }
        }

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
                new RopeTensionPayload(pos, slack)
        );

        lastPos = pos;
        lastSlack = slack;
        packetCooldown = PACKET_INTERVAL;
    }

    private static void reset() {
        lastPos = null;
        packetCooldown = 0;
    }
}