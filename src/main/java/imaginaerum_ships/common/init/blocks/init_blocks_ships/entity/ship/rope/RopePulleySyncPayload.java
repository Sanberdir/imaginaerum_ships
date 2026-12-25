package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record RopePulleySyncPayload(
        List<Attachment> attachments
) implements CustomPacketPayload {

    public static final Type<RopePulleySyncPayload> TYPE =
            new Type<>(
                    ResourceLocation.fromNamespaceAndPath(
                            ImaginaerumShips.MOD_ID,
                            "rope_pulley_sync"
                    )
            );

    public static final StreamCodec<FriendlyByteBuf, RopePulleySyncPayload> STREAM_CODEC =
            StreamCodec.of(
                    RopePulleySyncPayload::write,
                    RopePulleySyncPayload::read
            );

    public RopePulleySyncPayload {
        attachments = List.copyOf(attachments);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(
            FriendlyByteBuf buf,
            RopePulleySyncPayload payload
    ) {
        buf.writeVarInt(payload.attachments().size());

        for (Attachment attachment : payload.attachments()) {
            buf.writeUUID(attachment.id());

            writeEndpoint(buf, attachment.first());
            writeEndpoint(buf, attachment.second());

            buf.writeFloat(attachment.parameter());
        }
    }

    private static RopePulleySyncPayload read(FriendlyByteBuf buf) {
        int count = buf.readVarInt();

        if (count < 0 || count > 16384) {
            throw new IllegalArgumentException(
                    "Invalid pulley attachment count: " + count
            );
        }

        List<Attachment> attachments = new ArrayList<>(count);

        for (int i = 0; i < count; i++) {
            UUID id = buf.readUUID();

            RopeSyncPayload.Endpoint first = readEndpoint(buf);
            RopeSyncPayload.Endpoint second = readEndpoint(buf);

            float parameter = buf.readFloat();

            attachments.add(
                    new Attachment(
                            id,
                            first,
                            second,
                            parameter
                    )
            );
        }

        return new RopePulleySyncPayload(attachments);
    }

    private static void writeEndpoint(
            FriendlyByteBuf buf,
            RopeSyncPayload.Endpoint endpoint
    ) {
        buf.writeBlockPos(endpoint.storagePos());

        buf.writeBoolean(endpoint.shipUuid() != null);

        if (endpoint.shipUuid() != null) {
            buf.writeUUID(endpoint.shipUuid());
        }

        buf.writeBlockPos(endpoint.localPos());
    }

    private static RopeSyncPayload.Endpoint readEndpoint(
            FriendlyByteBuf buf
    ) {
        BlockPos storagePos = buf.readBlockPos();

        UUID shipUuid = buf.readBoolean()
                ? buf.readUUID()
                : null;

        BlockPos localPos = buf.readBlockPos();

        return new RopeSyncPayload.Endpoint(
                storagePos,
                shipUuid,
                localPos
        );
    }

    public record Attachment(
            UUID id,
            RopeSyncPayload.Endpoint first,
            RopeSyncPayload.Endpoint second,
            float parameter
    ) {
        public Attachment {
            parameter = Float.isFinite(parameter)
                    ? Math.max(0.01f, Math.min(0.99f, parameter))
                    : 0.5f;
        }
    }
}