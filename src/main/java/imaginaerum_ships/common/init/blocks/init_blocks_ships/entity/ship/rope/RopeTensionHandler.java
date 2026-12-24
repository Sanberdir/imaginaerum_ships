package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.MastBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.PulleyBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipPicker;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class RopeTensionHandler {

    private static final float TENSION_STEP = 0.05f;

    private RopeTensionHandler() {}

    private static boolean isRopeAnchor(BlockState state) {
        return RopeAnchorSupport.isAnchor(state);
    }

    public static void handle(
            ServerPlayer player,
            RopeTensionPayload payload
    ) {

        ServerLevel level = player.serverLevel();

        if (!player.isAlive()
                || player.isSpectator()
                || !player.getMainHandItem().isEmpty()
                || !player.getOffhandItem().isEmpty()) {
            return;
        }

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        float delta = payload.slack()
                ? TENSION_STEP
                : -TENSION_STEP;

        double range = player.blockInteractionRange() + 2.0;
        double rangeSqr = range * range;

        // =====================================================
        // 1. КОРАБЛЬ
        // =====================================================

        ShipPicker.Hit shipHit = ShipPicker.pick(player, range);

        if (shipHit != null) {

            ShipEntity ship = shipHit.ship();

            if (ship == null || ship.isRemoved() || ship.getPlot() == null) {
                return;
            }

            BlockPos localPos = shipHit.pos().immutable();

            BlockState state = ship.getShipBlockState(localPos);

            if (!isRopeAnchor(state)) {
                return;
            }

            BlockPos plotPos = ship.getPlot().toPlot(localPos);

            if (!connections.isConnected(plotPos)) {
                return;
            }

            connections.adjustSlack(
                    level,
                    plotPos,
                    delta
            );

            return;
        }

        // =====================================================
        // 2. ОБЫЧНЫЙ МИР
        // =====================================================

        BlockPos pos = payload.pos();

        if (!level.isLoaded(pos)) {
            return;
        }

        BlockState state = level.getBlockState(pos);

        if (!isRopeAnchor(state)) {
            return;
        }

        if (player.getEyePosition().distanceToSqr(
                Vec3.atCenterOf(pos)
        ) > rangeSqr) {
            return;
        }

        if (!connections.isConnected(pos)) {
            return;
        }

        connections.adjustSlack(
                level,
                pos,
                delta
        );
    }
}