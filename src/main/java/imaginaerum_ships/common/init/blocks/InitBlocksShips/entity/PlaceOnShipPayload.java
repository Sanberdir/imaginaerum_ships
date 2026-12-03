package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public record PlaceOnShipPayload(int shipId, BlockPos clicked, Direction face, Vec3 hit, boolean offhand)
        implements CustomPacketPayload {

    public static final Type<PlaceOnShipPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ImaginaerumShips.MOD_ID, "place_on_ship"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PlaceOnShipPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.shipId);
                buf.writeBlockPos(p.clicked);
                buf.writeEnum(p.face);
                buf.writeDouble(p.hit.x); buf.writeDouble(p.hit.y); buf.writeDouble(p.hit.z);
                buf.writeBoolean(p.offhand);
            },
            buf -> new PlaceOnShipPayload(buf.readVarInt(), buf.readBlockPos(), buf.readEnum(Direction.class),
                    new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}