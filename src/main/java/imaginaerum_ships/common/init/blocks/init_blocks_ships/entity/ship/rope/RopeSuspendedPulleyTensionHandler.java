package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class RopeSuspendedPulleyTensionHandler {

    private RopeSuspendedPulleyTensionHandler() {}

    public static void handle(ServerPlayer player, float delta) {
        if (!player.isAlive()
                || player.isSpectator()
                || !Float.isFinite(delta)
                || Math.abs(delta) != 1.0f
                || !player.getMainHandItem().isEmpty()
                || !player.getOffhandItem().isEmpty()) {
            return;
        }

        // Проверяем соответствие действия клавише Shift.
        boolean loosening = delta > 0.0f;

        if (player.isShiftKeyDown() != loosening)
            return;

        ServerLevel level = player.serverLevel();

        RopePulleyPlacement.PulleyHit hit =
                RopePulleyPlacement.findNearestSuspendedPulley(level, player);

        if (hit == null) return;

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        int changed = connections.adjustSlackAtSuspendedPulley(
                level,
                hit.pulleyId(),
                delta
        );

        if (changed > 0) {
            System.out.println("[ROPE TENSION] Suspended pulley"
                    + " pulley=" + hit.pulleyId()
                    + " action=" + (loosening ? "LOOSEN" : "TIGHTEN")
                    + " changedLinks=" + changed);
        }
    }
}