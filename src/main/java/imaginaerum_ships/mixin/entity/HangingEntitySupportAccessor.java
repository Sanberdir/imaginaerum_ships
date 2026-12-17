package imaginaerum_ships.mixin.entity;

import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Доступ к ванильному support box — рамка принадлежит plot по блокам, на которых держится. */
@Mixin(HangingEntity.class)
public interface HangingEntitySupportAccessor {

    @Invoker("calculateSupportBox")
    AABB imaginaerum$calculateSupportBox();
}
