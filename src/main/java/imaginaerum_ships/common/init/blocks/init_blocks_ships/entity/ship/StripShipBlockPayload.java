
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship;

import imaginaerum_ships.ImaginaerumShips;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record StripShipBlockPayload(
        int shipId,
        BlockPos pos
) implements CustomPacketPayload {

    public static final Type<StripShipBlockPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(
                    ImaginaerumShips.MOD_ID,
                    "strip_ship_block"
            ));

    public static final StreamCodec<ByteBuf, StripShipBlockPayload>
            STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            StripShipBlockPayload::shipId,
            BlockPos.STREAM_CODEC,
            StripShipBlockPayload::pos,
            StripShipBlockPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
