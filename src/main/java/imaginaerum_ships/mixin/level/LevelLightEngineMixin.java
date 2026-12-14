package imaginaerum_ships.mixin.level;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotLight;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Level.getRawBrightness / getMaxLocalRawBrightness (их зовут пшеница, картошка,
 * саженцы) заканчиваются здесь. Для позиций в регионе plot'ов отвечаем светом корабля.
 */
@Mixin(LevelLightEngine.class)
public abstract class LevelLightEngineMixin {

    @Shadow
    @Final
    protected LevelHeightAccessor levelHeightAccessor;

    @Unique private static boolean imaginaerum$alive;
    @Unique private static boolean imaginaerum$plotHit;

    @Inject(method = "getRawBrightness(Lnet/minecraft/core/BlockPos;I)I",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void imaginaerum$shipRawBrightness(BlockPos pos, int amount,
                                               CallbackInfoReturnable<Integer> cir) {
        if (!imaginaerum$alive) {
            imaginaerum$alive = true;
            System.out.println("[ShipLight] LevelLightEngine hook is ALIVE");
        }

        if (!ShipPlotManager.inRegion(pos.getX() >> 4, pos.getZ() >> 4)) return;
        if (!(this.levelHeightAccessor instanceof Level level)) return;

        int sky = ShipPlotLight.get(level, LightLayer.SKY, pos);
        if (sky < 0) return;

        int block = ShipPlotLight.get(level, LightLayer.BLOCK, pos);
        int result = Math.max(block, sky - amount);

        if (!imaginaerum$plotHit) {
            imaginaerum$plotHit = true;
            System.out.println("[ShipLight] first plot query " + pos + " sky=" + sky
                    + " block=" + block + " amount=" + amount + " -> " + result);
        }

        cir.setReturnValue(result);
    }
}