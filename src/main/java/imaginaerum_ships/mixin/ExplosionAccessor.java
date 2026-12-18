package imaginaerum_ships.mixin;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Explosion.class)
public interface ExplosionAccessor {

    @Accessor("x") double ships$getX();
    @Accessor("y") double ships$getY();
    @Accessor("z") double ships$getZ();
    @Accessor("radius") float ships$getRadius();
    @Accessor("fire") boolean ships$isFire();
    @Accessor("blockInteraction") Explosion.BlockInteraction ships$getBlockInteraction();
    @Accessor("damageCalculator") ExplosionDamageCalculator ships$getDamageCalculator();
    @Accessor("smallExplosionParticles") ParticleOptions ships$getSmallParticles();
    @Accessor("largeExplosionParticles") ParticleOptions ships$getLargeParticles();
    @Accessor("explosionSound") Holder<SoundEvent> ships$getSound();
}