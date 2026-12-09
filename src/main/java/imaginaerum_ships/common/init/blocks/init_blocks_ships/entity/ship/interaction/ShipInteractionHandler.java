package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.interaction;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockUpdatePayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.place.ShipPlaceContext;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.place.ShipPlacePayload;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.breaking.ShipBreakPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class ShipInteractionHandler {

    private ShipInteractionHandler() {}

    public static void handleBreak(ShipBreakPayload p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();

        if (!(level.getEntity(p.shipId()) instanceof ShipEntity ship)) return;
        if (!canBuild(player) || !inReach(player, ship, p.pos())) return;

        BlockState state = ship.getShipBlockState(p.pos());
        if (state.isAir()) return;

        boolean creative = player.getAbilities().instabuild;
        if (!creative && state.getDestroySpeed(new ShipBlockGetter(ship), p.pos()) < 0) return;

        BlockPos worldPos = worldPos(ship, p.pos());
        ItemStack toolCopy = player.getMainHandItem().copy();
        boolean correctTool = player.hasCorrectToolForDrops(state);
        BlockState air = Blocks.AIR.defaultBlockState();

        ship.setShipBlock(p.pos(), air);
        level.levelEvent(2001, worldPos, Block.getId(state));   // звук и частицы разрушения

        if (!creative) {
            player.getMainHandItem().mineBlock(level, state, worldPos, player);
            if (correctTool) {
                Block.dropResources(state, level, worldPos, null, player, toolCopy);
            }
        }

        broadcast(ship, p.pos(), air);
        if (ship.getBlockCount() == 0) ship.discard();
    }

    public static void handlePlace(ShipPlacePayload p, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();

        if (!(level.getEntity(p.shipId()) instanceof ShipEntity ship)) return;
        if (!canBuild(player) || !inReach(player, ship, p.pos())) return;

        // --- ДОБАВЛЕННЫЙ БЛОК: логика использования (двери/люки) ---
        // p.pos() — это клетка, по которой кликнули.
        // Если там дверь или люк, tryUse её откроет и вернёт true.
        if (ShipBlockInteraction.tryUse(player, ship, p.pos(), p.hand())) {
            return; // Дверь открыта, ставить блок не нужно
        }
        // -----------------------------------------------------------

        ItemStack stack = player.getItemInHand(p.hand());
        if (!(stack.getItem() instanceof BlockItem blockItem)) return;
        if (ship.getShipBlockState(p.pos()).isAir()) return;

        // target — это ПУСТАЯ клетка, куда мы ставим блок
        BlockPos target = p.pos().relative(p.face());
        BlockState existing = ship.getShipBlockState(target);
        if (!existing.isAir() && !existing.canBeReplaced()) return;

        // Передаём в контекст target (куда ставим) и p.hit()
        ShipPlaceContext context = new ShipPlaceContext(
                ship, player, p.hand(), stack, target, p.face(), p.hit());

        BlockState state = blockItem.getBlock().getStateForPlacement(context);
        if (state == null) return;

        // Вода берётся из реального мира в этой точке, а на корабле её быть не должно
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            state = state.setValue(BlockStateProperties.WATERLOGGED, false);
        }

        ship.setShipBlock(target, state);
        broadcast(ship, target, state);

        SoundType sound = state.getSoundType();
        level.playSound(null, worldPos(ship, target), sound.getPlaceSound(), SoundSource.BLOCKS,
                (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);

        if (!player.getAbilities().instabuild) stack.shrink(1);
    }

    /** Клиент: применяет изменение, пришедшее с сервера. */
    public static void handleUpdate(ShipBlockUpdatePayload p, IPayloadContext ctx) {
        if (ctx.player().level().getEntity(p.shipId()) instanceof ShipEntity ship) {
            ship.setShipBlock(p.pos(), p.state());
        }
    }

    public static void broadcast(ShipEntity ship, BlockPos pos, BlockState state) {
        PacketDistributor.sendToPlayersTrackingEntity(ship,
                new ShipBlockUpdatePayload(ship.getId(), pos, state));
    }

    private static boolean canBuild(ServerPlayer player) {
        return !player.isSpectator() && player.gameMode.getGameModeForPlayer() != GameType.ADVENTURE;
    }

    private static boolean inReach(ServerPlayer player, ShipEntity ship, BlockPos local) {
        Vec3 center = ship.localToWorld(Vec3.atCenterOf(local));
        double range = player.blockInteractionRange() + 2.0;
        return player.getEyePosition().distanceToSqr(center) <= range * range;
    }

    private static BlockPos worldPos(ShipEntity ship, BlockPos local) {
        return BlockPos.containing(ship.localToWorld(Vec3.atCenterOf(local)));
    }
}