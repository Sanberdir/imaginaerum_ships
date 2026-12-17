package imaginaerum_ships.mixin.client;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging.ShipHangingClientRegistry;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.hanging.ShipHangingInteractPayload;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class ShipHangingInteractionMixin {

    /** Первый этап ванильного взаимодействия с EntityHitResult. */
    @Inject(method = "interactAt", at = @At("HEAD"), cancellable = true)
    private void imaginaerum$interactAtShipHanging(
            Player player,
            Entity target,
            EntityHitResult hit,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> cir
    ) {
        ShipHangingClientRegistry.Owner owner = ShipHangingClientRegistry.ownerOf(target);
        if (owner == null) return;

        PacketDistributor.sendToServer(new ShipHangingInteractPayload(
                owner.shipId(),
                owner.hangingId(),
                ShipHangingInteractPayload.INTERACT,
                hand.ordinal()
        ));
        cir.setReturnValue(InteractionResult.SUCCESS);
    }

    /** Fallback для путей, где игра вызывает interact(), минуя interactAt(). */
    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void imaginaerum$interactShipHanging(
            Player player,
            Entity target,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> cir
    ) {
        ShipHangingClientRegistry.Owner owner = ShipHangingClientRegistry.ownerOf(target);
        if (owner == null) return;

        PacketDistributor.sendToServer(new ShipHangingInteractPayload(
                owner.shipId(),
                owner.hangingId(),
                ShipHangingInteractPayload.INTERACT,
                hand.ordinal()
        ));
        cir.setReturnValue(InteractionResult.SUCCESS);
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void imaginaerum$attackShipHanging(
            Player player,
            Entity target,
            CallbackInfo ci
    ) {
        ShipHangingClientRegistry.Owner owner = ShipHangingClientRegistry.ownerOf(target);
        if (owner == null) return;

        PacketDistributor.sendToServer(new ShipHangingInteractPayload(
                owner.shipId(),
                owner.hangingId(),
                ShipHangingInteractPayload.ATTACK,
                InteractionHand.MAIN_HAND.ordinal()
        ));
        player.swing(InteractionHand.MAIN_HAND);
        ci.cancel();
    }
}
