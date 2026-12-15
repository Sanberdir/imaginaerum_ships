package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Вручную тикает plot-чанки кораблей (ServerLevel их игнорирует).
 *
 * Культуры и саженцы растут БЕЗ проверки света: каждый случайный тик
 * двигает их на одну стадию (с шансом GROW_CHANCE). Трава распространяется
 * на соседнюю землю и превращается в землю, если сверху сплошной блок. Остальные блоки тикаются как в ваниле.
 */
@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public final class ShipPlotTickHandler {

    /** Шанс роста на каждый случайный тик растения: 1.0 = всегда, 0.25 = медленнее. */
    private static final float GROW_CHANCE = 1.0F;

    private ShipPlotTickHandler() {}

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {

        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        int randomTickSpeed = level.getGameRules()
                .getInt(GameRules.RULE_RANDOMTICKING);

        if (randomTickSpeed <= 0) {
            return;
        }

        ShipPlotManager manager = ShipPlotManager.get(level);

        for (ShipPlot plot : manager.getAllPlots()) {

            // Не допускаем повторной обработки plot за один игровой тик.
            if (!plot.beginTick()) {
                continue;
            }

            for (ShipPlotChunk chunk : plot.getAllChunks()) {

                // Только random ticks.
                // BlockEntity здесь НЕ обновляем!
                tickRandomBlocks(
                        level,
                        plot,
                        chunk,
                        randomTickSpeed
                );
            }
        }
    }

    private static void tickRandomBlocks(ServerLevel level, ShipPlot plot, ShipPlotChunk chunk, int randomTickSpeed) {
        LevelChunkSection[] sections = chunk.getSections();
        int minSection = level.getMinSection();

        for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
            LevelChunkSection section = sections[sectionIndex];
            if (!section.isRandomlyTickingBlocks()) continue;

            int offsetX = chunk.getPos().getMinBlockX();
            int offsetZ = chunk.getPos().getMinBlockZ();
            int offsetY = (sectionIndex + minSection) << 4;

            for (int i = 0; i < randomTickSpeed; i++) {
                int x = level.random.nextInt(16);
                int y = level.random.nextInt(16);
                int z = level.random.nextInt(16);

                BlockPos pos = new BlockPos(offsetX + x, offsetY + y, offsetZ + z);
                BlockState state = chunk.getBlockState(pos);

                if (!state.isRandomlyTicking()) continue;

                if (growPlant(level, plot, pos, state)) continue;

                state.randomTick(level, pos, level.random);
            }
        }
    }

    /** @return true, если блок — растение и обработан здесь (ванильный randomTick не нужен). */
    private static boolean growPlant(ServerLevel level, ShipPlot plot, BlockPos pos, BlockState state) {
        // Пшеница, морковь, картофель, свёкла.
        if (state.getBlock() instanceof CropBlock crop) {
            if (!crop.isMaxAge(state) && level.random.nextFloat() < GROW_CHANCE) {
                level.setBlock(pos, crop.getStateForAge(crop.getAge(state) + 1), 2);
            }
            return true;
        }

        // Саженцы: сначала стадия, потом дерево.
        if (state.getBlock() instanceof SaplingBlock sapling) {
            if (level.random.nextFloat() < GROW_CHANCE) {
                // Чанки вокруг должны существовать, иначе крона дерева обрежется.
                for (int dx = -8; dx <= 8; dx += 8) {
                    for (int dz = -8; dz <= 8; dz += 8) {
                        plot.ensureChunksAround(pos.offset(dx, 0, dz));
                    }
                }
                sapling.advanceTree(level, pos, state, level.random);
            }
            return true;
        }

        // Трава: зарастает соседняя земля.
        if (state.getBlock() instanceof GrassBlock grass) {
            if (isCovered(level, pos)) {
                // Сверху сплошной блок или вода: трава умирает, как в ваниле.
                level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 3);
            } else {
                spreadGrass(level, pos, grass);
            }
            return true;
        }

        return false;
    }

    /**
     * Накрыт ли блок травы/земли сверху: непрозрачный блок или полная вода.
     * Растения, заборы, плиты, ковры и слой снега траву не убивают (как в ваниле).
     */
    private static boolean isCovered(ServerLevel level, BlockPos pos) {
        BlockPos above = pos.above();
        BlockState aboveState = level.getBlockState(above);

        if (aboveState.is(Blocks.SNOW) && aboveState.getValue(SnowLayerBlock.LAYERS) == 1) return false;
        if (aboveState.getFluidState().getAmount() == 8) return true;

        return aboveState.getLightBlock(level, above) >= 15;
    }

    /**
     * Как в ваниле (4 попытки, область 3x5x3), но без проверки света.
     * Земля не зарастает, если над ней сплошной блок или вода.
     */
    private static void spreadGrass(ServerLevel level, BlockPos pos, GrassBlock grass) {
        for (int i = 0; i < 4; i++) {
            BlockPos target = pos.offset(
                    level.random.nextInt(3) - 1,
                    level.random.nextInt(5) - 3,
                    level.random.nextInt(3) - 1);

            if (!level.getBlockState(target).is(Blocks.DIRT)) continue;

            if (isCovered(level, target)) continue;
            if (level.getFluidState(target.above()).is(FluidTags.WATER)) continue;

            level.setBlock(target,
                    grass.defaultBlockState().setValue(SnowyDirtBlock.SNOWY,
                            level.getBlockState(target.above()).is(Blocks.SNOW)),
                    3);
        }
    }
}