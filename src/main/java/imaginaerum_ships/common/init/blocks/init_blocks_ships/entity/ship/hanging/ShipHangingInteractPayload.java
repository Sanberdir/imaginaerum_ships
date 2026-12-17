package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Клиент -> сервер: взаимодействие с зеркалом HangingEntity на корабле. */
public record ShipHangingInteractPayload(
        int shipId,
        int hangingId,
        int action,
        int hand
) implements CustomPacketPayload {

    public static final int INTERACT = 0;
    public static final int ATTACK = 1;

    public static final Type<ShipHangingInteractPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ImaginaerumShips.MOD_ID, "ship_hanging_interact")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ShipHangingInteractPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        buf.writeVarInt(payload.shipId());
                        buf.writeVarInt(payload.hangingId());
                        buf.writeByte(payload.action());
                        buf.writeByte(payload.hand());
                    },
                    buf -> new ShipHangingInteractPayload(
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readUnsignedByte(),
                            buf.readUnsignedByte()
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
