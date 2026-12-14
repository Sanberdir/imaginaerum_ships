
package imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.sound;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.plot.ShipPlotManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class ShipSoundInstanceDelegate
        implements SoundInstance, TickableSoundInstance {

    private final ClientLevel level;
    private final SoundInstance instance;

    private Vec3 lastPosition;
    private long lastPositionTick = Long.MIN_VALUE;

    public ShipSoundInstanceDelegate(
            SoundInstance instance,
            ClientLevel level
    ) {
        this.instance = instance;
        this.level = level;

        Vec3 initial = ShipPlotManager.plotToWorld(
                level,
                instance.getX(),
                instance.getY(),
                instance.getZ()
        );

        this.lastPosition = initial != null
                ? initial
                : new Vec3(instance.getX(), instance.getY(), instance.getZ());

        if (instance instanceof SoundInstanceDelegated delegated) {
            delegated.setDelegate(this);
        }
    }

    private Vec3 getWorldPosition() {
        long gameTime = level.getGameTime();

        if (lastPositionTick != gameTime) {
            lastPositionTick = gameTime;

            Vec3 transformed = ShipPlotManager.plotToWorld(
                    level,
                    instance.getX(),
                    instance.getY(),
                    instance.getZ()
            );

            if (transformed != null) {
                lastPosition = transformed;
            }
        }

        return lastPosition;
    }

    @Override
    public @NotNull ResourceLocation getLocation() {
        return instance.getLocation();
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        return instance.resolve(manager);
    }

    @Override
    public @NotNull Sound getSound() {
        return instance.getSound();
    }

    @Override
    public @NotNull SoundSource getSource() {
        return instance.getSource();
    }

    @Override
    public boolean isLooping() {
        return instance.isLooping();
    }

    @Override
    public boolean isRelative() {
        return instance.isRelative();
    }

    @Override
    public int getDelay() {
        return instance.getDelay();
    }

    @Override
    public float getVolume() {
        return instance.getVolume();
    }

    @Override
    public float getPitch() {
        return instance.getPitch();
    }

    @Override
    public double getX() {
        return getWorldPosition().x;
    }

    @Override
    public double getY() {
        return getWorldPosition().y;
    }

    @Override
    public double getZ() {
        return getWorldPosition().z;
    }

    @Override
    public boolean canStartSilent() {
        return instance.canStartSilent();
    }

    @Override
    public boolean canPlaySound() {
        return instance.canPlaySound();
    }

    @Override
    public Attenuation getAttenuation() {
        return instance.getAttenuation();
    }

    @Override
    public boolean isStopped() {
        if (instance instanceof TickableSoundInstance tickable) {
            return tickable.isStopped();
        }

        return !instance.canPlaySound();
    }

    @Override
    public void tick() {
        if (instance instanceof TickableSoundInstance tickable) {
            tickable.tick();
        }
    }
}
