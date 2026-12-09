package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.place;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.Comparator;

public class ShipPlaceContext extends BlockPlaceContext {
    private final ShipEntity ship;
    private final BlockPos worldPos;
    private final Direction face;
    private final Vec3 clickLocation;
    private final float localYaw;

    public ShipPlaceContext(ShipEntity ship, Player player, InteractionHand hand, ItemStack stack,
                            BlockPos target, Direction face, Vec3 localHit) {
        super(player.level(), player, hand, stack, fakeHit(ship, target));
        this.ship = ship;
        this.face = face;
        this.worldPos = BlockPos.containing(ship.localToWorld(Vec3.atCenterOf(target)));
        // Дробная часть клика относительно целевой клетки, привязанная к мировой клетке
        this.clickLocation = new Vec3(
                worldPos.getX() + (localHit.x - target.getX()),
                worldPos.getY() + (localHit.y - target.getY()),
                worldPos.getZ() + (localHit.z - target.getZ()));
        this.localYaw = player.getYRot() - ship.getShipYaw();
    }

    private static BlockHitResult fakeHit(ShipEntity ship, BlockPos target) {
        BlockPos w = BlockPos.containing(ship.localToWorld(Vec3.atCenterOf(target)));
        return new BlockHitResult(Vec3.atCenterOf(w), Direction.UP, w, false);
    }

    private Vec3 localLook() {
        Vec3 v = getPlayer().getViewVector(1.0F);
        double r = Math.toRadians(ship.getShipYaw()), c = Math.cos(r), s = Math.sin(r);
        return new Vec3(v.x * c + v.z * s, v.y, -v.x * s + v.z * c);
    }

    @Override public BlockPos getClickedPos() { return worldPos; }
    @Override public boolean replacingClickedOnBlock() { return true; }
    @Override public Direction getClickedFace() { return face != null ? face : super.getClickedFace(); }
    @Override public Vec3 getClickLocation() { return clickLocation != null ? clickLocation : super.getClickLocation(); }
    @Override public Direction getHorizontalDirection() { return Direction.fromYRot(localYaw); }
    @Override public float getRotation() { return localYaw; }

    @Override
    public Direction[] getNearestLookingDirections() {
        Vec3 look = localLook();
        Direction[] dirs = Direction.values();
        Arrays.sort(dirs, Comparator.<Direction>comparingDouble(
                d -> -(d.getStepX() * look.x + d.getStepY() * look.y + d.getStepZ() * look.z)));
        return dirs;
    }

    @Override public Direction getNearestLookingDirection() { return getNearestLookingDirections()[0]; }
    @Override public Direction getNearestLookingVerticalDirection() { return localLook().y > 0 ? Direction.UP : Direction.DOWN; }
}