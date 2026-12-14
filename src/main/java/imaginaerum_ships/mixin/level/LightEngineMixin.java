package imaginaerum_ships.mixin.level;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotLight;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.lighting.SkyLightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Все запросы света (Level.getRawBrightness, getMaxLocalRawBrightness,
 * getBrightness, canSeeSky) приходят в LightEngine.getLightValue.
 * Для позиций внутри региона plot'ов отвечаем светом корабля.
 *
 * Работает и на сервере (рост растений), и на клиенте.
 */
@Mixin(LightEngine.class)
public abstract class LightEngineMixin {

    @Shadow
    @Final
    protected LightChunkGetter chunkSource;

    @Inject(method = "getLightValue(Lnet/minecraft/core/BlockPos;)I",
            at = @At("HEAD"), cancellable = true)
    private void imaginaerum$shipPlotLight(BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        // Быстрая проверка: почти все запросы идут в обычный мир.
        if (!ShipPlotManager.inRegion(pos.getX() >> 4, pos.getZ() >> 4)) return;

        if (!(this.chunkSource.getLevel() instanceof Level level)) return;

        LightLayer layer = (Object) this instanceof SkyLightEngine ? LightLayer.SKY : LightLayer.BLOCK;

        int value = ShipPlotLight.get(level, layer, pos);
        if (value >= 0) cir.setReturnValue(value);
    }
}