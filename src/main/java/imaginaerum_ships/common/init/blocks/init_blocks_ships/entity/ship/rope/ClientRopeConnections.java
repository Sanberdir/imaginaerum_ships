package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import java.util.List;

public final class ClientRopeConnections {

    private static volatile List<RopeSyncPayload.Link> links =
            List.of();

    private ClientRopeConnections() {}

    public static void set(List<RopeSyncPayload.Link> newLinks) {
        links = List.copyOf(newLinks);


    }

    public static List<RopeSyncPayload.Link> getLinks() {
        return links;
    }

    public static void clear() {
        links = List.of();
    }
}