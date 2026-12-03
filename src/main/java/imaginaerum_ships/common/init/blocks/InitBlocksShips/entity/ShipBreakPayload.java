package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ShipBreakPayload(int shipId, BlockPos pos, boolean start) implements CustomPacketPayload {
    public static final Type<ShipBreakPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ImaginaerumShips.MOD_ID, "ship_break"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShipBreakPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, ShipBreakPayload::shipId,
                    BlockPos.STREAM_CODEC, ShipBreakPayload::pos,
                    ByteBufCodecs.BOOL, ShipBreakPayload::start,
                    ShipBreakPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}