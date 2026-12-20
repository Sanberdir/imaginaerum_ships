package imaginaerum_ships.common.wind;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.monster.Phantom;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = "imaginaerum_ships")
public final class WindMobEvents {

    private WindMobEvents() {
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();

        if (entity.level().isClientSide()) {
            return;
        }

        if (entity instanceof Phantom || entity instanceof Bee) {
            WindPhysics.tickFlyingMob(
                    (net.minecraft.world.entity.LivingEntity) entity
            );
        }
    }
}