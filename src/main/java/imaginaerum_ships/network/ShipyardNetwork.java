package imaginaerum_ships.network;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.*;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.*;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipBreakPayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipBreaking;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipMiningProgressPayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipMiningVisuals;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.interaction.ShipInteractionHandler;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.place.ShipPlacePayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.*;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.shipyard.ShipyardAssembler;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.shipyard.ShipyardBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Добавь импорт своего регистратора сущностей, когда он будет готов.
// Например: import imaginaerum_ships.common.init.entity.InitEntitiesShips;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        bus = EventBusSubscriber.Bus.MOD
)
public final class ShipyardNetwork {

    private static final double MAX_USE_DISTANCE_SQ = 8.0 * 8.0;

    private ShipyardNetwork() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(
                RopeSyncPayload.TYPE,
                RopeSyncPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> ClientRopeConnections.set(payload.links())
                        )
        );
        registrar.playToServer(
                AssembleShipyardPayload.TYPE,
                AssembleShipyardPayload.STREAM_CODEC,
                ShipyardNetwork::handleAssemble
        );

        registrar.playToClient(
                ShipBlockEntityUpdatePayload.TYPE,
                ShipBlockEntityUpdatePayload.STREAM_CODEC,
                (payload, context) -> {
                    context.enqueueWork(() ->
                            ShipInteractionHandler.handleBlockEntityUpdate(
                                    payload,
                                    context
                            )
                    );
                }
        );

        registrar.playToServer(
                ShipBreakPayload.TYPE,
                ShipBreakPayload.STREAM_CODEC,
                (payload, context) -> {
                    context.enqueueWork(() -> {
                        if (context.player() instanceof ServerPlayer player) {
                            ShipBreaking.handle(player, payload);
                        }
                    });
                }
        );
        registrar.playToServer(
                StripShipBlockPayload.TYPE,
                StripShipBlockPayload.STREAM_CODEC,
                (payload, context) -> {
                    context.enqueueWork(() -> {
                        if (context.player() instanceof ServerPlayer player) {
                            ShipStripping.handle(player, payload);
                        }
                    });
                }
        );
        registrar.playToServer(
                ShipPlacePayload.TYPE,
                ShipPlacePayload.STREAM_CODEC,
                (payload, context) -> {
                    context.enqueueWork(() ->
                            ShipInteractionHandler.handlePlace(payload, context)
                    );
                }
        );
        registrar.playToServer(
                AdjustSuspendedPulleySlackPayload.TYPE,
                AdjustSuspendedPulleySlackPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        RopeSuspendedPulleyTensionHandler.handle(
                                player,
                                payload.delta()
                        );
                    }
                })
        );
        registrar.playToServer(
                RemoveSuspendedPulleyPayload.TYPE,
                RemoveSuspendedPulleyPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player)
                        RopeShearsHandler.handleSuspendedPulleyRemove(player);
                })
        );
        registrar.playToClient(
                ShipMiningProgressPayload.TYPE,
                ShipMiningProgressPayload.STREAM_CODEC,
                (payload, context) -> {
                    context.enqueueWork(() ->
                            ShipMiningVisuals.setStage(
                                    payload.shipId(),
                                    payload.pos(),
                                    payload.stage()
                            )
                    );
                }
        );
        registrar.playToClient(
                ShipBlockUpdatePayload.TYPE,
                ShipBlockUpdatePayload.STREAM_CODEC,
                (payload, context) -> {
                    context.enqueueWork(() ->
                            ShipInteractionHandler.handleUpdate(payload, context)
                    );
                }
        );
    }

    private static void handleAssemble(
            AssembleShipyardPayload payload,
            IPayloadContext ctx
    ) {
        if (!(ctx.player() instanceof ServerPlayer player)) {
            return;
        }

        ServerLevel level = player.serverLevel();
        BlockPos pos = payload.pos();

        if (player.distanceToSqr(Vec3.atCenterOf(pos)) > MAX_USE_DISTANCE_SQ) {
            return;
        }

        if (!level.isLoaded(pos)) {
            return;
        }

        if (!(level.getBlockEntity(pos) instanceof ShipyardBlockEntity)) {
            return;
        }

        try {
            ShipEntity ship = ShipyardAssembler.assemble(
                    level,
                    pos,
                    InitEntitiesShips.SHIP.get() // замени на имя своего EntityType
            );

            if (ship == null) {
                return;
            }



        } catch (RuntimeException exception) {


            exception.printStackTrace();
        }
    }
}