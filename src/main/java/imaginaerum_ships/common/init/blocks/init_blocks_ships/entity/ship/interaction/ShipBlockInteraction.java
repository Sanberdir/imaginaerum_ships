package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.interaction;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockUpdatePayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TrapDoorBlock;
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
        } else {
            return false;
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