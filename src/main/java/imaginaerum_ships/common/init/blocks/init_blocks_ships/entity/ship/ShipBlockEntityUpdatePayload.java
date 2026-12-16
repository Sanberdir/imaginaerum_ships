
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship;

import imaginaerum_ships.ImaginaerumShips;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ShipBlockEntityUpdatePayload(
        int shipId,
        BlockPos pos,
        CompoundTag tag
) implements CustomPacketPayload {

    public static final Type<ShipBlockEntityUpdatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(
                    ImaginaerumShips.MOD_ID,
                    "ship_block_entity_update"
            ));

    public static final StreamCodec<ByteBuf, ShipBlockEntityUpdatePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    ShipBlockEntityUpdatePayload::shipId,

                    BlockPos.STREAM_CODEC,
                    ShipBlockEntityUpdatePayload::pos,

                    ByteBufCodecs.TRUSTED_COMPOUND_TAG,
                    ShipBlockEntityUpdatePayload::tag,

                    ShipBlockEntityUpdatePayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
