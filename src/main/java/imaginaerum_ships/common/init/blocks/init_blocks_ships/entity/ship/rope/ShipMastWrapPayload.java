package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.MastBlock;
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
public record ShipMastWrapPayload(
        int shipId,
        BlockPos pos
) implements CustomPacketPayload {

    public static final Type<ShipMastWrapPayload> TYPE =
            new Type<>(
                    ResourceLocation.fromNamespaceAndPath(
                            ImaginaerumShips.MOD_ID,
                            "ship_mast_wrap"
                    )
            );

    public static final StreamCodec<
            RegistryFriendlyByteBuf,
            ShipMastWrapPayload
            > STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            ShipMastWrapPayload::shipId,
            BlockPos.STREAM_CODEC,
            ShipMastWrapPayload::pos,
            ShipMastWrapPayload::new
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
                ShipMastWrapPayload::handle
        );
    }

    private static void handle(
            ShipMastWrapPayload payload,
            IPayloadContext context
    ) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }

        context.enqueueWork(() -> handleServer(payload, player));
    }

    private static void handleServer(
            ShipMastWrapPayload payload,
            ServerPlayer player
    ) {
        if (!player.isAlive()
                || player.isSpectator()
                || !player.isShiftKeyDown()) {
            return;
        }

        Item ropeItem = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath(
                        ImaginaerumShips.MOD_ID,
                        "helm_rope"
                )
        );

        ItemStack stack = player.getMainHandItem();

        if (ropeItem == Items.AIR || !stack.is(ropeItem)) {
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

        // Проверяем расстояние до мачты.
        Vec3 mastCenter = ship.localToWorld(
                Vec3.atCenterOf(localPos)
        );

        double range = player.blockInteractionRange() + 2.0;

        if (player.getEyePosition().distanceToSqr(mastCenter)
                > range * range) {
            return;
        }

        // Проверяем, что это действительно мачта.
        var state = ship.getShipBlockState(localPos);

        if (!(state.getBlock() instanceof MastBlock)) {
            return;
        }

        // Получаем координату мачты в Plot.
        BlockPos storagePos = ship.getPlot().toPlot(localPos);

        RopeConnectionsSavedData connections =
                RopeConnectionsSavedData.get(level);

        // Не обматываем уже подключённую или обмотанную мачту.
        if (connections.isConnected(storagePos)
                || state.getValue(MastBlock.ROPE)) {
            return;
        }

        // Включаем обмотку непосредственно в ShipEntity.
        boolean changed = ship.setShipBlock(
                localPos,
                state.setValue(MastBlock.ROPE, true)
        );

        if (!changed) {
            return;
        }

        // Расходуем один канат только после успешного изменения блока.
        stack.shrink(1);

        player.swing(
                net.minecraft.world.InteractionHand.MAIN_HAND,
                true
        );

        System.out.println(
                "[ROPE SHIP MAST] Wrapped"
                        + " ship=" + ship.getUUID()
                        + " localPos=" + localPos
                        + " storagePos=" + storagePos
        );
    }
}