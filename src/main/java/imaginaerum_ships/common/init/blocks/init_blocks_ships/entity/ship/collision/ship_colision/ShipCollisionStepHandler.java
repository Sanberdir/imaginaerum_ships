package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ship_colision;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Обработка завершения движения: привязка к кораблю, stepOn и звуки шагов. */
public final class ShipCollisionStepHandler {

    private static final double EPS = 1.0E-7;
    private static final double STEP_SUPPORT_ABOVE = 0.05;
    private static final double SUPPORT_BELOW = 0.08;

    private ShipCollisionStepHandler() {}

    public static double getShipAnimationDistance(Entity entity) {
        ShipCollisionState.TrackingState state = ShipCollisionState.get(entity);
        if (state == null) return -1.0;

        if (state.animationTick != entity.tickCount) return 0.0;
        return state.animationDistance;
    }

    public static void afterMove(Entity entity, Vec3 movement) {
        if (entity instanceof ShipEntity || entity.isRemoved()) return;

        ShipCollisionSupport.updateGroundSupport(entity, movement);

        ShipEntity ship = ShipCollisionSupport.findSupportShip(entity);
        if (ship == null) {
            ShipCollisionState.remove(entity);
            return;
        }

        // Вызываем ванильный stepOn блока под ногами; при прыжке не вызываем.
        if (movement.y <= EPS && entity.onGround()) {
            applyStepOn(entity, ship);
            if (!entity.isAlive()) {
                ShipCollisionState.remove(entity);
                return;
            }
        }

        ShipCollisionState.TrackingState previous = ShipCollisionState.get(entity);
        boolean sameShip = previous != null && previous.shipId == ship.getId();

        ShipCollisionState.TrackingState state =
                new ShipCollisionState.TrackingState();
        state.shipId = ship.getId();

        Vec3 center = entity.getBoundingBox().getCenter();
        Vec3 localCenter = ship.worldToLocalPhysics(center);

        state.localPosition = localCenter;
        state.worldAnchor = center;
        state.shipYaw = ship.getShipPhysicsYaw();
        state.lastCarryTick = entity.tickCount;

        // Считаем только движение относительно корабля, исключая его перенос.
        if (sameShip) {
            double dx = localCenter.x - previous.localPosition.x;
            double dz = localCenter.z - previous.localPosition.z;

            double previousDistance = previous.animationTick == entity.tickCount
                    ? previous.animationDistance
                    : 0.0;

            state.animationDistance = previousDistance + Math.sqrt(dx * dx + dz * dz);
        }

        state.animationTick = entity.tickCount;
        if (sameShip) state.stepProgress = previous.stepProgress;

        updateFootsteps(entity, ship, sameShip ? previous : null, state);
        ShipCollisionState.put(entity, state);
    }

    private static void applyStepOn(Entity entity, ShipEntity ship) {
        ShipPlot plot = ship.getPlot();
        if (plot == null) return;

        AABB localBox = ShipCollisionGeometry.worldToLocalAabb(
                ship,
                entity.getBoundingBox()
        );

        BlockPos localPos = findStepOnBlock(entity, ship, plot, localBox);
        if (localPos == null) return;

        BlockPos plotPos = plot.toPlot(localPos);
        BlockState state = entity.level().getBlockState(plotPos);
        if (state.isAir()) return;

        state.getBlock().stepOn(entity.level(), plotPos, state, entity);
    }

    private static BlockPos findStepOnBlock(
            Entity entity,
            ShipEntity ship,
            ShipPlot plot,
            AABB localBox
    ) {
        int minX = Mth.floor(localBox.minX);
        int maxX = Mth.floor(localBox.maxX - EPS);
        int minY = Mth.floor(localBox.minY - SUPPORT_BELOW - 1.0);
        int maxY = Mth.floor(localBox.minY + STEP_SUPPORT_ABOVE);
        int minZ = Mth.floor(localBox.minZ);
        int maxZ = Mth.floor(localBox.maxZ - EPS);

        double centerX = (localBox.minX + localBox.maxX) * 0.5;
        double centerZ = (localBox.minZ + localBox.maxZ) * 0.5;

        double bestScore = Double.MAX_VALUE;
        BlockPos bestPos = null;

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos localPos = new BlockPos(x, y, z);
                    if (!plot.canHold(localPos)) continue;

                    BlockState indexedState = ship.getShipBlockState(localPos);
                    if (indexedState.isAir()) continue;

                    BlockPos plotPos = plot.toPlot(localPos);
                    BlockState state = entity.level().getBlockState(plotPos);
                    if (state.isAir()) continue;

                    VoxelShape shape = state.getCollisionShape(
                            entity.level(),
                            plotPos,
                            CollisionContext.of(entity)
                    );
                    if (shape.isEmpty()) continue;

                    for (AABB shapeBox : shape.toAabbs()) {
                        double shapeMinX = x + shapeBox.minX;
                        double shapeMaxX = x + shapeBox.maxX;
                        double shapeMaxY = y + shapeBox.maxY;
                        double shapeMinZ = z + shapeBox.minZ;
                        double shapeMaxZ = z + shapeBox.maxZ;

                        double overlapX = Math.min(localBox.maxX, shapeMaxX)
                                - Math.max(localBox.minX, shapeMinX);
                        double overlapZ = Math.min(localBox.maxZ, shapeMaxZ)
                                - Math.max(localBox.minZ, shapeMinZ);

                        if (overlapX <= EPS || overlapZ <= EPS) continue;

                        double verticalGap = localBox.minY - shapeMaxY;
                        if (verticalGap < -SUPPORT_BELOW
                                || verticalGap > STEP_SUPPORT_ABOVE) {
                            continue;
                        }

                        double closestX = Mth.clamp(centerX, shapeMinX, shapeMaxX);
                        double closestZ = Mth.clamp(centerZ, shapeMinZ, shapeMaxZ);
                        double dx = centerX - closestX;
                        double dz = centerZ - closestZ;

                        double score = Math.abs(verticalGap) * 1000.0 + dx * dx + dz * dz;
                        if (score < bestScore) {
                            bestScore = score;
                            bestPos = localPos;
                        }
                    }
                }
            }
        }

        return bestPos;
    }

    private static void updateFootsteps(
            Entity entity,
            ShipEntity ship,
            ShipCollisionState.TrackingState previous,
            ShipCollisionState.TrackingState state
    ) {
        if (!(entity instanceof LivingEntity living)) return;

        if (previous == null
                || !entity.onGround()
                || entity.isInWater()
                || entity.isPassenger()
                || living.isShiftKeyDown()) {
            return;
        }

        double dx = state.localPosition.x - previous.localPosition.x;
        double dz = state.localPosition.z - previous.localPosition.z;

        state.stepProgress += Math.sqrt(dx * dx + dz * dz) * 0.6;
        if (state.stepProgress <= 1.0) return;

        state.stepProgress = 0.0;
        BlockState below = getBlockUnderFeet(ship, state.localPosition);
        if (below.isAir()) return;
        if (!below.is(BlockTags.OCCLUDES_VIBRATION_SIGNALS)) { // шерсть глушит шаги
            entity.gameEvent(GameEvent.STEP);
        }
        SoundType sound = below.getSoundType();
        entity.playSound(
                sound.getStepSound(),
                sound.getVolume() * 0.15F,
                sound.getPitch()
        );
    }

    private static BlockState getBlockUnderFeet(ShipEntity ship, Vec3 localFeet) {
        BlockPos pos = BlockPos.containing(
                localFeet.x,
                localFeet.y - 0.2,
                localFeet.z
        );

        BlockState state = ship.getShipBlockState(pos);
        if (state.isAir()) state = ship.getShipBlockState(pos.below());
        return state;
    }
}
