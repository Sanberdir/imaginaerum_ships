package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;

public record ShipSyncPayload(int id, double x, double y, double z, int sx, int sy, int sz,
                              Map<BlockPos, BlockState> blocks) implements CustomPacketPayload {

    public static final Type<ShipSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ImaginaerumShips.MOD_ID, "ship_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShipSyncPayload> STREAM_CODEC =
            StreamCodec.of(ShipSyncPayload::write, ShipSyncPayload::read);

    public static ShipSyncPayload of(ShipEntity s) {
        return new ShipSyncPayload(s.getId(), s.getX(), s.getY(), s.getZ(),
                s.getSizeX(), s.getSizeY(), s.getSizeZ(), new LinkedHashMap<>(s.getBlocks()));
    }

    private static void write(RegistryFriendlyByteBuf buf, ShipSyncPayload p) {
        buf.writeVarInt(p.id);
        buf.writeDouble(p.x); buf.writeDouble(p.y); buf.writeDouble(p.z);
        buf.writeVarInt(p.sx); buf.writeVarInt(p.sy); buf.writeVarInt(p.sz);
        buf.writeVarInt(p.blocks.size());
        for (Map.Entry<BlockPos, BlockState> e : p.blocks.entrySet()) {
            buf.writeVarInt(e.getKey().getX()); buf.writeVarInt(e.getKey().getY()); buf.writeVarInt(e.getKey().getZ());
            buf.writeVarInt(Block.getId(e.getValue()));
        }
    }

    private static ShipSyncPayload read(RegistryFriendlyByteBuf buf) {
        int id = buf.readVarInt();
        double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
        int sx = buf.readVarInt(), sy = buf.readVarInt(), sz = buf.readVarInt();
        int n = buf.readVarInt();
        Map<BlockPos, BlockState> map = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            BlockPos p = new BlockPos(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
            map.put(p, Block.stateById(buf.readVarInt()));
        }
        return new ShipSyncPayload(id, x, y, z, sx, sy, sz, map);
    }

    /** Выполняется на клиенте */
    public static void handle(ShipSyncPayload p, Player player) {
        if (player.level().getEntity(p.id) instanceof ShipEntity ship) {
            ship.applySync(p.x, p.y, p.z, p.sx, p.sy, p.sz, p.blocks);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}