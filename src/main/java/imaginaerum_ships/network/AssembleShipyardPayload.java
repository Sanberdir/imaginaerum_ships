package imaginaerum_ships.network;

import imaginaerum_ships.ImaginaerumShips;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Клиент -> сервер: «собрать корабль из области верфи в позиции pos». */
public record AssembleShipyardPayload(BlockPos pos) implements CustomPacketPayload {

    public static final Type<AssembleShipyardPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ImaginaerumShips.MOD_ID, "assemble_shipyard"));

    public static final StreamCodec<ByteBuf, AssembleShipyardPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, AssembleShipyardPayload::pos,
            AssembleShipyardPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}