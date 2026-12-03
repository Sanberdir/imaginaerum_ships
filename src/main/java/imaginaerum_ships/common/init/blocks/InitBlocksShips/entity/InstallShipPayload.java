package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record InstallShipPayload(BlockPos pos) implements CustomPacketPayload {
    public static final Type<InstallShipPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ImaginaerumShips.MOD_ID, "install_ship"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InstallShipPayload> STREAM_CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, InstallShipPayload::pos, InstallShipPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}