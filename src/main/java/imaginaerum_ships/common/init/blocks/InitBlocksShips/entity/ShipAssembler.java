package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.common.init.blocks.InitBlocksShips.InitBlocksShips;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.area_ships.ShipyardArea;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.custom.ShipyardBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ShipAssembler {
    public static void assemble(ServerPlayer player, BlockPos yardPos) {
        ServerLevel level = player.serverLevel();
        if (player.distanceToSqr(Vec3.atCenterOf(yardPos)) > 64.0) return;

        BlockState yard = level.getBlockState(yardPos);
        if (!yard.is(InitBlocksShips.SHIPYARD.get())) return;

        AABB area = ShipyardArea.getBox(yardPos, yard.getValue(ShipyardBlock.FACING));
        BlockPos min = BlockPos.containing(area.minX + 0.5, area.minY + 0.5, area.minZ + 0.5);
        BlockPos max = BlockPos.containing(area.maxX - 0.5, area.maxY - 0.5, area.maxZ - 0.5);

        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(min, max)) {
            BlockState s = level.getBlockState(p);
            if (s.isAir() || s.getBlock() instanceof LiquidBlock) continue;
            if (s.getDestroySpeed(level, p) < 0 || level.getBlockEntity(p) != null) continue;
            blocks.put(new BlockPos(p.getX() - min.getX(), p.getY() - min.getY(), p.getZ() - min.getZ()), s);
        }

        if (blocks.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.imaginaerum_ships.shipyard.empty"), true);
            return;
        }

        // убираем блоки из мира (водой остаётся то, что было waterlogged)
        for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
            level.setBlock(min.offset(e.getKey()), e.getValue().getFluidState().createLegacyBlock(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
        }

        ShipEntity ship = new ShipEntity(InitEntitiesShips.SHIP.get(), level);
        ship.setPos(min.getX(), min.getY(), min.getZ());
        ship.setBlocks(blocks, max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1);
        level.addFreshEntity(ship);
    }
}