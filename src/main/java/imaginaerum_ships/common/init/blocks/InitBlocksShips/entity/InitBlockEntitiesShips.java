package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.InitBlocksShips;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.shipyard.ShipyardBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class InitBlockEntitiesShips {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ImaginaerumShips.MOD_ID);

    public static final Supplier<BlockEntityType<ShipyardBlockEntity>> SHIPYARD =
            BLOCK_ENTITIES.register("shipyard", () ->
                    BlockEntityType.Builder.of(ShipyardBlockEntity::new,
                            InitBlocksShips.SHIPYARD.get()).build(null));

}