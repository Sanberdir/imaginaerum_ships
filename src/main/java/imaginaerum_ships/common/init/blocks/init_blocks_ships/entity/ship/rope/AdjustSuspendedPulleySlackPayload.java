package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.rope;

import imaginaerum_ships.ImaginaerumShips;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record AdjustSuspendedPulleySlackPayload(float delta) implements CustomPacketPayload {

    public static final Type<AdjustSuspendedPulleySlackPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(
                    ImaginaerumShips.MOD_ID,
                    "adjust_suspended_pulley_slack"
            ));

    public static final StreamCodec<RegistryFriendlyByteBuf, AdjustSuspendedPulleySlackPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> buf.writeFloat(payload.delta()),
                    buf -> new AdjustSuspendedPulleySlackPayload(buf.readFloat())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}