package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.particle;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Частицы блоков корабля (только клиент).
 *
 * Блоки корабля лежат в чанках plot'а далеко от игрока, поэтому всё, что ваниль спавнит
 * «в позиции блока» (пламя факела, дым костра, осколки при ломании), появляется в координатах
 * plot'а и не видно. Здесь:
 *  - реестр клиентских кораблей и поиск корабля по точке в plot'е (его используют миксины);
 *  - перенос частицы из plot'а в мир: позиция через plotToWorld, скорость поворачивается на yaw;
 *  - аналоги ParticleEngine.destroy / crack для блока корабля;
 *  - аналог ClientLevel.animateTick: блоки сами спавнят свои частицы (факелы, костры, лава...).
 */
@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID, value = Dist.CLIENT)
public final class ShipParticles {

    /** Радиус вокруг игрока, в котором блоки корабля «живут» (ambient-частицы). */
    private static final double AMBIENT_RANGE = 24.0;
    /** Шанс вызвать animateTick у блока за тик (в ванили ~1.9% на блок в радиусе 16). */
    private static final float AMBIENT_CHANCE = 0.02F;

    private static final List<ShipEntity> SHIPS = new CopyOnWriteArrayList<>();

    private ShipParticles() {}

    // ---------------------------------------------------------------- реестр кораблей

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()
                && event.getEntity() instanceof ShipEntity ship
                && !SHIPS.contains(ship)) {
            SHIPS.add(ship);
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof ShipEntity ship) {
            SHIPS.remove(ship);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();

        if (mc.level == null) {
            SHIPS.clear();
            return;
        }
        if (mc.isPaused() || mc.player == null) return;

        // Страховка: при смене мира события выхода могут не прийти.
        SHIPS.removeIf(ship -> ship.isRemoved() || ship.level() != mc.level);

        for (ShipEntity ship : SHIPS) {
            tickAmbient(mc, ship);
        }
    }

    /** Корабль, в чьём plot'е лежит точка (X/Z), или null, если точка в обычном мире. */
    @Nullable
    public static ShipEntity findShip(double x, double z) {
        if (SHIPS.isEmpty()) return null;

        int chunkX = Mth.floor(x) >> 4;
        int chunkZ = Mth.floor(z) >> 4;

        for (ShipEntity ship : SHIPS) {
            ShipPlot plot = ship.getPlot();
            if (plot != null && plot.getChunk(chunkX, chunkZ) != null) return ship;
        }
        return null;
    }

    /** Вектор в координатах plot'а/корабля -> мир (только поворот, без сдвига). */
    public static Vec3 rotate(ShipEntity ship, double x, double y, double z) {
        double r = Math.toRadians(ship.getShipYaw());
        double c = Math.cos(r), s = Math.sin(r);
        return new Vec3(x * c - z * s, y, x * s + z * c);
    }

    // ---------------------------------------------------------------- ломание блока

    /** Осколки при разрушении блока (аналог ParticleEngine.destroy). local — локальные координаты корабля. */
    public static void spawnDestroy(ShipEntity ship, BlockPos local, BlockState state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || state.isAir()) return;

        BlockParticleOption option = new BlockParticleOption(ParticleTypes.BLOCK, state);
        VoxelShape shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);

        shape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> {
            double sx = Math.min(1.0, maxX - minX);
            double sy = Math.min(1.0, maxY - minY);
            double sz = Math.min(1.0, maxZ - minZ);

            int nx = Math.max(2, Mth.ceil(sx / 0.25));
            int ny = Math.max(2, Mth.ceil(sy / 0.25));
            int nz = Math.max(2, Mth.ceil(sz / 0.25));

            for (int ix = 0; ix < nx; ix++) {
                for (int iy = 0; iy < ny; iy++) {
                    for (int iz = 0; iz < nz; iz++) {
                        double fx = (ix + 0.5) / nx;
                        double fy = (iy + 0.5) / ny;
                        double fz = (iz + 0.5) / nz;

                        Vec3 pos = ship.localToWorld(new Vec3(
                                local.getX() + minX + fx * sx,
                                local.getY() + minY + fy * sy,
                                local.getZ() + minZ + fz * sz));
                        Vec3 vel = rotate(ship, fx - 0.5, fy - 0.5, fz - 0.5);

                        mc.particleEngine.createParticle(option, pos.x, pos.y, pos.z, vel.x, vel.y, vel.z);
                    }
                }
            }
        });
    }

    /** Крошки с грани блока, пока его бьют (аналог ParticleEngine.crack). */
    public static void spawnCrack(ShipEntity ship, BlockPos local, Direction side) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        BlockState state = ship.getShipBlockState(local);
        if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) return;

        VoxelShape shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (shape.isEmpty()) return;
        AABB b = shape.bounds();

        RandomSource random = level.random;
        double x = local.getX() + random.nextDouble() * (b.maxX - b.minX - 0.2) + 0.1 + b.minX;
        double y = local.getY() + random.nextDouble() * (b.maxY - b.minY - 0.2) + 0.1 + b.minY;
        double z = local.getZ() + random.nextDouble() * (b.maxZ - b.minZ - 0.2) + 0.1 + b.minZ;

        switch (side) {
            case DOWN -> y = local.getY() + b.minY - 0.1;
            case UP -> y = local.getY() + b.maxY + 0.1;
            case NORTH -> z = local.getZ() + b.minZ - 0.1;
            case SOUTH -> z = local.getZ() + b.maxZ + 0.1;
            case WEST -> x = local.getX() + b.minX - 0.1;
            case EAST -> x = local.getX() + b.maxX + 0.1;
        }

        Vec3 pos = ship.localToWorld(new Vec3(x, y, z));
        Particle particle = mc.particleEngine.createParticle(
                new BlockParticleOption(ParticleTypes.BLOCK, state), pos.x, pos.y, pos.z, 0.0, 0.0, 0.0);

        if (particle != null) particle.setPower(0.2F).scale(0.6F);
    }

    // ---------------------------------------------------------------- ambient (факелы, костры, лава...)

    /**
     * Аналог ClientLevel.animateTick: в plot'е его никто не вызывает, поэтому дёргаем сами.
     * Блок получает свою plot-позицию, а его level.addParticle(...) потом переносится в мир миксином.
     */
    private static void tickAmbient(Minecraft mc, ShipEntity ship) {
        ClientLevel level = mc.level;
        ShipPlot plot = ship.getPlot();
        if (level == null || plot == null) return;

        Vec3 eye = mc.player.position();
        if (!ship.getWorldShipBounds().inflate(AMBIENT_RANGE).contains(eye)) return;

        RandomSource random = level.random;
        BlockPos.MutableBlockPos plotPos = new BlockPos.MutableBlockPos();
        double rangeSqr = AMBIENT_RANGE * AMBIENT_RANGE;

        for (ShipEntity.ShipBlock block : ship.getBlocks()) {
            if (random.nextFloat() >= AMBIENT_CHANCE) continue;

            BlockPos local = block.pos();
            if (ship.localToWorld(Vec3.atCenterOf(local)).distanceToSqr(eye) > rangeSqr) continue;

            BlockState state = block.state();
            plotPos.set(local.getX() + plot.getOffsetX(), local.getY(), local.getZ() + plot.getOffsetZ());

            state.getBlock().animateTick(state, level, plotPos, random);

            FluidState fluid = state.getFluidState();
            if (!fluid.isEmpty()) fluid.animateTick(level, plotPos, random);
        }
    }
}