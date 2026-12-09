package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.shipyard;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.area_ships.ShipyardArea;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class ShipyardAssembler {

    private ShipyardAssembler() {}

    /**
     * Собирает корабль из блоков области верфи и создаёт ShipEntity.
     *
     * @return созданная сущность или null, если сборка не удалась.
     */
    public static ShipEntity assemble(
            ServerLevel level,
            BlockPos shipyardPos,
            EntityType<ShipEntity> shipEntityType
    ) {
        ShipyardStructure structure = collectBlocks(level, shipyardPos);

        if (structure.isEmpty()) {
            return null;
        }

        ShipEntity ship = shipEntityType.create(level);
        if (ship == null) {
            return null;
        }

        ship.setShipStructure(structure);

        Vec3 pivot = ship.getPivot();
        ship.setPos(
                shipyardPos.getX() + pivot.x,
                shipyardPos.getY() + pivot.y,
                shipyardPos.getZ() + pivot.z
        );

        if (!level.addFreshEntity(ship)) {
            return null;
        }

        // Удаляем перенесённые блоки только после успешного создания сущности.
        for (ShipyardStructure.CollectedBlock block : structure.blocks()) {
            BlockPos worldPos = shipyardPos.offset(block.pos());
            level.removeBlockEntity(worldPos);
            level.setBlock(worldPos, Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        return ship;

    }

    /**
     * Сканирует область верфи и сохраняет блоки в локальных координатах.
     */
    public static ShipyardStructure collectBlocks(
            ServerLevel level,
            BlockPos shipyardPos
    ) {
        BlockState shipyardState = level.getBlockState(shipyardPos);

        if (!(shipyardState.getBlock() instanceof
                imaginaerum_ships.common.init.blocks.init_blocks_ships.custom.ShipyardBlock)) {
            throw new IllegalStateException("Block at position is not a shipyard");
        }

        Direction facing = shipyardState.getValue(
                HorizontalDirectionalBlock.FACING
        );

        AABB area = ShipyardArea.getBox(shipyardPos, facing);

        int minX = (int) Math.floor(area.minX);
        int minY = (int) Math.floor(area.minY);
        int minZ = (int) Math.floor(area.minZ);

        int maxX = (int) Math.ceil(area.maxX);
        int maxY = (int) Math.ceil(area.maxY);
        int maxZ = (int) Math.ceil(area.maxZ);

        List<ShipyardStructure.CollectedBlock> blocks = new ArrayList<>();

        BlockPos min = null;
        BlockPos max = null;

        for (int x = minX; x < maxX; x++) {
            for (int y = minY; y < maxY; y++) {
                for (int z = minZ; z < maxZ; z++) {
                    BlockPos worldPos = new BlockPos(x, y, z);

                    if (!level.hasChunkAt(worldPos)) {
                        continue;
                    }

                    BlockState state = level.getBlockState(worldPos);

                    if (state.isAir() || state.getBlock() == Blocks.WATER
                            || state.getBlock() == Blocks.LAVA) {
                        continue;
                    }

                    BlockPos relativePos = worldPos.subtract(shipyardPos);
                    BlockEntity blockEntity = level.getBlockEntity(worldPos);

                    var blockEntityData = blockEntity == null
                            ? null
                            : blockEntity.saveWithFullMetadata(level.registryAccess());

                    blocks.add(new ShipyardStructure.CollectedBlock(
                            relativePos,
                            state,
                            blockEntityData
                    ));

                    if (min == null) {
                        min = relativePos;
                        max = relativePos;
                    } else {
                        min = new BlockPos(
                                Math.min(min.getX(), relativePos.getX()),
                                Math.min(min.getY(), relativePos.getY()),
                                Math.min(min.getZ(), relativePos.getZ())
                        );
                        max = new BlockPos(
                                Math.max(max.getX(), relativePos.getX()),
                                Math.max(max.getY(), relativePos.getY()),
                                Math.max(max.getZ(), relativePos.getZ())
                        );
                    }
                }
            }
        }

        if (blocks.isEmpty()) {
            return new ShipyardStructure(
                    shipyardPos,
                    BlockPos.ZERO,
                    BlockPos.ZERO,
                    List.of()
            );
        }

        return new ShipyardStructure(
                shipyardPos,
                min,
                max,
                blocks
        );
    }
}