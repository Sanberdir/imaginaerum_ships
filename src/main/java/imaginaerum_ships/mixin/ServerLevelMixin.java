package imaginaerum_ships.mixin;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Звуки и события уровня (открытие двери, разрушение блока) для блоков в plot'е
 * проигрываются на краю мира, где никого нет. Переносим их в реальную позицию корабля.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Inject(
            method = "isPositionTickingWithEntitiesLoaded(J)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$allowShipPlotTicks(
            long chunkPos,
            CallbackInfoReturnable<Boolean> cir
    ) {
        int chunkX = ChunkPos.getX(chunkPos);
        int chunkZ = ChunkPos.getZ(chunkPos);

        if (ShipPlotManager.inRegion(chunkX, chunkZ)) {
            cir.setReturnValue(true);
        }
    }
    @Inject(
            method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$remapSound(
            Player player,
            double x, double y, double z,
            Holder<SoundEvent> sound,
            SoundSource source,
            float volume, float pitch, long seed,
            CallbackInfo ci
    ) {
        System.out.println("[SHIP SOUND] CALLED"
                + " pos=" + x + ", " + y + ", " + z
                + " sound=" + sound.unwrapKey()
                + " source=" + source);

        ServerLevel self = (ServerLevel) (Object) this;

        Vec3 world = ShipPlotManager.plotToWorld(self, x, y, z);

        if (world == null) {
            System.out.println("[SHIP SOUND] NOT IN PLOT");
            return;
        }

        System.out.println("[SHIP SOUND] REMAPPED TO " + world);

        ci.cancel();

        self.playSeededSound(
                player,
                world.x, world.y, world.z,
                sound, source, volume, pitch, seed
        );
    }

    @Inject(
            method = "levelEvent(Lnet/minecraft/world/entity/player/Player;ILnet/minecraft/core/BlockPos;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$remapLevelEvent(Player player, int type, BlockPos pos, int data, CallbackInfo ci) {
        ServerLevel self = (ServerLevel) (Object) this;
        Vec3 world = ShipPlotManager.plotToWorld(self, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        if (world == null) return;

        ci.cancel();
        self.levelEvent(player, type, BlockPos.containing(world), data);
    }
}