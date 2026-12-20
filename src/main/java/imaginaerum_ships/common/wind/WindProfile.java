package imaginaerum_ships.common.wind;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * A stable wind profile assigned to one biome.
 * Direction is the direction in which the air moves (not the direction it comes from).
 */
public record WindProfile(
        Vec3 direction,
        double surfaceSpeed,
        double topSpeed,
        double riseHeight
) {
    public WindProfile {
        if (direction == null) {
            direction = new Vec3(1.0, 0.0, 0.0);
        }

        // Wind is horizontal in this first implementation.
        direction = new Vec3(direction.x, 0.0, direction.z);
        if (direction.lengthSqr() < 1.0E-8) {
            direction = new Vec3(1.0, 0.0, 0.0);
        } else {
            direction = direction.normalize();
        }

        surfaceSpeed = Mth.clamp(surfaceSpeed, 0.0, 100.0);
        topSpeed = Mth.clamp(topSpeed, 0.0, 100.0);
        riseHeight = Mth.clamp(riseHeight, 1.0, 512.0);
    }

    /**
     * Calculates wind speed at a height relative to the dimension's sea level.
     * At sea level the wind has surfaceSpeed; at seaLevel + riseHeight it reaches topSpeed.
     */
    public double speedAt(int seaLevel, double y) {
        return speedAt(seaLevel, y, surfaceSpeed, topSpeed);
    }

    /** Calculates speed using weather-selected surface and upper-air values. */
    public double speedAt(int seaLevel, double y, double currentSurfaceSpeed, double currentTopSpeed) {
        double t = Mth.clamp((y - seaLevel) / riseHeight, 0.0, 1.0);
        // Smoothstep avoids a visible/physical kink at the start and end of the ramp.
        t = t * t * (3.0 - 2.0 * t);
        return Mth.clamp(Mth.lerp(t, currentSurfaceSpeed, currentTopSpeed), 0.0, 100.0);
    }

    /**
     * Generates a deterministic fallback profile for a biome.
     * The same biome ID always gets the same wind profile on every world and client.
     */
    public static WindProfile generatedFor(String biomeId) {
        long seed = 0x9E3779B97F4A7C15L ^ biomeId.hashCode();
        Random random = new Random(seed);

        double angle = random.nextDouble() * (Math.PI * 2.0);
        Vec3 direction = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));

        double surfaceSpeed = random.nextDouble() * 12.0;
        double topSpeed = 35.0 + random.nextDouble() * 65.0;
        double riseHeight = 140.0 + random.nextDouble() * 80.0;

        return new WindProfile(direction, surfaceSpeed, topSpeed, riseHeight);
    }
}
