package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record RemoveSuspendedPulleyPayload() implements CustomPacketPayload {

    public static final RemoveSuspendedPulleyPayload INSTANCE =
            new RemoveSuspendedPulleyPayload();

    public static final Type<RemoveSuspendedPulleyPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(
                    ImaginaerumShips.MOD_ID,
                    "remove_suspended_pulley"
            ));

    public static final StreamCodec<RegistryFriendlyByteBuf, RemoveSuspendedPulleyPayload> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}