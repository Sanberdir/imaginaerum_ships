package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.ImaginaerumShips;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public class ShipNetwork {
    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(InstallShipPayload.TYPE, InstallShipPayload.STREAM_CODEC, (payload, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                ShipAssembler.assemble(sp, payload.pos());
            }
        });
        registrar.playToServer(PlaceOnShipPayload.TYPE, PlaceOnShipPayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) ShipActions.place(sp, p);
        });
        registrar.playToServer(ShipBreakPayload.TYPE, ShipBreakPayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) ShipBreaking.handle(sp, p);
        });
        registrar.playToServer(DisassembleShipPayload.TYPE, DisassembleShipPayload.STREAM_CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) ShipActions.disassemble(sp, p.shipId());
        });
        registrar.playToClient(ShipSyncPayload.TYPE, ShipSyncPayload.STREAM_CODEC,
                (p, ctx) -> ShipSyncPayload.handle(p, ctx.player()));
    }
}