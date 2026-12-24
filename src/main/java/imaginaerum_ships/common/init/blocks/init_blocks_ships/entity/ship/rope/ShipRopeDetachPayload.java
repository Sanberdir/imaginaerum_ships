package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.KxentBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.MastBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.PulleyBlock;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public record ShipRopeDetachPayload(
        int shipId,
        BlockPos pos
) implements CustomPacketPayload {

    public static final Type<ShipRopeDetachPayload> TYPE =
            new Type<>(
                    ResourceLocation.fromNamespaceAndPath(
                            ImaginaerumShips.MOD_ID,
                            "ship_rope_detach"
                    )
            );

    public static final StreamCodec<
            RegistryFriendlyByteBuf,
            ShipRopeDetachPayload
            > STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            ShipRopeDetachPayload::shipId,
            BlockPos.STREAM_CODEC,
            ShipRopeDetachPayload::pos,
            ShipRopeDetachPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(
                TYPE,
                STREAM_CODEC,
                ShipRopeDetachPayload::handle
        );
    }

    private static void handle(
            ShipRopeDetachPayload payload,
            IPayloadContext context
    ) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }

        context.enqueueWork(() -> handleServer(payload, player));
    }

    private static void handleServer(
            ShipRopeDetachPayload payload,
            ServerPlayer player
    ) {
        if (!player.isAlive()
                || player.isSpectator()
                || !player.isShiftKeyDown()
                || !player.getMainHandItem().isEmpty()) {
            return;
        }

        ServerLevel level = player.serverLevel();

        if (!(level.getEntity(payload.shipId()) instanceof ShipEntity ship)) {
            return;
        }

        if (ship.isRemoved() || ship.getPlot() == null) {
            return;
        }

        BlockPos localPos = payload.pos().immutable();

        // Проверяем дистанцию.
        Vec3 center = ship.localToWorld(
                Vec3.atCenterOf(localPos)
        );

        double range = player.blockInteractionRange() + 2.0;

        if (player.getEyePosition().distanceToSqr(center)
                > range * range) {
            return;
        }

        // Проверяем блок.
        var state = ship.getShipBlockState(localPos);
        if (!(state.getBlock() instanceof KxentBlock)
                && !(state.getBlock() instanceof MastBlock)
                && !(state.getBlock() instanceof PulleyBlock)) {
            return;
        }

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        // Ищем настоящее соединение с другой точкой.
        BlockPos linkedStoragePos =
                connections.findShipEndpointStoragePos(
                        ship,
                        localPos
                );

        boolean removed = false;

// =====================================================
// МАЧТА С ПОДКЛЮЧЁННЫМ КАНАТОМ
// =====================================================

        if (linkedStoragePos != null) {

            removed = connections.removeShipConnection(
                    level,
                    ship,
                    localPos
            );

        }

// =====================================================
// ОДИНОЧНАЯ ОБМОТКА МАЧТЫ
// =====================================================

        else if (state.getBlock() instanceof MastBlock
                && state.getValue(MastBlock.ROPE)) {

            removed = ship.setShipBlock(
                    localPos,
                    state.setValue(MastBlock.ROPE, false)
            );
        }
        else if (state.getBlock() instanceof PulleyBlock
                && state.getValue(PulleyBlock.ROPE)) {

            removed = ship.setShipBlock(
                    localPos,
                    state.setValue(PulleyBlock.ROPE, false)
            );
        }
        if (!removed) {
            return;
        }

        giveRope(player);

        player.swing(
                net.minecraft.world.InteractionHand.MAIN_HAND,
                true
        );
    }

    private static void giveRope(ServerPlayer player) {
        Item ropeItem = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath(
                        ImaginaerumShips.MOD_ID,
                        "helm_rope"
                )
        );

        if (ropeItem == Items.AIR) {
            return;
        }

        ItemStack stack = new ItemStack(ropeItem);

        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}