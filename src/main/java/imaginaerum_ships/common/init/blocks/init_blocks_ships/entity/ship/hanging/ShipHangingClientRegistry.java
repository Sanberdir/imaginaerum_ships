package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.HangingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Клиентские зеркала hanging-сущностей, которые физически находятся в plot. */
public final class ShipHangingClientRegistry {

    private record Key(int shipId, int hangingId) {}

    public record ClientEntry(int shipId, int hangingId, HangingEntity entity) {}

    public record Owner(int shipId, int hangingId) {}

    private static final Map<Key, HangingEntity> ENTITIES = new HashMap<>();
    private static final Map<Entity, Owner> OWNERS = new IdentityHashMap<>();
    private static ClientLevel currentLevel;

    private ShipHangingClientRegistry() {}

    public static void accept(ShipHangingSyncPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) return;

        ensureLevel(level);

        if (payload.hangingId() == -1 && payload.removed()) {
            removeShip(payload.shipId());
            return;
        }

        Key key = new Key(payload.shipId(), payload.hangingId());
        HangingEntity existing = ENTITIES.get(key);

        if (payload.removed()) {
            remove(key, existing);
            return;
        }

        CompoundTag tag = payload.data();
        if (existing != null) {
            existing.load(tag.copy());
            existing.setId(payload.hangingId());
            existing.setOldPosAndRot();
            return;
        }

        Optional<Entity> decoded = EntityType.create(tag.copy(), level);
        if (decoded.isEmpty() || !(decoded.get() instanceof HangingEntity hanging)) {
            return;
        }

        hanging.setId(payload.hangingId());
        hanging.setOldPosAndRot();

        ENTITIES.put(key, hanging);
        OWNERS.put(hanging, new Owner(payload.shipId(), payload.hangingId()));
    }

    public static List<ClientEntry> entries(ClientLevel level) {
        ensureLevel(level);
        List<ClientEntry> result = new ArrayList<>(ENTITIES.size());

        for (Map.Entry<Key, HangingEntity> entry : ENTITIES.entrySet()) {
            Key key = entry.getKey();
            HangingEntity hanging = entry.getValue();
            if (hanging.isRemoved()) continue;
            result.add(new ClientEntry(key.shipId(), key.hangingId(), hanging));
        }

        return result;
    }

    @Nullable
    public static Owner ownerOf(Entity entity) {
        return OWNERS.get(entity);
    }

    private static void removeShip(int shipId) {
        List<Key> remove = new ArrayList<>();
        for (Key key : ENTITIES.keySet()) {
            if (key.shipId() == shipId) remove.add(key);
        }
        for (Key key : remove) {
            remove(key, ENTITIES.get(key));
        }
    }

    private static void remove(Key key, @Nullable HangingEntity entity) {
        HangingEntity removed = ENTITIES.remove(key);
        if (removed != null) OWNERS.remove(removed);
        if (entity != null && entity != removed) OWNERS.remove(entity);
    }

    private static void ensureLevel(ClientLevel level) {
        if (currentLevel == level) return;
        ENTITIES.clear();
        OWNERS.clear();
        currentLevel = level;
    }

    public static void clear() {
        ENTITIES.clear();
        OWNERS.clear();
        currentLevel = null;
    }
}
