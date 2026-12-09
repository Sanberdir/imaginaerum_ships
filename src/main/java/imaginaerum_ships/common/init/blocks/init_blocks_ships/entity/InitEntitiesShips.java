package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity;

import imaginaerum_ships.ImaginaerumShips;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.collision.ShipCollisionPart;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class InitEntitiesShips {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(
                    Registries.ENTITY_TYPE,
                    ImaginaerumShips.MOD_ID
            );

    public static final Supplier<EntityType<ShipEntity>> SHIP =
            ENTITY_TYPES.register("ship", () ->
                    EntityType.Builder
                            .of(ShipEntity::new, MobCategory.MISC)
                            .sized(1.0F, 1.0F)
                            .clientTrackingRange(10)
                            .updateInterval(1)
                            .build("ship")
            );
    public static final Supplier<EntityType<ShipCollisionPart>> SHIP_PART =
            ENTITY_TYPES.register("ship_part", () ->
                    EntityType.Builder
                            .<ShipCollisionPart>of(ShipCollisionPart::new, MobCategory.MISC)
                            .sized(1.0F, 1.0F)
                            .noSave()          // части не сохраняются, корабль пересоздаёт их сам
                            .noSummon()
                            .fireImmune()
                            .clientTrackingRange(10)
                            .updateInterval(1)
                            .build("ship_part")
            );
}