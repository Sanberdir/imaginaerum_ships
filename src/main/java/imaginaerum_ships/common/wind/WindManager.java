package imaginaerum_ships.common.wind;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves the wind profile for the biome at a world position.
 * Profiles are deterministic by biome ID; explicit profiles registered with setProfile()
 * take priority over generated defaults.
 */
public final class WindManager {
    private static final ResourceLocation FALLBACK_BIOME = ResourceLocation.withDefaultNamespace("plains");

    private static final Map<ResourceLocation, WindProfile> GENERATED = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, WindProfile> OVERRIDES = new ConcurrentHashMap<>();

    private WindManager() {
    }

    public static WindSample getWind(Level level, Vec3 position) {
        BlockPos blockPos = BlockPos.containing(position.x, position.y, position.z);
        Holder<Biome> biomeHolder = level.getBiome(blockPos);

        ResourceLocation biomeId = biomeHolder.unwrapKey()
                .map(ResourceKey::location)
                .orElse(FALLBACK_BIOME);

        WindProfile profile = OVERRIDES.get(biomeId);
        boolean overridden = profile != null;
        if (profile == null) {
            profile = GENERATED.computeIfAbsent(
                    biomeId,
                    id -> WindProfile.generatedFor(id.toString())
            );
        }

        double speed;
        if (overridden) {
            // Explicit profiles retain their exact configured values and do not
            // receive automatic weather scaling.
            speed = profile.speedAt(level.getSeaLevel(), position.y);
        } else {
            speed = getWeatherSpeed(level, biomeId, profile, position.y);
        }

        return new WindSample(biomeId, profile.direction(), speed);
    }

    /**
     * Calculates weather-dependent wind speed. The configured surface ranges are:
     * clear: 0-12 blocks/s, rain: 20-40 with rare gusts up to 50,
     * thunderstorm: 40-70. Wind increases with altitude and is capped at 100.
     */
    private static double getWeatherSpeed(
            Level level,
            ResourceLocation biomeId,
            WindProfile profile,
            double y
    ) {
        double biomeFactor = Math.max(0.0, Math.min(1.0, profile.surfaceSpeed() / 12.0));
        double surfaceSpeed;
        double topSpeed;

        if (level.isThundering()) {
            // Storm strength is stable for the biome during one storm:
            // different biomes can be anywhere between 40 and 70 blocks/s.
            surfaceSpeed = 40.0 + biomeFactor * 30.0;
            topSpeed = Math.min(100.0, surfaceSpeed + 30.0);
        } else if (level.isRaining()) {
            // Rain has a 20-40 blocks/s base wind. A short gust occurs roughly
            // once every two in-game minutes for each biome and peaks at +10.
            surfaceSpeed = 20.0 + biomeFactor * 20.0;
            surfaceSpeed = Math.min(50.0, surfaceSpeed + rainGust(level.getGameTime(), biomeId));
            topSpeed = Math.min(100.0, surfaceSpeed + 20.0 + biomeFactor * 10.0);
        } else {
            // Calm weather keeps the original weak surface wind and stronger
            // high-altitude wind profile.
            surfaceSpeed = profile.surfaceSpeed();
            topSpeed = profile.topSpeed();
        }

        return profile.speedAt(level.getSeaLevel(), y, surfaceSpeed, topSpeed);
    }

    private static double rainGust(long gameTime, ResourceLocation biomeId) {
        final long period = 2400L; // two in-game minutes
        final long duration = 240L; // twelve seconds
        long offset = Math.floorMod((long) biomeId.hashCode(), period);
        long phase = Math.floorMod(gameTime + offset, period);
        if (phase >= duration) {
            return 0.0;
        }

        double progress = phase / (double) duration;
        double envelope = Math.sin(Math.PI * progress);
        return 10.0 * envelope * envelope;
    }

    /**
     * Overrides the automatically generated profile for a biome.
     * Direction is the direction the wind travels toward, in Minecraft world X/Z coordinates.
     * Explicit overrides use their surfaceSpeed/topSpeed values directly and bypass automatic weather ranges.
     */
    public static void setProfile(ResourceLocation biomeId, WindProfile profile) {
        OVERRIDES.put(biomeId, profile);
    }

    public static void removeProfile(ResourceLocation biomeId) {
        OVERRIDES.remove(biomeId);
    }

    public static void clearOverrides() {
        OVERRIDES.clear();
    }
}
