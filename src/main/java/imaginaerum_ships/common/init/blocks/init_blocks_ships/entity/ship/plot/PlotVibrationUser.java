package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.PositionSource;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import org.jetbrains.annotations.Nullable;

/** Тот же VibrationSystem.User, но без требования «соседние чанки тикают» (в plot'е их нет). */
public final class PlotVibrationUser implements VibrationSystem.User {

    private final VibrationSystem.User delegate;

    public PlotVibrationUser(VibrationSystem.User delegate) {
        this.delegate = delegate;
    }

    @Override
    public int getListenerRadius() {
        return delegate.getListenerRadius();
    }

    @Override
    public PositionSource getPositionSource() {
        return delegate.getPositionSource();
    }

    @Override
    public boolean canReceiveVibration(ServerLevel level, BlockPos pos, Holder<GameEvent> event,
                                       @Nullable GameEvent.Context context) {
        return delegate.canReceiveVibration(level, pos, event, context);
    }

    @Override
    public void onReceiveVibration(ServerLevel level, BlockPos pos, Holder<GameEvent> event,
                                   @Nullable Entity source, @Nullable Entity projectileOwner,
                                   float distance) {
        delegate.onReceiveVibration(level, pos, event, source, projectileOwner, distance);
    }

    @Override
    public TagKey<GameEvent> getListenableEvents() {
        return delegate.getListenableEvents();
    }

    @Override
    public boolean canTriggerAvoidVibration() {
        return delegate.canTriggerAvoidVibration();
    }

    @Override
    public boolean isValidVibration(Holder<GameEvent> event, GameEvent.Context context) {
        return delegate.isValidVibration(event, context);
    }

    @Override
    public void onDataChanged() {
        delegate.onDataChanged();
    }

    @Override
    public int calculateTravelTimeInTicks(float distance) {
        return delegate.calculateTravelTimeInTicks(distance);
    }

    @Override
    public boolean requiresAdjacentChunksToBeTicking() {
        return false;
    }
}