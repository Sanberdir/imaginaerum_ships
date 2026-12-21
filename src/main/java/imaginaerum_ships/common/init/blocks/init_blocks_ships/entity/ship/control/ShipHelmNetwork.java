package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.control;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopeTensionHandler;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope.RopeTensionPayload;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.network.handling.IPayloadContext;

@EventBusSubscriber(
        modid = ImaginaerumShips.MOD_ID,
        bus = EventBusSubscriber.Bus.MOD
)
public final class ShipHelmNetwork {

    private ShipHelmNetwork() {}
    public static final byte DISMOUNT = 2;
    public record ShipHelmInput(
            boolean forward,
            byte turn
    ) implements CustomPacketPayload {

        public static final Type<ShipHelmInput> TYPE =
                new Type<>(
                        ResourceLocation.fromNamespaceAndPath(
                                ImaginaerumShips.MOD_ID,
                                "ship_helm_input"
                        )
                );

        public static final StreamCodec<FriendlyByteBuf, ShipHelmInput> STREAM_CODEC =
                StreamCodec.of(
                        (FriendlyByteBuf buf, ShipHelmInput packet) -> {
                            buf.writeBoolean(packet.forward());
                            buf.writeByte(packet.turn());
                        },
                        (FriendlyByteBuf buf) -> new ShipHelmInput(
                                buf.readBoolean(),
                                buf.readByte()
                        )
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(
                RopeTensionPayload.TYPE,
                RopeTensionPayload.STREAM_CODEC,
                (payload, context) -> {
                    context.enqueueWork(() -> {
                        if (context.player() instanceof ServerPlayer player) {
                            RopeTensionHandler.handle(player, payload);
                        }
                    });
                }
        );
        registrar.playToServer(
                ShipHelmInput.TYPE,
                ShipHelmInput.STREAM_CODEC,
                ShipHelmNetwork::handleInput
        );
    }

    private static void handleInput(
            ShipHelmInput packet,
            IPayloadContext context
    ) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ShipEntity ship = ShipEntity.findPilotingShip(player);

            if (ship == null) {
                return;
            }

            if (packet.turn() == DISMOUNT) {
                ship.stopPiloting(player);
                return;
            }

            ship.applyHelmInput(
                    player,
                    packet.forward(),
                    packet.turn()
            );
        });
    }
}