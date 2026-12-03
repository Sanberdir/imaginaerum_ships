package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record DisassembleShipPayload(int shipId) implements CustomPacketPayload {
    public static final Type<DisassembleShipPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ImaginaerumShips.MOD_ID, "disassemble_ship"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DisassembleShipPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, DisassembleShipPayload::shipId, DisassembleShipPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}