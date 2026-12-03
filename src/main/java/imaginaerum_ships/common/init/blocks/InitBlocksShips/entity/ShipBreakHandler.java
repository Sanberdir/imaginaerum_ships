package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID, value = Dist.CLIENT)
public class ShipBreakHandler {
    private static int shipId = -1;
    private static BlockPos pos;
    private static float progress;
    private static int hitTick, cooldown;

    /** Корабль ближе всего, что видит ванильный луч */
    private static ShipRaycast.ShipHit currentHit(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.screen != null) return null;
        ShipRaycast.ShipHit h = ShipRaycast.cast(mc.level, mc.player);
        if (h == null) return null;
        Vec3 eye = mc.player.getEyePosition();
        if (mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS
                && mc.hitResult.getLocation().distanceToSqr(eye) < h.location().distanceToSqr(eye)) return null;
        return h;
    }

    /** Не даём ваниле бить по пустоте или по блоку за кораблём */
    @SubscribeEvent
    public static void onAttack(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack()) return;
        if (currentHit(Minecraft.getInstance()) != null) {
            event.setCanceled(true);
            event.setSwingHand(true);
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        boolean down = player != null && mc.gameMode != null && mc.screen == null
                && mc.options.keyAttack.isDown() && mc.mouseHandler.isMouseGrabbed();
        ShipRaycast.ShipHit hit = down ? currentHit(mc) : null;

        if (cooldown > 0) cooldown--;
        if (hit == null) { stop(mc); return; }

        mc.gameMode.stopDestroyBlock();   // ваниле не даём разрушать блок позади корабля

        if (hit.ship().getId() != shipId || !hit.pos().equals(pos)) {
            stop(mc);
            if (player.isCreative() && cooldown > 0) return;
            shipId = hit.ship().getId();
            pos = hit.pos();
            progress = 0;
            hitTick = 0;
            PacketDistributor.sendToServer(new ShipBreakPayload(shipId, pos, true));
            if (player.isCreative()) { cooldown = 5; return; }
        }
        if (player.isCreative()) return;

        BlockState state = hit.ship().getBlocks().get(pos);
        if (state == null) return;
        BlockPos worldPos = BlockPos.containing(hit.ship().position().add(pos.getX(), pos.getY(), pos.getZ()));
        progress += state.getDestroyProgress(player, mc.level, worldPos);

        if (hitTick % 4 == 0) {
            SoundType st = state.getSoundType();
            Vec3 l = hit.location();
            mc.level.playLocalSound(l.x, l.y, l.z, st.getHitSound(), SoundSource.BLOCKS,
                    (st.getVolume() + 1.0F) / 8.0F, st.getPitch() * 0.5F, false);
        }
        hitTick++;
        player.swing(InteractionHand.MAIN_HAND);

        hit.ship().crackPos = pos;
        hit.ship().crackStage = progress >= 1.0F ? -1 : (int) (progress * 10.0F);
    }

    private static void stop(Minecraft mc) {
        if (shipId == -1) return;
        PacketDistributor.sendToServer(new ShipBreakPayload(shipId, pos, false));
        if (mc.level != null && mc.level.getEntity(shipId) instanceof ShipEntity ship) {
            ship.crackStage = -1;
        }
        shipId = -1;
        pos = null;
        progress = 0;
    }
}