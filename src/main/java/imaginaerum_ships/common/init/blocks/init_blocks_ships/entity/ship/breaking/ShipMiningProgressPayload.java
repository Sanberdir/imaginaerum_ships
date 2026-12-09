package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking;


import imaginaerum_ships.ImaginaerumShips;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ShipMiningProgressPayload(
        int shipId,
        BlockPos pos,
        int stage
) implements CustomPacketPayload {

    public static final Type<ShipMiningProgressPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(
                    ImaginaerumShips.MOD_ID,
                    "ship_mining_progress"
            ));

    public static final StreamCodec<ByteBuf, ShipMiningProgressPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    ShipMiningProgressPayload::shipId,
                    BlockPos.STREAM_CODEC,
                    ShipMiningProgressPayload::pos,
                    ByteBufCodecs.VAR_INT,
                    ShipMiningProgressPayload::stage,
                    ShipMiningProgressPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}