package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID, value = Dist.CLIENT)
public class ShipStepSounds {
    private static Vec3 last;
    private static double dist;

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (mc.level == null || p == null || mc.isPaused()) { last = null; return; }

        Vec3 now = p.position();
        if (last == null) { last = now; return; }
        double dx = now.x - last.x, dz = now.z - last.z;
        last = now;
        if (!p.onGround() || p.isShiftKeyDown() || p.isSpectator()) return;

        BlockState under = blockUnder(mc, p);
        if (under == null) { dist = 0; return; }

        dist += Math.sqrt(dx * dx + dz * dz);
        if (dist < 0.6) return;
        dist = 0;

        SoundType st = under.getSoundType();
        mc.level.playLocalSound(p.getX(), p.getY(), p.getZ(), st.getStepSound(), SoundSource.PLAYERS,
                st.getVolume() * 0.15F, st.getPitch(), false);
    }

    private static BlockState blockUnder(Minecraft mc, Player p) {
        for (ShipEntity ship : mc.level.getEntitiesOfClass(ShipEntity.class,
                p.getBoundingBox().inflate(ShipEntity.MAX_SIZE))) {
            Vec3 l = p.position().subtract(ship.position());
            BlockState s = ship.getBlocks().get(BlockPos.containing(l.x, l.y - 0.01, l.z));
            if (s != null && !s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) return s;
        }
        return null;
    }
}