package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.place;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

/** Клиент -> сервер: поставить блок на грань блока корабля (всё в локальных координатах). */
public record ShipPlacePayload(int shipId, BlockPos pos, Direction face, Vec3 hit, InteractionHand hand)
        implements CustomPacketPayload {

    public static final Type<ShipPlacePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ImaginaerumShips.MOD_ID, "ship_place"));
    public static final StreamCodec<FriendlyByteBuf, ShipPlacePayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.shipId);
                buf.writeBlockPos(p.pos);
                buf.writeEnum(p.face);
                buf.writeDouble(p.hit.x);
                buf.writeDouble(p.hit.y);
                buf.writeDouble(p.hit.z);
                buf.writeEnum(p.hand);
            },
            buf -> new ShipPlacePayload(
                    buf.readVarInt(),

                    buf.readBlockPos(),
                    buf.readEnum(Direction.class),
                    new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                    buf.readEnum(InteractionHand.class)));

    @Override
    public Type<? extends CustomPacketPayload> type() {

        return TYPE; }
}