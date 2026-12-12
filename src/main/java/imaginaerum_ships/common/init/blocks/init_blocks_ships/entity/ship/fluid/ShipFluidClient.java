package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.fluid;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID, value = Dist.CLIENT)
public final class ShipFluidClient {

    private ShipFluidClient() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;

        if (player == null || mc.level == null || player.isSpectator()
                || player.getAbilities().flying || !mc.options.keyJump.isDown()) return;

        AABB body = player.getBoundingBox().deflate(0.001);
        double depth = Math.max(
                ShipFluids.depthInShips(mc.level, body, FluidTags.WATER),
                ShipFluids.depthInShips(mc.level, body, FluidTags.LAVA));

        if (depth >= 0.0) {
            player.setDeltaMovement(player.getDeltaMovement().add(0.0, 0.04, 0.0));
        }
    }
}