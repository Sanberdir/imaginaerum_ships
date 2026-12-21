
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ClientRopeConnections {

    private static volatile List<RopeSyncPayload.Link> links = List.of();

    private static final long TRANSITION_DURATION = 350_000_000L;

    private static final float EPSILON = 0.00001f;

    private static final Map<LinkKey, SlackTransition> transitions =
            new HashMap<>();

    private ClientRopeConnections() {
    }

    // =========================================================
    // RECEIVE SERVER STATE
    // =========================================================

    public static synchronized void set(
            List<RopeSyncPayload.Link> newLinks
    ) {
        long now = System.nanoTime();

        List<RopeSyncPayload.Link> updatedLinks =
                List.copyOf(newLinks);

        Map<LinkKey, SlackTransition> updatedTransitions =
                new HashMap<>();

        for (RopeSyncPayload.Link link : updatedLinks) {

            LinkKey key = createKey(link);
            float target = clamp(link.slack());

            SlackTransition previous = transitions.get(key);

            SlackTransition next;

            if (previous == null) {

                next = new SlackTransition(
                        target,
                        target,
                        now
                );

            } else if (Math.abs(previous.to - target) < EPSILON) {

                next = previous;

            } else {

                float current = previous.valueAt(now);

                next = new SlackTransition(
                        current,
                        target,
                        now
                );
            }

            updatedTransitions.put(key, next);
        }

        transitions.clear();
        transitions.putAll(updatedTransitions);

        links = updatedLinks;
    }

    // =========================================================
    // RENDER SLACK
    // =========================================================

    public static synchronized float getRenderSlack(
            RopeSyncPayload.Link link
    ) {
        SlackTransition transition =
                transitions.get(createKey(link));

        if (transition == null) {
            return clamp(link.slack());
        }

        return transition.valueAt(System.nanoTime());
    }

    // =========================================================
    // LINKS
    // =========================================================

    public static List<RopeSyncPayload.Link> getLinks() {
        return links;
    }

    public static synchronized void clear() {
        links = List.of();
        transitions.clear();
    }

    // =========================================================
    // LINK IDENTITY
    // =========================================================

    private static LinkKey createKey(
            RopeSyncPayload.Link link
    ) {
        String first = endpointKey(link.first());
        String second = endpointKey(link.second());

        if (first.compareTo(second) > 0) {
            String temp = first;
            first = second;
            second = temp;
        }

        return new LinkKey(first, second);
    }

    private static String endpointKey(
            RopeSyncPayload.Endpoint endpoint
    ) {
        var storage = endpoint.storagePos();
        var local = endpoint.localPos();

        String ship = endpoint.shipUuid() == null
                ? "world"
                : endpoint.shipUuid().toString();

        return ship
                + "/" + storage.getX()
                + "," + storage.getY()
                + "," + storage.getZ()
                + "/" + local.getX()
                + "," + local.getY()
                + "," + local.getZ();
    }

    private static float clamp(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    // =========================================================
    // TRANSITION
    // =========================================================

    private record LinkKey(
            String first,
            String second
    ) {
    }

    private static final class SlackTransition {

        private final float from;
        private final float to;
        private final long startedAt;

        private SlackTransition(
                float from,
                float to,
                long startedAt
        ) {
            this.from = from;
            this.to = to;
            this.startedAt = startedAt;
        }

        private float valueAt(long now) {

            float progress = (float) (
                    (double) (now - startedAt)
                            / TRANSITION_DURATION
            );

            progress = Math.max(
                    0.0f,
                    Math.min(1.0f, progress)
            );

            progress = progress * progress
                    * (3.0f - 2.0f * progress);

            return from + (to - from) * progress;
        }
    }
}
