package imaginaerum_ships.common.wind;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public record WindSample(ResourceLocation biomeId, Vec3 direction, double speed) {
    public static final double VISUAL_THRESHOLD = 20.0;

    public Vec3 velocityVector() {
        return direction.scale(speed);
    }

    public boolean shouldRenderStreaks() {
        return speed > VISUAL_THRESHOLD;
    }
}
