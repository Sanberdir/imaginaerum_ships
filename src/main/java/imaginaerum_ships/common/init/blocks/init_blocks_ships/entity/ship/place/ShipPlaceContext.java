package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.place;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.Comparator;

/**
 * Контекст установки блока на корабле.
 *
 * Клик (BlockHitResult) уже в координатах plot'а, поэтому позиция, грань, точка клика и
 * «можно ли заменить блок» считаются ванильным BlockPlaceContext. Переопределяем только то,
 * что зависит от взгляда игрока: направление и поворот надо считать относительно корабля.
 */
public class ShipPlaceContext extends BlockPlaceContext {

    private final ShipEntity ship;
    private final float localYaw;

    public ShipPlaceContext(ShipEntity ship, Player player, InteractionHand hand, ItemStack stack,
                            BlockHitResult plotHit) {
        super(player.level(), player, hand, stack, plotHit);
        this.ship = ship;
        this.localYaw = player.getYRot() - ship.getShipYaw();
    }

    /** Взгляд игрока в локальных координатах корабля. */
    private Vec3 localLook() {
        Vec3 v = getPlayer().getViewVector(1.0F);
        double r = Math.toRadians(ship.getShipYaw()), c = Math.cos(r), s = Math.sin(r);
        return new Vec3(v.x * c + v.z * s, v.y, -v.x * s + v.z * c);
    }

    // Родительский конструктор может вызвать эти методы до инициализации полей — отсюда проверки.

    @Override
    public Direction getHorizontalDirection() {
        return ship == null ? super.getHorizontalDirection() : Direction.fromYRot(localYaw);
    }

    @Override
    public float getRotation() {
        return ship == null ? super.getRotation() : localYaw;
    }

    @Override
    public Direction[] getNearestLookingDirections() {
        if (ship == null) return super.getNearestLookingDirections();

        Vec3 look = localLook();
        Direction[] dirs = Direction.values();
        Arrays.sort(dirs, Comparator.<Direction>comparingDouble(
                d -> -(d.getStepX() * look.x + d.getStepY() * look.y + d.getStepZ() * look.z)));
        return dirs;
    }

    @Override
    public Direction getNearestLookingDirection() {
        return getNearestLookingDirections()[0];
    }

    @Override
    public Direction getNearestLookingVerticalDirection() {
        if (ship == null) return super.getNearestLookingVerticalDirection();
        return localLook().y > 0 ? Direction.UP : Direction.DOWN;
    }
}