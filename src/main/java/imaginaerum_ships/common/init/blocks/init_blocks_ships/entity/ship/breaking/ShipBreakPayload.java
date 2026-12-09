package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking;

import imaginaerum_ships.ImaginaerumShips;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ShipBreakPayload(
        int shipId,
        BlockPos pos,
        boolean active
) implements CustomPacketPayload {

    public static final Type<ShipBreakPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(
                    ImaginaerumShips.MOD_ID,
                    "ship_break"
            )
    );

    public static final StreamCodec<ByteBuf, ShipBreakPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    ShipBreakPayload::shipId,

                    BlockPos.STREAM_CODEC,
                    ShipBreakPayload::pos,

                    ByteBufCodecs.BOOL,
                    ShipBreakPayload::active,

                    ShipBreakPayload::new
            );

    public ShipBreakPayload(int shipId, BlockPos pos) {
        this(shipId, pos, true);
    }

    public static ShipBreakPayload stop() {
        return new ShipBreakPayload(-1, BlockPos.ZERO, false);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}