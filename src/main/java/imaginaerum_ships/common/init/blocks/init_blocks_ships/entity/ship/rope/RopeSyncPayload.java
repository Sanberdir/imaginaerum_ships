
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record RopeSyncPayload(List<Link> links)
        implements CustomPacketPayload {

    public static final Type<RopeSyncPayload> TYPE =
            new Type<>(
                    ResourceLocation.fromNamespaceAndPath(
                            ImaginaerumShips.MOD_ID,
                            "rope_sync"
                    )
            );

    public static final StreamCodec<FriendlyByteBuf, RopeSyncPayload> STREAM_CODEC =
            StreamCodec.of(
                    RopeSyncPayload::write,
                    RopeSyncPayload::read
            );

    public RopeSyncPayload {
        links = List.copyOf(links);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(
            FriendlyByteBuf buf,
            RopeSyncPayload payload
    ) {
        buf.writeVarInt(payload.links.size());

        for (Link link : payload.links) {
            writeEndpoint(buf, link.first());
            writeEndpoint(buf, link.second());
            buf.writeFloat(link.slack());
        }
    }

    private static RopeSyncPayload read(FriendlyByteBuf buf) {
        int count = buf.readVarInt();

        if (count < 0 || count > 16384) {
            throw new IllegalArgumentException(
                    "Invalid rope count: " + count
            );
        }

        List<Link> links = new ArrayList<>(count);

        for (int i = 0; i < count; i++) {
            Endpoint first = readEndpoint(buf);
            Endpoint second = readEndpoint(buf);

            float slack = buf.readFloat();

            links.add(new Link(first, second, slack));
        }

        return new RopeSyncPayload(links);
    }

    private static void writeEndpoint(
            FriendlyByteBuf buf,
            Endpoint endpoint
    ) {
        buf.writeBlockPos(endpoint.storagePos());

        buf.writeBoolean(endpoint.shipUuid() != null);

        if (endpoint.shipUuid() != null) {
            buf.writeUUID(endpoint.shipUuid());
        }

        buf.writeBlockPos(endpoint.localPos());
        buf.writeBoolean(endpoint.pulleyId() != null);

        if (endpoint.pulleyId() != null) {
            buf.writeUUID(endpoint.pulleyId());
        }
    }

    private static Endpoint readEndpoint(FriendlyByteBuf buf) {
        BlockPos storagePos = buf.readBlockPos();

        UUID shipUuid = buf.readBoolean()
                ? buf.readUUID()
                : null;

        BlockPos localPos = buf.readBlockPos();
        UUID pulleyId = buf.readBoolean()
                ? buf.readUUID()
                : null;

        return new Endpoint(
                storagePos,
                shipUuid,
                localPos,
                pulleyId
        );
    }

    public record Link(
            Endpoint first,
            Endpoint second,
            float slack
    ) {
        public Link {
            slack = Math.max(0.0f, Math.min(1.0f, slack));
        }

        public Link(Endpoint first, Endpoint second) {
            this(first, second, 0.0f);
        }

        // Совместимость с прежними местами создания Link.
        public Link(Endpoint first, Endpoint second, boolean slack) {
            this(first, second, slack ? 1.0f : 0.0f);
        }
    }

    public record Endpoint(
            BlockPos storagePos,
            @Nullable UUID shipUuid,
            BlockPos localPos,
            @Nullable UUID pulleyId
    ) {
        public Endpoint {
            storagePos = storagePos.immutable();
            localPos = localPos.immutable();
        }

        // Совместимость с существующими вызовами.
        public Endpoint(
                BlockPos storagePos,
                @Nullable UUID shipUuid,
                BlockPos localPos
        ) {
            this(storagePos, shipUuid, localPos, null);
        }

        public boolean isSuspendedPulley() {
            return pulleyId != null;
        }
    }
}
