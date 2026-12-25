package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;

import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        bus = EventBusSubscriber.Bus.MOD,
        value = Dist.CLIENT
)
public final class RopeModelRegistration {

    public static final ModelResourceLocation ROPE_JOINT_MODEL =
            ModelResourceLocation.standalone(
                    ResourceLocation.fromNamespaceAndPath(
                            ImaginaerumShips.MOD_ID,
                            "item/rope_joint"
                    )
            );

    public static final ModelResourceLocation ROPE_SEGMENT_MODEL =
            ModelResourceLocation.standalone(
                    ResourceLocation.fromNamespaceAndPath(
                            ImaginaerumShips.MOD_ID,
                            "item/rope_segment"
                    )
            );
    public static final ModelResourceLocation ROPE_PULLEY_MODEL =
            ModelResourceLocation.standalone(
                    ResourceLocation.fromNamespaceAndPath(
                            ImaginaerumShips.MOD_ID,
                            "item/rope_pulley"
                    )
            );
    private RopeModelRegistration() {}

    @SubscribeEvent
    public static void registerAdditionalModels(
            ModelEvent.RegisterAdditional event
    ) {
        event.register(ROPE_JOINT_MODEL);
        event.register(ROPE_SEGMENT_MODEL);
        event.register(ROPE_PULLEY_MODEL);
        System.out.println("[SHIP ROPE] Registered joint and segment models");
    }
}