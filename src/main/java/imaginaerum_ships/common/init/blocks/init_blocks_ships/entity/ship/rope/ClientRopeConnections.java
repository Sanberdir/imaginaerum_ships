package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ClientRopeConnections {

    // Длительность визуального перехода.
    private static final long INTERPOLATION_NANOS =
            140_000_000L;

    private static volatile List<RopeSyncPayload.Link> links =
            List.of();

    private static final Map<LinkKey, SlackTransition> transitions =
            new HashMap<>();

    private ClientRopeConnections() {}

    /**
     * Получает актуальное состояние соединений от сервера.
     */
    public static synchronized void set(
            List<RopeSyncPayload.Link> newLinks
    ) {
        long now = System.nanoTime();

        Map<LinkKey, SlackTransition> updated =
                new HashMap<>();

        for (RopeSyncPayload.Link link : newLinks) {

            LinkKey key = new LinkKey(
                    link.first(),
                    link.second()
            );

            SlackTransition previous = transitions.get(key);

            if (previous == null) {

                // Новое соединение сразу получает серверное значение.
                updated.put(
                        key,
                        new SlackTransition(
                                link.slack(),
                                link.slack(),
                                now
                        )
                );

                continue;
            }

            // Сохраняем текущее отображаемое значение,
            // чтобы новое обновление не вызывало скачка.
            float current = previous.getValue(now);

            if (Math.abs(previous.target - link.slack()) > 0.0001f) {

                updated.put(
                        key,
                        new SlackTransition(
                                current,
                                link.slack(),
                                now
                        )
                );

            } else {

                updated.put(key, previous);
            }
        }

        transitions.clear();
        transitions.putAll(updated);

        links = List.copyOf(newLinks);

        System.out.println(
                "[SHIP ROPE CLIENT] Received links: "
                        + links.size()
        );
    }

    public static List<RopeSyncPayload.Link> getLinks() {
        return links;
    }

    /**
     * Возвращает плавно интерполируемое значение провисания.
     */
    public static synchronized float getRenderSlack(
            RopeSyncPayload.Link link
    ) {
        LinkKey key = new LinkKey(
                link.first(),
                link.second()
        );

        SlackTransition transition = transitions.get(key);

        if (transition == null) {
            return link.slack();
        }

        return transition.getValue(System.nanoTime());
    }

    public static synchronized void clear() {
        links = List.of();
        transitions.clear();
    }

    private record LinkKey(
            RopeSyncPayload.Endpoint first,
            RopeSyncPayload.Endpoint second
    ) {}

    private static final class SlackTransition {

        private final float start;
        private final float target;
        private final long startTime;

        private SlackTransition(
                float start,
                float target,
                long startTime
        ) {
            this.start = start;
            this.target = target;
            this.startTime = startTime;
        }

        private float getValue(long now) {

            float progress = Math.min(
                    1.0f,
                    Math.max(
                            0.0f,
                            (now - startTime)
                                    / (float) INTERPOLATION_NANOS
                    )
            );

            return start + (target - start) * progress;
        }
    }
}