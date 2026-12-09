
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipPicker;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.interaction.ShipInteractionHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

public final class ShipStripping {

    private ShipStripping() {}

    public static void handle(ServerPlayer player, StripShipBlockPayload payload) {
        if (player.isSpectator()
                || player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE) {
            return;
        }

        ItemStack tool = player.getMainHandItem();

        if (!(tool.getItem() instanceof AxeItem)) {
            return;
        }

        if (!(player.serverLevel().getEntity(payload.shipId()) instanceof ShipEntity ship)) {
            return;
        }

        if (ship.isRemoved()) {
            return;
        }

        // Повторно проверяем цель на сервере, не доверяя координатам клиента.
        double reach = player.blockInteractionRange() + 2.0;
        ShipPicker.Hit hit = ShipPicker.pick(player, reach);

        if (hit == null
                || hit.ship().getId() != ship.getId()
                || !hit.pos().equals(payload.pos())) {
            return;
        }

        BlockState original = ship.getShipBlockState(payload.pos());

        if (original.isAir()) {
            return;
        }

        BlockState stripped = AxeItem.getAxeStrippingState(original);

        if (stripped == null) {
            return;
        }
        // Сохраняем совместимые свойства исходного блока.
        stripped = copyProperties(original, stripped);

        if (stripped.equals(original)) {
            return;
        }

        ship.setShipBlock(payload.pos(), stripped);
        player.serverLevel().playSound(
                null,
                hit.worldHit().x,
                hit.worldHit().y,
                hit.worldHit().z,
                SoundEvents.AXE_STRIP,
                SoundSource.BLOCKS,
                1.0F,
                1.0F
        );
        // Рассылаем обновление тем же способом, что и при обычной установке.
        ShipInteractionHandler.broadcast(ship, payload.pos(), stripped);

        // Стандартный износ топора.
        tool.hurtAndBreak(1, player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
    }

    private static BlockState copyProperties(BlockState source, BlockState target) {
        for (Property<?> property : source.getProperties()) {
            if (target.hasProperty(property)) {
                target = copyProperty(source, target, property);
            }
        }

        return target;
    }

    private static <T extends Comparable<T>> BlockState copyProperty(
            BlockState source,
            BlockState target,
            Property<T> property
    ) {
        return target.setValue(property, source.getValue(property));
    }
}
