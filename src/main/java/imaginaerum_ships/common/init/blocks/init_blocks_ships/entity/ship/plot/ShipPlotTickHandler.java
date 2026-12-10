package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Вручную тикает плот-чанки кораблей, потому что они не зарегистрированы
 * в ChunkMap и ServerLevel их игнорирует.
 *
 * randomTick: рост растений, таяние льда и т.п.
 * blockTicks: запланированные тики редстоуна (повторители, наблюдатели, etc.)
 */
@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public final class ShipPlotTickHandler {

    private ShipPlotTickHandler() {}

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        // Получаем менеджер плотов для этого уровня
        ShipPlotManager manager = ShipPlotManager.get(level);
        int randomTickSpeed = level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);

        for (ShipPlot plot : manager.getAllPlots()) {
            for (ShipPlotChunk chunk : plot.getAllChunks()) {

                // 2. Случайные тики (растения)
                if (randomTickSpeed > 0) {
                    tickRandomBlocks(level, chunk, randomTickSpeed);
                }
            }
        }
    }

    /**
     * Копия логики ServerLevel.tickChunk для случайных тиков.
     * ServerLevel.tickChunk приватный и работает только с чанками из tickingChunks,
     * поэтому для плотов вызываем напрямую.
     */
    private static void tickRandomBlocks(ServerLevel level, ShipPlotChunk chunk, int randomTickSpeed) {
        LevelChunkSection[] sections = chunk.getSections();
        int minSection = level.getMinSection();

        for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
            LevelChunkSection section = sections[sectionIndex];
            if (!section.isRandomlyTickingBlocks()) continue;

            int offsetX = chunk.getPos().getMinBlockX();
            int offsetZ = chunk.getPos().getMinBlockZ();
            int offsetY = (sectionIndex + minSection) << 4;

            for (int i = 0; i < randomTickSpeed; i++) {
                // Тот же алгоритм выбора позиции, что и в ваниле
                int x = level.random.nextInt(16);
                int y = level.random.nextInt(16);
                int z = level.random.nextInt(16);

                BlockPos pos = new BlockPos(offsetX + x, offsetY + y, offsetZ + z);
                BlockState state = chunk.getBlockState(pos);

                if (state.isRandomlyTicking()) {
                    state.randomTick(level, pos, level.random);
                }
            }
        }
    }
}