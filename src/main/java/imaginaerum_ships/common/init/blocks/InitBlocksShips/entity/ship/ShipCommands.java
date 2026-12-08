package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ship;

import com.mojang.brigadier.arguments.FloatArgumentType;
import imaginaerum_ships.ImaginaerumShips;
import imaginaerum_ships.common.init.blocks.InitBlocksShips.entity.ShipEntity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid = ImaginaerumShips.MOD_ID)
public final class ShipCommands {

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("shipturn")
                        .requires(s -> s.hasPermission(2))
                        .then(Commands.argument("degPerTick", FloatArgumentType.floatArg(-10.0F, 10.0F))
                                .executes(ctx -> {
                                    CommandSourceStack src = ctx.getSource();
                                    float speed = FloatArgumentType.getFloat(ctx, "degPerTick");

                                    ShipEntity nearest = null;
                                    double best = Double.MAX_VALUE;
                                    AABB area = new AABB(src.getPosition(), src.getPosition()).inflate(64.0);
                                    for (ShipEntity s : src.getLevel().getEntitiesOfClass(ShipEntity.class, area)) {
                                        double d = s.distanceToSqr(src.getPosition());
                                        if (d < best) { best = d; nearest = s; }
                                    }

                                    if (nearest == null) {
                                        src.sendFailure(Component.literal("Рядом нет кораблей"));
                                        return 0;
                                    }
                                    nearest.setTurnSpeed(speed);
                                    return 1;
                                })));
    }
}