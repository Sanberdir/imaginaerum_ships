package imaginaerum_ships.common.wind;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/** Applies horizontal wind acceleration to players while they are gliding with elytra. */
public final class WindPhysics {
    /** Blocks/tick^2 added per one block/second of wind. */
// Сила воздействия ветра на элитры.
    private static final double ACCELERATION_PER_SPEED = 0.00025;
    // Фантомы
    private static final double PHANTOM_ACCELERATION_PER_SPEED = 0.00065;
    private static final double PHANTOM_MAX_ACCELERATION = 0.055;

    // Пчёлы
    private static final double BEE_ACCELERATION_PER_SPEED = 0.0010;
    private static final double BEE_MAX_ACCELERATION = 0.075;

    // Плавное изменение ветра при пересечении границ биомов.
    private static final double MOB_BIOME_TRANSITION = 0.12;

    private static final Map<LivingEntity, Vec3> SMOOTHED_MOB_WIND =
            new WeakHashMap<>();
    // Максимальное ускорение за один игровой тик.
    private static final double MAX_ACCELERATION_PER_TICK = 0.022;
    private static final double BIOME_TRANSITION = 0.10;

    // Weak keys prevent keeping disconnected Player instances alive.
    // Server and client Player objects are different keys, including in an integrated server.
    private static final Map<Player, Vec3> SMOOTHED_WIND = new WeakHashMap<>();

    private WindPhysics() {
    }
    public static void tickFlyingMob(LivingEntity entity) {
        boolean phantom = entity instanceof Phantom;
        boolean bee = entity instanceof Bee;

        if (!phantom && !bee) {
            return;
        }

        // Ветер воздействует только на летающих мобов.
        if (entity.isRemoved()
                || entity.onGround()
                || entity.isPassenger()
                || entity.isInWater()
                || entity.isInLava()
                || entity.level().isClientSide()) {

            resetFlyingMob(entity);
            return;
        }

        WindSample sample = WindManager.getWind(
                entity.level(),
                entity.position()
        );

        Vec3 targetWind = sample.velocityVector();

        Vec3 smoothedWind;

        synchronized (SMOOTHED_MOB_WIND) {
            Vec3 previous = SMOOTHED_MOB_WIND.get(entity);

            smoothedWind = previous == null
                    ? targetWind
                    : previous.lerp(targetWind, MOB_BIOME_TRANSITION);

            SMOOTHED_MOB_WIND.put(entity, smoothedWind);
        }

        double windSpeed = smoothedWind.length();

        if (windSpeed < 1.0E-4) {
            return;
        }

        double accelerationPerSpeed = phantom
                ? PHANTOM_ACCELERATION_PER_SPEED
                : BEE_ACCELERATION_PER_SPEED;

        double maxAcceleration = phantom
                ? PHANTOM_MAX_ACCELERATION
                : BEE_MAX_ACCELERATION;

        double acceleration = Math.min(
                windSpeed * accelerationPerSpeed,
                maxAcceleration
        );

        Vec3 impulse = smoothedWind
                .normalize()
                .scale(acceleration);

        entity.addDeltaMovement(impulse);
    }

    private static void resetFlyingMob(LivingEntity entity) {
        synchronized (SMOOTHED_MOB_WIND) {
            SMOOTHED_MOB_WIND.remove(entity);
        }
    }
    public static void tick(Player player) {
        if (player.isRemoved()
                || !player.isFallFlying()
                || player.isPassenger()
                || player.isInWater()
                || player.isInLava()) {
            reset(player);
            return;
        }

        WindSample sample = WindManager.getWind(player.level(), player.position());
        Vec3 targetWind = sample.velocityVector();

        Vec3 smoothedWind;
        synchronized (SMOOTHED_WIND) {
            Vec3 previous = SMOOTHED_WIND.get(player);
            smoothedWind = previous == null
                    ? targetWind
                    : previous.lerp(targetWind, BIOME_TRANSITION);
            SMOOTHED_WIND.put(player, smoothedWind);
        }

        double windSpeed = smoothedWind.length();
        if (windSpeed < 1.0E-4) {
            return;
        }

        // Wind adds acceleration, not an immediate velocity. Vanilla elytra drag
        // naturally makes this build up smoothly instead of instantly setting speed.
        double acceleration = Math.min(
                windSpeed * ACCELERATION_PER_SPEED,
                MAX_ACCELERATION_PER_TICK
        );

        Vec3 impulse = smoothedWind.normalize().scale(acceleration);
        player.addDeltaMovement(impulse);
    }

    public static void reset(Player player) {
        synchronized (SMOOTHED_WIND) {
            SMOOTHED_WIND.remove(player);
        }
    }
}
