package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * EntityGetter, который учитывает сущности как в обычном мире,
 * так и в физических координатах кораблей.
 *
 * Принцип работы аналогичен Sable SubLevelInclusiveLevelEntityGetter.
 */
public final class ShipInclusiveLevelEntityGetter<T extends EntityAccess>
        implements LevelEntityGetter<T> {

    private static final double MAX_QUERY_SIZE = 100_000.0;
    private static final double SHIP_BOUNDS_PADDING = 2.0;

    private final Level level;
    private final LevelEntityGetter<T> delegate;

    public ShipInclusiveLevelEntityGetter(
            Level level,
            LevelEntityGetter<T> delegate
    ) {
        this.level = level;
        this.delegate = delegate;
    }

    // ------------------------------------------------------------
    // Обычные методы — без изменений
    // ------------------------------------------------------------

    @Override
    @Nullable
    public T get(int id) {
        return delegate.get(id);
    }

    @Override
    @Nullable
    public T get(UUID uuid) {
        return delegate.get(uuid);
    }

    @Override
    public Iterable<T> getAll() {
        return delegate.getAll();
    }

    @Override
    public <U extends T> void get(
            EntityTypeTest<T, U> typeTest,
            AbortableIterationConsumer<U> consumer
    ) {
        delegate.get(typeTest, consumer);
    }

    // ------------------------------------------------------------
    // Поиск всех сущностей по AABB
    // ------------------------------------------------------------

    @Override
    public void get(AABB bounds, Consumer<T> consumer) {
        Set<T> seen = Collections.newSetFromMap(new IdentityHashMap<>());

        Consumer<T> uniqueConsumer = entity -> {
            if (seen.add(entity)) {
                consumer.accept(entity);
            }
        };

        // 1. Обычный поиск в исходных координатах.
        delegate.get(bounds, uniqueConsumer);

        // 2. Дополнительные области поиска на кораблях.
        for (AABB additionalBounds : getAdditionalSearchBounds(bounds)) {
            delegate.get(additionalBounds, uniqueConsumer);
        }
    }

    // ------------------------------------------------------------
    // Типизированный поиск — используется, в частности,
    // getEntitiesOfClass(ItemEntity.class, ...)
    // ------------------------------------------------------------

    @Override
    public <U extends T> void get(
            EntityTypeTest<T, U> typeTest,
            AABB bounds,
            AbortableIterationConsumer<U> consumer
    ) {
        Set<U> seen = Collections.newSetFromMap(new IdentityHashMap<>());

        UniqueAbortableConsumer<U> uniqueConsumer =
                new UniqueAbortableConsumer<>(consumer, seen);

        // 1. Обычный поиск.
        delegate.get(typeTest, bounds, uniqueConsumer);

        if (uniqueConsumer.isAborted()) return;

        // 2. Поиск с преобразованием координат.
        for (AABB additionalBounds : getAdditionalSearchBounds(bounds)) {
            delegate.get(typeTest, additionalBounds, uniqueConsumer);

            if (uniqueConsumer.isAborted()) return;
        }
    }

    // ------------------------------------------------------------
    // Формирование дополнительных областей поиска
    // ------------------------------------------------------------

    private Iterable<AABB> getAdditionalSearchBounds(AABB originalBounds) {
        if (isTooLarge(originalBounds)) {
            return Collections.emptyList();
        }

        java.util.ArrayList<AABB> result = new java.util.ArrayList<>();

        AABB worldBounds = originalBounds;

        // Определяем, находится ли исходный запрос в plot.
        Vec3 center = originalBounds.getCenter();

        ShipPlot sourcePlot = ShipPlotManager.findPlot(
                level,
                center.x,
                center.z
        );

        if (sourcePlot != null) {
            ShipEntity ship = sourcePlot.getShip();

            if (!ship.isRemoved()) {
                // Plot -> World.
                worldBounds = transformAabb(
                        originalBounds,
                        ship::plotToWorld
                );

                result.add(worldBounds);
            }
        }

        // Ищем другие корабли, пересекающиеся с мировой областью.
        for (ShipPlot otherPlot : ShipPlotManager.get(level).getAllPlots()) {
            if (otherPlot == sourcePlot) continue;

            ShipEntity otherShip = otherPlot.getShip();

            if (otherShip.isRemoved()) continue;

            AABB shipBounds = otherShip.getWorldShipBounds()
                    .inflate(SHIP_BOUNDS_PADDING);

            if (!shipBounds.intersects(worldBounds)) continue;

            // World -> Plot другого корабля.
            AABB localBounds = transformAabb(
                    worldBounds,
                    otherShip::worldToPlot
            );

            result.add(localBounds);
        }

        return result;
    }

    // ------------------------------------------------------------
    // Преобразование AABB с учётом поворота корабля
    // ------------------------------------------------------------

    private static AABB transformAabb(
            AABB source,
            Function<Vec3, Vec3> transform
    ) {
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;

        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;

        // Проверяем все восемь углов исходного AABB.
        for (int x = 0; x <= 1; x++) {
            for (int y = 0; y <= 1; y++) {
                for (int z = 0; z <= 1; z++) {

                    Vec3 corner = new Vec3(
                            x == 0 ? source.minX : source.maxX,
                            y == 0 ? source.minY : source.maxY,
                            z == 0 ? source.minZ : source.maxZ
                    );

                    Vec3 transformed = transform.apply(corner);

                    minX = Math.min(minX, transformed.x);
                    minY = Math.min(minY, transformed.y);
                    minZ = Math.min(minZ, transformed.z);

                    maxX = Math.max(maxX, transformed.x);
                    maxY = Math.max(maxY, transformed.y);
                    maxZ = Math.max(maxZ, transformed.z);
                }
            }
        }

        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static boolean isTooLarge(AABB bounds) {
        return Math.max(
                bounds.getXsize(),
                Math.max(bounds.getYsize(), bounds.getZsize())
        ) > MAX_QUERY_SIZE;
    }

    // ------------------------------------------------------------
    // Обёртка с устранением повторов и поддержкой ABORT
    // ------------------------------------------------------------

    private static final class UniqueAbortableConsumer<U>
            implements AbortableIterationConsumer<U> {

        private final AbortableIterationConsumer<U> delegate;
        private final Set<U> seen;

        private boolean aborted;

        private UniqueAbortableConsumer(
                AbortableIterationConsumer<U> delegate,
                Set<U> seen
        ) {
            this.delegate = delegate;
            this.seen = seen;
        }

        @Override
        public Continuation accept(U entity) {
            if (!seen.add(entity)) {
                return Continuation.CONTINUE;
            }

            Continuation result = delegate.accept(entity);

            if (result.shouldAbort()) {
                aborted = true;
            }

            return result;
        }

        private boolean isAborted() {
            return aborted;
        }
    }
}