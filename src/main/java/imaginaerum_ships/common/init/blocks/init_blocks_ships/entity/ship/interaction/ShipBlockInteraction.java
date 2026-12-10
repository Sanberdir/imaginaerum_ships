package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.interaction;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockUpdatePayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Использование блоков корабля правой кнопкой (пока — двери и люки).
 *
 * Ванильный use работает с настоящим миром, поэтому для блоков корабля
 * открытие делается здесь. Состояние меняется через ship.setShipBlock
 * (вторая половина двери синхронизируется в DoorShapeHandler), а клиент получает
 * обычный ShipBlockUpdatePayload и повторяет то же самое у себя.
 */
public final class ShipBlockInteraction {

    private ShipBlockInteraction() {}

    /**
     * Вызывать в серверном обработчике ShipPlacePayload ПЕРЕД установкой блока.
     *
     * @param localPos блок корабля, по которому кликнули (в локальных координатах)
     * @return true — блок использован (открыт/закрыт), ставить новый блок не нужно
     */
    public static boolean tryUse(ServerPlayer player, ShipEntity ship, BlockPos localPos, InteractionHand hand) {
        if (player.isSpectator()) return false;

        // Как в ванили: присед с предметом в руке — не использовать блок, а ставить.
        boolean holdingSomething = !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty();
        if (player.isSecondaryUseActive() && holdingSomething) return false;

        BlockState state = ship.getShipBlockState(localPos);
        Block block = state.getBlock();

        Vec3 worldCenter = ship.localToWorld(Vec3.atCenterOf(localPos));
        double reach = player.blockInteractionRange() + 1.0;
        if (player.getEyePosition().distanceToSqr(worldCenter) > reach * reach) return false;

        BlockState toggled;
        SoundEvent sound;

        if (block instanceof DoorBlock) {
            BlockSetType type = setTypeOf(state);
            if (!type.canOpenByHand()) return false;

            toggled = state.cycle(DoorBlock.OPEN);
            sound = toggled.getValue(DoorBlock.OPEN) ? type.doorOpen() : type.doorClose();
        } else if (block instanceof TrapDoorBlock) {
            BlockSetType type = setTypeOf(state);
            if (!type.canOpenByHand()) return false;

            toggled = state.cycle(TrapDoorBlock.OPEN);
            sound = toggled.getValue(TrapDoorBlock.OPEN) ? type.trapdoorOpen() : type.trapdoorClose();
        } else if (block instanceof FenceGateBlock) {
            BlockSetType type = setTypeOf(state);
            if (!type.canOpenByHand()) return false;

            // Как в ванильном FenceGateBlock.use: при открытии калитка поворачивается
            // так, чтобы распахнуться ОТ игрока. Направление игрока переводим в локальные
            // координаты корабля (он может быть повёрнут на произвольный yaw).
            if (!state.getValue(FenceGateBlock.OPEN)) {
                Direction playerLocalDir = worldToLocalDirection(ship, player.getDirection());
                if (state.getValue(FenceGateBlock.FACING) == playerLocalDir.getOpposite()) {
                    state = state.setValue(FenceGateBlock.FACING, playerLocalDir);
                }
            }

            toggled = state.cycle(FenceGateBlock.OPEN);
            sound = toggled.getValue(FenceGateBlock.OPEN)
                    ? SoundEvents.FENCE_GATE_OPEN
                    : SoundEvents.FENCE_GATE_CLOSE;
        } else if (block instanceof CauldronBlock) {
            ItemStack held = player.getItemInHand(hand);

            if (held.is(Items.WATER_BUCKET) && state.is(Blocks.CAULDRON)) {
                toggled = Blocks.WATER_CAULDRON.defaultBlockState()
                        .setValue(LayeredCauldronBlock.LEVEL, 3);
                sound = SoundEvents.BUCKET_EMPTY;
                if (!player.getAbilities().instabuild) {
                    player.setItemInHand(hand, new ItemStack(Items.BUCKET));
                }
            } else if (held.is(Items.BUCKET) && state.is(Blocks.WATER_CAULDRON)) {
                if (state.getValue(LayeredCauldronBlock.LEVEL) == 3) {
                    toggled = Blocks.CAULDRON.defaultBlockState();
                    sound = SoundEvents.BUCKET_FILL;
                    if (!player.getAbilities().instabuild) {
                        player.setItemInHand(hand, new ItemStack(Items.WATER_BUCKET));
                    }
                } else return false;
            } else if (held.is(Items.GLASS_BOTTLE) && state.is(Blocks.WATER_CAULDRON)) {
                int level = state.getValue(LayeredCauldronBlock.LEVEL);
                if (level <= 1) return false;
                toggled = state.setValue(LayeredCauldronBlock.LEVEL, level - 1);
                sound = SoundEvents.BOTTLE_FILL;
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                    player.addItem(new ItemStack(Items.POTION));
                }
            } else {
                return false; // другое взаимодействие не поддерживается
            }
        } else {
            return false; // <-- ДОБАВЬТЕ ЭТОТ ФИНАЛЬНЫЙ ELSE
        }

        ServerLevel level = player.serverLevel();

        ship.setShipBlock(localPos, toggled);

        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                ship,
                new ShipBlockUpdatePayload(ship.getId(), localPos, toggled)
        );

        level.playSound(
                null,
                worldCenter.x, worldCenter.y, worldCenter.z,
                sound,
                SoundSource.BLOCKS,
                1.0F,
                level.random.nextFloat() * 0.1F + 0.9F
        );

        player.swing(hand, true);

        return true;
    }
    private static Direction worldToLocalDirection(ShipEntity ship, Direction worldDir) {
        // worldToLocal включает трансляцию и pivot, поэтому берём разность двух точек,
        // чтобы осталась только матрица поворота.
        Vec3 origin = ship.worldToLocal(Vec3.ZERO);
        Vec3 tip    = ship.worldToLocal(new Vec3(worldDir.getStepX(), 0, worldDir.getStepZ()));
        Vec3 local  = tip.subtract(origin);

        // Округляем до ближайшей горизонтальной стороны
        if (Math.abs(local.x) >= Math.abs(local.z)) {
            return local.x >= 0 ? Direction.EAST : Direction.WEST;
        } else {
            return local.z >= 0 ? Direction.SOUTH : Direction.NORTH;
        }
    }
    /**
     * Тип двери/люка (дерево, железо, медь...). У TrapDoorBlock getType() защищённый,
     * поэтому тип подбирается по звуку блока, железо — явно (у железной двери звук METAL,
     * а не IRON, и по звуку она бы совпала с золотым типом, который открывается рукой).
     */
    private static BlockSetType setTypeOf(BlockState state) {
        Block block = state.getBlock();

        if (block == Blocks.IRON_DOOR || block == Blocks.IRON_TRAPDOOR) {
            return BlockSetType.IRON;
        }

        SoundType sound = state.getSoundType();

        return BlockSetType.values()
                .filter(type -> type.soundType() == sound)
                .findFirst()
                .orElse(BlockSetType.OAK);
    }
}