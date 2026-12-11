package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererLightMixin {

    @Inject(
            method = "getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void ship$redirectLight(BlockAndTintGetter getter, BlockState state,
                                           BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (!(getter instanceof Level level) || !level.isClientSide) return;

        // Быстрый выход: обычный мир не в регионе plot'ов.
        if (!ShipPlotManager.inRegion(pos.getX() >> 4, pos.getZ() >> 4)) return;

        Vec3 world = ShipPlotManager.plotToWorld(
                level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        if (world == null) return;

        BlockPos worldPos = BlockPos.containing(world);
        cir.setReturnValue(LevelRenderer.getLightColor(level, level.getBlockState(worldPos), worldPos));
    }
}