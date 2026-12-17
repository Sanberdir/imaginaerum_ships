package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import imaginaerum_ships.mixin.entity.HangingEntitySupportAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * Серверный реестр hanging-сущностей, принадлежащих корабельным plot'ам.
 *
 * Сущности физически остаются в Level по координатам plot. Они не добавляются в обычный
 * entity tracker для игроков около корабля: вместо этого реестр рассылает их NBT клиентам,
 * которые отслеживают родительский ShipEntity.
 */
@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public final class ShipPlotHangingServerRegistry {

    private static final Map<ServerLevel, Map<Integer, Entry>> LEVELS = new WeakHashMap<>();

    private ShipPlotHangingServerRegistry() {}

    private static final class Entry {
        final HangingEntity entity;
        ShipEntity ship;
        CompoundTag lastSent;

        Entry(HangingEntity entity, ShipEntity ship) {
            this.entity = entity;
            this.ship = ship;
        }
    }

    private static Map<Integer, Entry> entries(ServerLevel level) {
        return LEVELS.computeIfAbsent(level, ignored -> new HashMap<>());
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof HangingEntity hanging)) return;

        // Как в Sable, принадлежность определяется опорными блоками рамки/картины,
        // а не центром её bounding box: большая картина может выходить за границу plot.
        ShipPlot plot = findSupportPlot(level, hanging);
        if (plot == null) return;

        ShipEntity ship = plot.getShip();
        if (ship == null || ship.isRemoved()) return;

        Entry entry = new Entry(hanging, ship);
        entry.lastSent = save(hanging);
        entries(level).put(hanging.getId(), entry);

        sendToTrackingPlayers(ship, hanging, entry.lastSent, false);
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity() instanceof HangingEntity hanging)) return;

        Map<Integer, Entry> map = LEVELS.get(level);
        if (map == null) return;

        Entry entry = map.remove(hanging.getId());
        if (entry != null && entry.entity == hanging && entry.ship != null) {
            sendRemove(entry.ship, hanging.getId());
        }

        if (map.isEmpty()) LEVELS.remove(level);
    }

    /** Первый снимок отправляется отдельно при начале отслеживания корабля. */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!(event.getTarget() instanceof ShipEntity ship)) return;

        Map<Integer, Entry> map = LEVELS.get(player.serverLevel());
        if (map == null) return;

        for (Entry entry : new ArrayList<>(map.values())) {
            if (entry.entity.isRemoved() || entry.ship != ship) continue;
            CompoundTag tag = save(entry.entity);
            entry.lastSent = tag.copy();
            PacketDistributor.sendToPlayer(
                    player,
                    new ShipHangingSyncPayload(ship.getId(), entry.entity.getId(), false, tag)
            );
        }
    }

    /** Убираем клиентские зеркала, когда родительский корабль перестал отслеживаться. */
    @SubscribeEvent
    public static void onStopTracking(PlayerEvent.StopTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!(event.getTarget() instanceof ShipEntity ship)) return;

        PacketDistributor.sendToPlayer(
                player,
                new ShipHangingSyncPayload(ship.getId(), -1, true, new CompoundTag())
        );
    }

    /** Синхронизируем только изменившиеся NBT-снимки и перепривязываем сущность при загрузке корабля. */
    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        Map<Integer, Entry> map = LEVELS.get(level);
        if (map == null || map.isEmpty()) return;

        Iterator<Map.Entry<Integer, Entry>> iterator = map.entrySet().iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next().getValue();
            HangingEntity hanging = entry.entity;

            if (hanging.isRemoved()) {
                if (entry.ship != null) sendRemove(entry.ship, hanging.getId());
                iterator.remove();
                continue;
            }

            ShipPlot currentPlot = findSupportPlot(level, hanging);
            ShipEntity currentShip = currentPlot == null ? null : currentPlot.getShip();

            // Если опорные блоки больше не принадлежат кораблю, перестаём считать
            // сущность корабельной и удаляем её зеркало у наблюдателей.
            if (currentShip == null || currentShip.isRemoved()) {
                if (entry.ship != null) sendRemove(entry.ship, hanging.getId());
                iterator.remove();
                continue;
            }

            if (currentShip != entry.ship) {
                if (entry.ship != null) sendRemove(entry.ship, hanging.getId());
                entry.ship = currentShip;
                entry.lastSent = null;
                CompoundTag tag = save(hanging);
                entry.lastSent = tag.copy();
                sendToTrackingPlayers(currentShip, hanging, tag, false);
            }

            CompoundTag current = save(hanging);
            if (!current.equals(entry.lastSent)) {
                entry.lastSent = current.copy();
                sendToTrackingPlayers(entry.ship, hanging, current, false);
            }
        }

        if (map.isEmpty()) LEVELS.remove(level);
    }

    @org.jetbrains.annotations.Nullable
    private static ShipPlot findSupportPlot(ServerLevel level, HangingEntity hanging) {
        AABB supportBox = ((HangingEntitySupportAccessor) hanging)
                .imaginaerum$calculateSupportBox();

        for (BlockPos supportPos : BlockPos.betweenClosedStream(supportBox).toList()) {
            ShipPlot plot = ShipPlotManager.findPlot(
                    level,
                    supportPos.getX(),
                    supportPos.getZ()
            );
            if (plot != null) {
                return plot;
            }
        }

        return null;
    }

    private static CompoundTag save(HangingEntity entity) {
        CompoundTag tag = entity.saveWithoutId(new CompoundTag());
        tag.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
        return tag;
    }

    private static void sendToTrackingPlayers(
            ShipEntity ship,
            HangingEntity entity,
            CompoundTag tag,
            boolean removed
    ) {
        PacketDistributor.sendToPlayersTrackingEntity(
                ship,
                new ShipHangingSyncPayload(ship.getId(), entity.getId(), removed, tag.copy())
        );
    }

    private static void sendRemove(ShipEntity ship, int hangingId) {
        if (ship.isRemoved()) return;
        PacketDistributor.sendToPlayersTrackingEntity(
                ship,
                new ShipHangingSyncPayload(ship.getId(), hangingId, true, new CompoundTag())
        );
    }

    @org.jetbrains.annotations.Nullable
    public static ShipEntity findShipFor(ServerLevel level, HangingEntity hanging) {
        ShipPlot plot = findSupportPlot(level, hanging);
        if (plot == null) return null;
        ShipEntity ship = plot.getShip();
        return ship == null || ship.isRemoved() ? null : ship;
    }

    @org.jetbrains.annotations.Nullable
    public static HangingEntity get(ServerLevel level, int shipId, int hangingId) {
        Map<Integer, Entry> map = LEVELS.get(level);
        if (map == null) return null;

        Entry entry = map.get(hangingId);
        if (entry == null || entry.entity.isRemoved() || entry.ship == null) return null;
        if (entry.ship.getId() != shipId || entry.ship.isRemoved()) return null;
        return entry.entity;
    }

    /**
     * Серверная валидация реального попадания. Луч игрока переводится в plot, после чего
     * проверяются AABB рамки/картины и блоки, закрывающие её от игрока.
     */
    public static boolean canPlayerHit(ServerPlayer player, ShipEntity ship, HangingEntity hanging) {
        if (player.serverLevel() != ship.level()) return false;
        if (ship.getPlot() == null || hanging.isRemoved()) return false;
        if (player.isSpectator()) return false;

        double reach = player.entityInteractionRange();
        Vec3 eyeWorld = player.getEyePosition();
        Vec3 endWorld = eyeWorld.add(player.getViewVector(1.0F).scale(reach));

        Vec3 startPlot = ship.worldToPlot(eyeWorld);
        Vec3 endPlot = ship.worldToPlot(endWorld);

        Optional<Vec3> frameHit = hanging.getBoundingBox().inflate(0.10).clip(startPlot, endPlot);
        if (frameHit.isEmpty()) return false;

        Vec3 hit = frameHit.get();
        double hitDistanceSqr = startPlot.distanceToSqr(hit);
        if (hitDistanceSqr > reach * reach + 1.0E-4) return false;

        BlockHitResult obstruction = player.serverLevel().clip(new ClipContext(
                startPlot,
                hit,
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,
                player
        ));

        return obstruction.getType() == net.minecraft.world.phys.HitResult.Type.MISS
                || obstruction.getLocation().distanceToSqr(startPlot) + 1.0E-4 >= hitDistanceSqr;
    }

    public static void handleInteraction(ServerPlayer player, ShipHangingInteractPayload payload) {
        if (payload.action() != ShipHangingInteractPayload.INTERACT
                && payload.action() != ShipHangingInteractPayload.ATTACK) {
            return;
        }

        Entity shipEntity = player.serverLevel().getEntity(payload.shipId());
        if (!(shipEntity instanceof ShipEntity ship) || ship.isRemoved()) return;

        HangingEntity hanging = get(player.serverLevel(), payload.shipId(), payload.hangingId());
        if (hanging == null) return;

        // Повторно убеждаемся, что hanging-сущность всё ещё находится в plot именно этого корабля.
        ShipPlot plot = findSupportPlot(player.serverLevel(), hanging);
        if (plot == null || plot.getShip() != ship) return;
        if (!canPlayerHit(player, ship, hanging)) return;

        if (payload.action() == ShipHangingInteractPayload.ATTACK) {
            player.attack(hanging);
            return;
        }

        if (payload.hand() < 0 || payload.hand() >= InteractionHand.values().length) return;
        InteractionHand hand = InteractionHand.values()[payload.hand()];
        InteractionResult result = hanging.interact(player, hand);
        if (result.consumesAction()) {
            player.swing(hand, true);
        }
    }
}
