package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** Ray picking клиентских зеркал в локальном пространстве plot. */
public final class ShipHangingPicking {

    private ShipHangingPicking() {}

    public static void pick(Minecraft minecraft, float partialTick) {
        ClientLevel level = minecraft.level;
        Player player = minecraft.player;
        if (level == null || player == null) return;

        Vec3 eyeWorld = player.getEyePosition(partialTick);
        Vec3 endWorld = eyeWorld.add(player.getViewVector(partialTick)
                .scale(player.entityInteractionRange()));

        HitResult currentHit = minecraft.hitResult;
        double closestDistanceSqr = currentHit == null
                || currentHit.getType() == HitResult.Type.MISS
                ? Double.MAX_VALUE
                : eyeWorld.distanceToSqr(currentHit.getLocation());

        EntityHitResult closest = null;
        double maxDistanceSqr = player.entityInteractionRange() * player.entityInteractionRange();

        for (ShipHangingClientRegistry.ClientEntry entry : ShipHangingClientRegistry.entries(level)) {
            if (!(level.getEntity(entry.shipId()) instanceof ShipEntity ship)) continue;
            if (ship.isRemoved() || ship.getPlot() == null) continue;

            // Используем ту же интерполированную позу, которой рисуется рамка.
            Vec3 startPlot = ShipHangingTransform.worldToPlot(ship, eyeWorld, partialTick);
            Vec3 endPlot = ShipHangingTransform.worldToPlot(ship, endWorld, partialTick);

            Optional<Vec3> intersection = entry.entity().getBoundingBox()
                    .inflate(0.08)
                    .clip(startPlot, endPlot);
            if (intersection.isEmpty()) continue;

            Vec3 hitPlot = intersection.get();
            double distanceSqr = startPlot.distanceToSqr(hitPlot);
            if (distanceSqr > maxDistanceSqr || distanceSqr >= closestDistanceSqr) continue;

            var obstruction = level.clip(new ClipContext(
                    startPlot,
                    hitPlot,
                    ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE,
                    player
            ));

            if (obstruction.getType() != HitResult.Type.MISS
                    && obstruction.getLocation().distanceToSqr(startPlot) + 1.0E-4 < distanceSqr) {
                continue;
            }

            Vec3 worldHit = ShipHangingTransform.plotToWorld(ship, hitPlot, partialTick);
            double worldDistanceSqr = eyeWorld.distanceToSqr(worldHit);
            if (worldDistanceSqr >= closestDistanceSqr || worldDistanceSqr > maxDistanceSqr) continue;

            closestDistanceSqr = worldDistanceSqr;
            closest = new EntityHitResult(entry.entity(), worldHit);
        }

        if (closest != null) {
            minecraft.hitResult = closest;
            minecraft.crosshairPickEntity = closest.getEntity();
        }
    }
}
