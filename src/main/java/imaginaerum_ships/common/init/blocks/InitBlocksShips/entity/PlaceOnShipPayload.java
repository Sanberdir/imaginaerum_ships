package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record PlaceOnShipPayload(int shipId, BlockPos target, Direction face, boolean offhand)
        implements CustomPacketPayload {
    public static final Type<PlaceOnShipPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ImaginaerumShips.MOD_ID, "place_on_ship"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlaceOnShipPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, PlaceOnShipPayload::shipId,
                    BlockPos.STREAM_CODEC, PlaceOnShipPayload::target,
                    Direction.STREAM_CODEC, PlaceOnShipPayload::face,
                    ByteBufCodecs.BOOL, PlaceOnShipPayload::offhand,
                    PlaceOnShipPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}