package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipRegistry;
import imaginaerum_ships.mixin.ExplosionAccessor;

import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Взрывы кораблей:
 * - разрушение блоков происходит в plot;
 * - выпавшие предметы сразу появляются в мировых координатах корабля;
 * - сам ShipEntity не получает импульс взрыва.
 */
public final class ShipExplosions {

    private static final boolean DEBUG = true;

    private static boolean handling;

    private ShipExplosions() {}

    private static void log(String message) {
        if (DEBUG) {
            System.out.println("[ships] explosion: " + message);
        }
    }

    private static String fmt(Vec3 v) {
        return String.format("(%.2f, %.2f, %.2f)", v.x, v.y, v.z);
    }

    // ------------------------------------------------------------
    // Начало взрыва
    // ------------------------------------------------------------

    @SubscribeEvent
    public static void onStart(ExplosionEvent.Start event) {
        if (handling) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        Explosion explosion = event.getExplosion();
        ExplosionAccessor acc = (ExplosionAccessor) explosion;

        Vec3 center = new Vec3(
                acc.ships$getX(),
                acc.ships$getY(),
                acc.ships$getZ()
        );

        float radius = acc.ships$getRadius();

        handling = true;

        try {
            ShipPlot owner = ShipPlotManager.findPlot(
                    level,
                    center.x,
                    center.z
            );

            if (owner != null) {
                explodeInWorldFromPlot(
                        level,
                        explosion,
                        owner,
                        center,
                        radius
                );
            } else {
                explodeInPlotsFromWorld(
                        level,
                        explosion,
                        center,
                        radius
                );
            }
        } finally {
            handling = false;
        }
    }

    // ------------------------------------------------------------
    // Взрыв произошёл в обычном мире.
    // Повторяем разрушение блоков в plot корабля.
    // ------------------------------------------------------------

    private static void explodeInPlotsFromWorld(
            ServerLevel level,
            Explosion explosion,
            Vec3 worldCenter,
            float radius
    ) {
        if (!explosion.interactsWithBlocks()) return;

        AABB area = new AABB(worldCenter, worldCenter)
                .inflate(radius * 2.0 + 2.0);

        for (ShipEntity ship : ShipRegistry.intersecting(level, area)) {
            ShipPlot plot = ship.getPlot();

            if (ship.isRemoved() || plot == null) continue;

            Vec3 plotCenter = ship.worldToPlot(worldCenter);

            boolean inside = plot.containsPlotPos(
                    BlockPos.containing(plotCenter)
            );

            log("мир " + fmt(worldCenter)
                    + " r=" + radius
                    + " -> plot " + fmt(plotCenter)
                    + " ship id=" + ship.getId()
                    + " inside=" + inside);

            if (!inside) continue;

            detonateInPlot(
                    level,
                    ship,
                    explosion,
                    plotCenter
            );
        }
    }

    // ------------------------------------------------------------
    // Взрыв произошёл внутри plot.
    // Создаём обычный мировой взрыв без разрушения блоков мира.
    // ------------------------------------------------------------

    private static void explodeInWorldFromPlot(
            ServerLevel level,
            Explosion explosion,
            ShipPlot owner,
            Vec3 plotCenter,
            float radius
    ) {
        ShipEntity ship = owner.getShip();

        if (ship == null || ship.isRemoved()) return;

        Vec3 worldCenter = ship.plotToWorld(plotCenter);

        ExplosionAccessor acc = (ExplosionAccessor) explosion;

        log("plot " + fmt(plotCenter)
                + " r=" + radius
                + " -> мир " + fmt(worldCenter)
                + " ship id=" + ship.getId());

        level.explode(
                explosion.getDirectSourceEntity(),
                Explosion.getDefaultDamageSource(
                        level,
                        explosion.getDirectSourceEntity()
                ),
                acc.ships$getDamageCalculator(),
                worldCenter.x,
                worldCenter.y,
                worldCenter.z,
                radius,
                false,
                Level.ExplosionInteraction.NONE
        );
    }

    // ------------------------------------------------------------
    // Разрушение блоков и выпадение предметов
    // ------------------------------------------------------------

    private static void detonateInPlot(
            ServerLevel level,
            ShipEntity ship,
            Explosion source,
            Vec3 plotCenter
    ) {
        ExplosionAccessor acc = (ExplosionAccessor) source;

        Explosion copy = new Explosion(
                level,
                source.getDirectSourceEntity(),
                Explosion.getDefaultDamageSource(
                        level,
                        source.getDirectSourceEntity()
                ),
                acc.ships$getDamageCalculator(),
                plotCenter.x,
                plotCenter.y,
                plotCenter.z,
                acc.ships$getRadius(),
                acc.ships$isFire(),
                acc.ships$getBlockInteraction(),
                acc.ships$getSmallParticles(),
                acc.ships$getLargeParticles(),
                acc.ships$getSound()
        );

        // Рассчитываем поражённые блоки и воздействие взрыва.
        copy.explode();

        log("detonateInPlot: center=" + fmt(plotCenter)
                + " r=" + acc.ships$getRadius()
                + " toBlow=" + copy.getToBlow().size()
                + " interacts=" + copy.interactsWithBlocks()
                + " blockInteraction=" + acc.ships$getBlockInteraction());

        if (!copy.interactsWithBlocks()) {
            copy.finalizeExplosion(true);
            return;
        }

        // Сохраняем список, поскольку дальше очищаем toBlow,
        // чтобы finalizeExplosion не обработал блоки повторно.
        List<BlockPos> affectedBlocks = new ArrayList<>(
                copy.getToBlow()
        );

        // Ваниль перемешивает блоки перед обработкой.
        Util.shuffle(affectedBlocks, level.random);

        int processedBlocks = 0;
        int removedBlocks = 0;
        int spawnedDropStacks = 0;

        for (BlockPos originalPos : affectedBlocks) {
            BlockPos pos = originalPos.immutable();

            BlockState state = level.getBlockState(pos);

            if (state.isAir()) continue;

            processedBlocks++;

            /*
             * Важно:
             * onExplosionHit выполняет штатную обработку блока
             * при взрыве, включая его специальное поведение
             * и формирование дропа.
             *
             * Но сам дроп мы создаём не в plot-координатах,
             * а сразу в мировых координатах корабля.
             */
            int[] blockDrops = {0};

            state.onExplosionHit(
                    level,
                    pos,
                    copy,
                    (stack, dropPos) -> {
                        if (stack.isEmpty()) return;

                        spawnShipDrop(
                                level,
                                ship,
                                dropPos,
                                stack
                        );

                        blockDrops[0]++;
                    }
            );

            spawnedDropStacks += blockDrops[0];

            /*
             * Страховка:
             * если обработчик конкретного блока не удалил его,
             * удаляем блок самостоятельно.
             *
             * Если блок уже был заменён специальной логикой
             * взрыва, не вмешиваемся.
             */
            if (level.getBlockState(pos) == state) {
                level.setBlock(
                        pos,
                        Blocks.AIR.defaultBlockState(),
                        3
                );
            }

            if (level.getBlockState(pos).isAir()) {
                removedBlocks++;
            }
        }

        log("detonateInPlot: processed=" + processedBlocks
                + " removed=" + removedBlocks
                + " drops=" + spawnedDropStacks);

        /*
         * Блоки уже обработаны вручную.
         * Очищаем список, чтобы finalizeExplosion
         * не обработал их второй раз и не продублировал дроп.
         *
         * Звук и частицы взрыва при этом остаются.
         */
        copy.clearToBlow();
        copy.finalizeExplosion(true);
    }

    // ------------------------------------------------------------
    // Создание предмета в мировых координатах
    // ------------------------------------------------------------

    private static void spawnShipDrop(
            ServerLevel level,
            ShipEntity ship,
            BlockPos plotPos,
            ItemStack stack
    ) {
        if (stack.isEmpty()) return;

        // Позиция в координатах plot — БЕЗ plotToWorld!
        Vec3 plotPosition = Vec3.atCenterOf(plotPos)
                .add(0.0, 0.8, 0.0);

        ItemEntity item = new ItemEntity(
                level,
                plotPosition.x,
                plotPosition.y,
                plotPosition.z,
                stack.copy()
        );

        // Скорость тоже в локальных координатах plot.
        Vec3 localVelocity = new Vec3(
                level.random.nextGaussian() * 0.05,
                0.15,
                level.random.nextGaussian() * 0.05
        );
        item.setDeltaMovement(localVelocity);

        // Задержка подбора до «выталкивания» и после него.
        item.setDefaultPickUpDelay();

        // addFreshEntity вызовет ServerLevelEntityKickMixin,
        // который переведёт позицию и скорость в мир.
        level.addFreshEntity(item);

        log("spawnShipDrop (pre-kick): plot=" + plotPos
                + " stack=" + stack
                + " added=" + item.isAddedToLevel());
    }

    // ------------------------------------------------------------
    // Не наносим урон самому кораблю
    // ------------------------------------------------------------

    @SubscribeEvent
    public static void onDetonate(ExplosionEvent.Detonate event) {
        boolean removed = event.getAffectedEntities().removeIf(
                entity -> entity instanceof ShipEntity
        );

        if (removed) {
            log("ShipEntity исключён из списка пострадавших");
        }
    }
}