package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.respawn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ShipRespawnSavedData extends SavedData {

    private static final String DATA_NAME = "imaginaerum_ship_respawn";

    private final Map<UUID, RespawnPoint> points = new HashMap<>();

    public record RespawnPoint(UUID shipId, BlockPos localBedPos) {}

    public static ShipRespawnSavedData get(ServerLevel level) {
        ServerLevel storageLevel = level.getServer().overworld();

        return storageLevel.getDataStorage().computeIfAbsent(
                new Factory<>(
                        ShipRespawnSavedData::new,
                        ShipRespawnSavedData::load,
                        null
                ),
                DATA_NAME
        );
    }

    private static ShipRespawnSavedData load(
            CompoundTag tag,
            HolderLookup.Provider provider
    ) {
        ShipRespawnSavedData data = new ShipRespawnSavedData();

        CompoundTag pointsTag = tag.getCompound("Points");

        for (String key : pointsTag.getAllKeys()) {
            CompoundTag pointTag = pointsTag.getCompound(key);

            if (!pointTag.hasUUID("Ship")) continue;

            BlockPos localBedPos = new BlockPos(
                    pointTag.getInt("X"),
                    pointTag.getInt("Y"),
                    pointTag.getInt("Z")
            );

            data.points.put(
                    UUID.fromString(key),
                    new RespawnPoint(
                            pointTag.getUUID("Ship"),
                            localBedPos
                    )
            );
        }

        return data;
    }

    @Override
    public CompoundTag save(
            CompoundTag tag,
            HolderLookup.Provider provider
    ) {
        CompoundTag pointsTag = new CompoundTag();

        for (Map.Entry<UUID, RespawnPoint> entry : points.entrySet()) {
            RespawnPoint point = entry.getValue();

            CompoundTag pointTag = new CompoundTag();

            pointTag.putUUID("Ship", point.shipId());
            pointTag.putInt("X", point.localBedPos().getX());
            pointTag.putInt("Y", point.localBedPos().getY());
            pointTag.putInt("Z", point.localBedPos().getZ());

            pointsTag.put(entry.getKey().toString(), pointTag);
        }

        tag.put("Points", pointsTag);
        return tag;
    }

    public void put(UUID trackingId, UUID shipId, BlockPos localBedPos) {
        points.put(
                trackingId,
                new RespawnPoint(shipId, localBedPos)
        );

        setDirty();
    }

    @Nullable
    public RespawnPoint get(UUID trackingId) {
        return points.get(trackingId);
    }

    public void remove(UUID trackingId) {
        if (points.remove(trackingId) != null) {
            setDirty();
        }
    }
}