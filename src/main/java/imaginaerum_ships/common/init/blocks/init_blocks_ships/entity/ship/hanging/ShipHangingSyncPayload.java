package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Сервер -> клиент: снимок HangingEntity, который остаётся в координатах plot. */
public record ShipHangingSyncPayload(
        int shipId,
        int hangingId,
        boolean removed,
        CompoundTag data
) implements CustomPacketPayload {

    public static final Type<ShipHangingSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ImaginaerumShips.MOD_ID, "ship_hanging_sync")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ShipHangingSyncPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        buf.writeVarInt(payload.shipId());
                        buf.writeVarInt(payload.hangingId());
                        buf.writeBoolean(payload.removed());
                        buf.writeNbt(payload.data());
                    },
                    buf -> {
                        int shipId = buf.readVarInt();
                        int hangingId = buf.readVarInt();
                        boolean removed = buf.readBoolean();
                        CompoundTag data = buf.readNbt();
                        return new ShipHangingSyncPayload(
                                shipId,
                                hangingId,
                                removed,
                                data == null ? new CompoundTag() : data
                        );
                    }
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
