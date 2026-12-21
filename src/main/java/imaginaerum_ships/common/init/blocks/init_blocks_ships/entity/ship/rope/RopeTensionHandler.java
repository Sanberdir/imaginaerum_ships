package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public final class RopeTensionHandler {

    private static final float TENSION_STEP = 0.005f;
    private RopeTensionHandler() {}

    public static void handle(
            ServerPlayer player,
            RopeTensionPayload payload
    ) {
        ServerLevel level = player.serverLevel();

        BlockPos pos = payload.pos();

        if (!player.isAlive()
                || player.isSpectator()
                || !player.getMainHandItem().isEmpty()
                || !player.getOffhandItem().isEmpty()) {
            return;
        }

        if (!level.isLoaded(pos)) {
            return;
        }

        if (!(level.getBlockState(pos).getBlock() instanceof KxentBlock)) {
            return;
        }

        double range = player.blockInteractionRange() + 2.0;

        if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos))
                > range * range) {
            return;
        }

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        if (!connections.isConnected(pos)) {
            return;
        }

        float delta = payload.slack()
                ? TENSION_STEP
                : -TENSION_STEP;

        connections.adjustSlack(
                level,
                pos,
                delta
        );
    }
}