package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;

import io.netty.buffer.ByteBuf;

import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record RopeTensionPayload(
        BlockPos pos,
        boolean slack
) implements CustomPacketPayload {

    public static final Type<RopeTensionPayload> TYPE =
            new Type<>(
                    ResourceLocation.fromNamespaceAndPath(
                            ImaginaerumShips.MOD_ID,
                            "rope_tension"
                    )
            );

    public static final StreamCodec<ByteBuf, RopeTensionPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC,
                    RopeTensionPayload::pos,

                    ByteBufCodecs.BOOL,
                    RopeTensionPayload::slack,

                    RopeTensionPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}