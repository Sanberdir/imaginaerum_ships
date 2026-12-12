package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.fluid;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public final class ShipOxygenEvents {

    private ShipOxygenEvents() {}

    @SubscribeEvent
    public static void onBreathe(LivingBreatheEvent event) {
        LivingEntity living = event.getEntity();
        if (living.level().isClientSide) return;
        if (living instanceof Player p && p.getAbilities().invulnerable) return;

        // Глаза в воде plot-чанка => принудительно "не могу дышать"
        Vec3 eye = living.getEyePosition();
        double y = eye.y - 0.11111111;
        AABB probe = new AABB(
                eye.x - 0.001, y, eye.z - 0.001,
                eye.x + 0.001, y + 0.001, eye.z + 0.001);

        if (ShipFluids.depthInShips(living.level(), probe, FluidTags.WATER) >= 0.0) {
            event.setCanBreathe(false);
        }
    }
}