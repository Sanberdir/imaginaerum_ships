package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.fluid;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.Map;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public final class ShipFluidEffects {

    private static final Map<LivingEntity, Integer> AIR = new WeakHashMap<>();

    private ShipFluidEffects() {}

    private static boolean hasShips(Level level) {
        return !ShipPlotManager.get(level).getAllPlots().isEmpty();
    }

    @SubscribeEvent
    public static void onPre(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof LivingEntity living)) return;
        if (living.level().isClientSide || !hasShips(living.level())) return;

        // Ваниль в конце тика пополнит воздух, поэтому запоминаем значение до неё.
        AIR.put(living, living.getAirSupply());
    }

    @SubscribeEvent
    public static void onPost(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity living) || living.isSpectator()) return;

        Level level = living.level();
        if (!hasShips(level)) return;

        AABB body = living.getBoundingBox().deflate(0.001);
        double lava = ShipFluids.depthInShips(level, body, FluidTags.LAVA);
        double water = ShipFluids.depthInShips(level, body, FluidTags.WATER);

        if (lava >= 0.0) {
            drag(living, 0.5);
            living.fallDistance *= 0.5F;

            if (!level.isClientSide && !living.fireImmune()) {
                living.igniteForSeconds(15.0F);
                living.hurt(living.damageSources().lava(), 4.0F);
            }
        } else if (water >= 0.0) {
            drag(living, 0.8);
            living.resetFallDistance();

            if (!level.isClientSide) living.setRemainingFireTicks(0);
        }

        if (!level.isClientSide) tickAir(living);
    }

    private static void drag(LivingEntity living, double factor) {
        if (living instanceof Player p && p.getAbilities().flying) return;

        Vec3 d = living.getDeltaMovement();
        living.setDeltaMovement(d.x * factor, d.y * factor, d.z * factor);
    }

    /** То же, что делает LivingEntity.baseTick при погружённых глазах. */
    private static void tickAir(LivingEntity living) {
        Integer before = AIR.remove(living);
        if (before == null) return;

        Vec3 eye = living.getEyePosition();
        double y = eye.y - 0.11111111;
        AABB probe = new AABB(eye.x - 0.001, y, eye.z - 0.001, eye.x + 0.001, y + 0.001, eye.z + 0.001);

        if (ShipFluids.depthInShips(living.level(), probe, FluidTags.WATER) < 0.0) return;

        boolean canBreathe = living.canBreatheUnderwater()
                || MobEffectUtil.hasWaterBreathing(living)
                || (living instanceof Player p && p.getAbilities().invulnerable);
        if (canBreathe) return;

        int air = before;
        double bonus = living.getAttributeValue(Attributes.OXYGEN_BONUS);
        if (bonus <= 0.0 || living.getRandom().nextDouble() <= 1.0 / (bonus + 1.0)) air--;

        if (air == -20) {
            air = 0;
            living.hurt(living.damageSources().drown(), 2.0F);
        }
        living.setAirSupply(air);
    }
}