
package imaginaerum_ships.mixin.client;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.sound.ShipSoundInstanceDelegate;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.sound.SoundInstanceDelegated;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AbstractSoundInstance.class)
public abstract class AbstractSoundInstanceMixin
        implements SoundInstanceDelegated {

    @Unique
    private ShipSoundInstanceDelegate imaginaerum$delegate;

    @Override
    public ShipSoundInstanceDelegate getDelegate() {
        return imaginaerum$delegate;
    }

    @Override
    public void setDelegate(ShipSoundInstanceDelegate delegate) {
        imaginaerum$delegate = delegate;
    }
}
