package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public final class ShipBreaking {
    private static final class Task {
        final int shipId; final BlockPos pos; float progress;
        Task(int shipId, BlockPos pos) { this.shipId = shipId; this.pos = pos; }
    }
    private static final Map<UUID, Task> TASKS = new HashMap<>();

    public static void handle(ServerPlayer player, ShipBreakPayload p) {
        if (!p.start()) { TASKS.remove(player.getUUID()); return; }
        if (!(player.serverLevel().getEntity(p.shipId()) instanceof ShipEntity ship)) return;
        if (!ship.getBlocks().containsKey(p.pos()) || !canBreak(player, ship, p.pos())) return;

        if (player.isCreative()) {
            ShipActions.breakBlock(player, ship, p.pos());
        } else {
            TASKS.put(player.getUUID(), new Task(ship.getId(), p.pos()));
        }
    }

    private static boolean canBreak(ServerPlayer player, ShipEntity ship, BlockPos local) {
        if (player.isSpectator() || !player.mayBuild()) return false;
        Vec3 center = ship.position().add(local.getX() + 0.5, local.getY() + 0.5, local.getZ() + 0.5);
        double r = player.blockInteractionRange() + 2;
        return player.getEyePosition().distanceToSqr(center) <= r * r;
    }

    /** Корабль изменился, локальные координаты устарели */
    public static void cancelFor(int shipId) {
        TASKS.values().removeIf(t -> t.shipId == shipId);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Task t = TASKS.get(player.getUUID());
        if (t == null) return;

        if (!(player.serverLevel().getEntity(t.shipId) instanceof ShipEntity ship)
                || !ship.getBlocks().containsKey(t.pos) || !canBreak(player, ship, t.pos)) {
            TASKS.remove(player.getUUID());
            return;
        }
        BlockState state = ship.getBlocks().get(t.pos);
        BlockPos worldPos = BlockPos.containing(ship.position().add(t.pos.getX(), t.pos.getY(), t.pos.getZ()));
        t.progress += state.getDestroyProgress(player, player.level(), worldPos);

        if (t.progress >= 1.0F) {
            TASKS.remove(player.getUUID());
            ShipActions.breakBlock(player, ship, t.pos);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        TASKS.remove(event.getEntity().getUUID());
    }
}