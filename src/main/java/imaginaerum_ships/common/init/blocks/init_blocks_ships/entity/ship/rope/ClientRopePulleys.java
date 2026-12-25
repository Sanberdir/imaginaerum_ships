package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import java.util.List;

public final class ClientRopePulleys {

    private static volatile List<RopePulleySyncPayload.Attachment> attachments =
            List.of();

    private ClientRopePulleys() {}

    public static void set(
            List<RopePulleySyncPayload.Attachment> newAttachments
    ) {
        attachments = List.copyOf(newAttachments);
    }

    public static List<RopePulleySyncPayload.Attachment> get() {
        return attachments;
    }

    public static void clear() {
        attachments = List.of();
    }
}