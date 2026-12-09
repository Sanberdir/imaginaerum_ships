package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.place;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockUpdatePayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.interaction.ShipBlockInteraction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class ShipPlaceHandler {

    private ShipPlaceHandler() {}

    public static void handle(ShipPlacePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;

            ServerLevel level = player.serverLevel();
            if (!(level.getEntity(payload.shipId()) instanceof ShipEntity ship)) return;

            // защита от читеров: дистанция до корабля
            double reach = player.blockInteractionRange() + 4.0;
            if (player.distanceToSqr(ship) > reach * reach) return;

            BlockPos localPos = payload.pos();
            InteractionHand hand = payload.hand();

            // 1) Сначала пробуем "использовать" блок (двери/люки).
            if (ShipBlockInteraction.tryUse(player, ship, localPos, hand)) {
                return;
            }

            // 2) Иначе — обычная установка блока.
            ItemStack stack = player.getItemInHand(hand);
            if (!(stack.getItem() instanceof BlockItem blockItem)) return;

            // Проверка: блок ставится на грань существующего блока корабля.
            // localPos в пейлоаде — это целевая клетка (куда ставим), face — грань.
            if (!ship.getShipBlockState(localPos).isAir()) return; // уже занято

            // Соседняя клетка, на грань которой кликнули (для контекста)
            BlockPos clickedPos = localPos.relative(payload.face().getOpposite());
            BlockState clickedState = ship.getShipBlockState(clickedPos);
            if (clickedState.isAir()) return;

            ShipPlaceContext placeContext = new ShipPlaceContext(
                    ship, player, hand, stack,
                    localPos, payload.face(), payload.hit());

            BlockState newState = blockItem.getBlock().getStateForPlacement(placeContext);
            if (newState == null) return;
            if (!newState.canSurvive(level, BlockPos.containing(ship.localToWorld(net.minecraft.world.phys.Vec3.atCenterOf(localPos))))) {
                // если блок не может выжить — не ставим (можно ослабить проверку)
                // return;
            }

            // Ставим в корабль
            ship.setShipBlock(localPos, newState);

            // Синхронизируем клиентам
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                    ship,
                    new ShipBlockUpdatePayload(ship.getId(), localPos, newState)
            );

            // Расход предмета
            if (!player.isCreative()) {
                stack.shrink(1);
            }

            player.swing(hand, true);
        });
    }
}