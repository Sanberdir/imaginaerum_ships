package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship;

import imaginaerum_ships.ImaginaerumShips;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Сервер -> клиент: блок корабля изменился. */
public record ShipBlockUpdatePayload(int shipId, BlockPos pos, BlockState state) implements CustomPacketPayload {

    public static final Type<ShipBlockUpdatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ImaginaerumShips.MOD_ID, "ship_block_update"));

    private static final StreamCodec<ByteBuf, BlockState> STATE = ByteBufCodecs.idMapper(
            Block.BLOCK_STATE_REGISTRY::byId, Block.BLOCK_STATE_REGISTRY::getId);

    public static final StreamCodec<ByteBuf, ShipBlockUpdatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ShipBlockUpdatePayload::shipId,
            BlockPos.STREAM_CODEC, ShipBlockUpdatePayload::pos,
            STATE, ShipBlockUpdatePayload::state,
            ShipBlockUpdatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}