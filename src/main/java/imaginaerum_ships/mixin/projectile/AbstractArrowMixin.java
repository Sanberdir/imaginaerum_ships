package imaginaerum_ships.mixin.projectile;

import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipBlockGetter;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.ShipEntity;
import imaginaerum_ships.common.init.blocks.init_blocks_ships.entity.ship.projectile.ShipProjectileRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(AbstractArrow.class)
public abstract class AbstractArrowMixin extends Entity {
    @Unique
    private ShipEntity imaginaerum$activeHitShip;

    @Unique
    private BlockHitResult imaginaerum$activeHit;
    @Unique
    @Nullable
    private Vec3 imaginaerum$positionBeforeShipHit;
    @Unique
    private Vec3 imaginaerum$plotDifference;
    @Shadow
    protected boolean inGround;
    @Inject(
            method = "onHitBlock",
            at = @At("HEAD")
    )
    private void imaginaerum$captureShipHitPosition(
            BlockHitResult hit,
            CallbackInfo ci
    ) {
        imaginaerum$positionBeforeShipHit = position();
    }
    @Unique
    private static final String IMAGINAERUM$NBT_KEY =
            "ImaginaerumShipsArrow";

    @Unique
    @Nullable
    private UUID imaginaerum$shipUUID;

    @Unique
    @Nullable
    private BlockPos imaginaerum$localBlock;

    @Unique
    @Nullable
    private Vec3 imaginaerum$localPosition;

    @Unique
    private float imaginaerum$localYaw;

    @Unique
    private float imaginaerum$localPitch;

    @Unique
    @Nullable
    private ShipEntity imaginaerum$shipReference;

    protected AbstractArrowMixin(EntityType<?> entityType, Level level) {
        super(entityType, level);
    }

    // ------------------------------------------------------------
    // 1. Обнаружение попадания в корабль
    // ------------------------------------------------------------
    @Inject(
            method = "onHitBlock",
            at = @At("TAIL")
    )
    private void imaginaerum$fixShipArrowPosition(
            BlockHitResult hit,
            CallbackInfo ci
    ) {
        if (imaginaerum$positionBeforeShipHit == null) {
            return;
        }

        ShipEntity ship = ShipProjectileRegistry.findShipForPlotBlock(
                level(),
                hit.getBlockPos()
        );

        if (ship == null || ship.getPlot() == null) {
            imaginaerum$positionBeforeShipHit = null;
            return;
        }

        // Вектор от начальной позиции стрелы до точки попадания.
        Vec3 difference = hit.getLocation()
                .subtract(imaginaerum$positionBeforeShipHit);

        if (difference.lengthSqr() < 1.0E-12) {
            difference = getDeltaMovement();
        }

        if (difference.lengthSqr() < 1.0E-12) {
            imaginaerum$positionBeforeShipHit = null;
            return;
        }

        // Небольшой отступ перед поверхностью блока.
        Vec3 nudge = difference.normalize().scale(0.05);

        // Стрела должна находиться непосредственно у точки попадания.
        Vec3 correctedPosition = hit.getLocation().subtract(nudge);

        // Переставляем стрелу в мировых координатах.
        setPos(
                correctedPosition.x,
                correctedPosition.y,
                correctedPosition.z
        );

        // Определяем локальный блок корабля.
        BlockPos localBlock = ship.getPlot().toLocal(
                hit.getBlockPos()
        );

        if (ship.getShipBlockState(localBlock).isAir()) {
            imaginaerum$positionBeforeShipHit = null;
            return;
        }

        // Сохраняем привязку к кораблю.
        imaginaerum$shipUUID = ship.getUUID();
        imaginaerum$shipReference = ship;
        imaginaerum$localBlock = localBlock.immutable();

        // Позиция уже исправлена, поэтому сохраняем именно её.
        imaginaerum$localPosition = ship.worldToLocal(
                correctedPosition
        );

        // Ориентация относительно корабля.
        imaginaerum$localYaw = Mth.wrapDegrees(
                getYRot() - ship.getShipYaw()
        );

        imaginaerum$localPitch = getXRot();

        System.out.println(
                "[ARROW SHIP SNAP] id=" + getId()
                        + " hit=" + hit.getLocation()
                        + " old=" + imaginaerum$positionBeforeShipHit
                        + " corrected=" + correctedPosition
                        + " local=" + imaginaerum$localPosition
                        + " inGround=" + inGround
        );

        imaginaerum$positionBeforeShipHit = null;
    }
    @Inject(
            method = "onHitBlock",
            at = @At("TAIL")
    )
    private void imaginaerum$attachToShip(
            BlockHitResult hit,
            CallbackInfo ci
    ) {

        if (!this.inGround) {
            return;
        }

        ShipEntity ship = ShipProjectileRegistry.findShipForPlotBlock(
                level(),
                hit.getBlockPos()
        );

        if (ship == null || ship.getPlot() == null) {
            return;
        }

        // Переводим координату блока из plot в локальные координаты.
        BlockPos localBlock = ship.getPlot().toLocal(
                hit.getBlockPos()
        );

        BlockState state = ship.getShipBlockState(localBlock);

        if (state.isAir()) {
            return;
        }

        // Не привязываем стрелу к блокам без коллизии.
        if (state.getCollisionShape(
                new ShipBlockGetter(ship),
                localBlock
        ).isEmpty()) {
            return;
        }

        // Запоминаем корабль.
        imaginaerum$shipUUID = ship.getUUID();
        imaginaerum$shipReference = ship;

        // Запоминаем блок, в который попала стрела.
        imaginaerum$localBlock = localBlock.immutable();

        // Запоминаем позицию стрелы относительно корабля.
        imaginaerum$localPosition = ship.worldToLocal(position());

        // Направление стрелы относительно поворота корабля.
        imaginaerum$localYaw = Mth.wrapDegrees(
                getYRot() - ship.getShipYaw()
        );

        imaginaerum$localPitch = getXRot();
        imaginaerum$activeHit = null;
        imaginaerum$activeHitShip = null;
        imaginaerum$plotDifference = null;
    }
    @Inject(
            method = "onHitBlock",
            at = @At("HEAD")
    )
    private void imaginaerum$prepareShipHit(
            BlockHitResult hit,
            CallbackInfo ci
    ) {
        imaginaerum$activeHit = hit;
        imaginaerum$plotDifference = null;

        imaginaerum$activeHitShip =
                ShipProjectileRegistry.findShipForPlotBlock(
                        level(),
                        hit.getBlockPos()
                );
    }

    // ------------------------------------------------------------
    // 2. Не позволяем ванильному shouldFall преждевременно
    //    освободить стрелу из-за того, что мировые координаты
    //    блока и координаты plot отличаются.
    // ------------------------------------------------------------

    @Inject(
            method = "shouldFall",
            at = @At("HEAD"),
            cancellable = true
    )
    private void imaginaerum$preventVanillaFall(
            CallbackInfoReturnable<Boolean> cir
    ) {

        if (imaginaerum$shipUUID != null) {
            cir.setReturnValue(false);
        }
    }
    @Inject(
            method = "onHitBlock",
            at = @At("HEAD")
    )
    private void imaginaerum$debugArrowHit(
            BlockHitResult hit,
            CallbackInfo ci
    ) {
        if (level().isClientSide) return;

        System.out.println(
                "[ARROW HIT] id=" + getId()
                        + " position=" + position()
                        + " hitLocation=" + hit.getLocation()
                        + " block=" + hit.getBlockPos()
                        + " inGround=" + inGround
                        + " state=" + level().getBlockState(hit.getBlockPos())
        );
    }
    @Inject(
            method = "onHitBlock",
            at = @At("TAIL")
    )
    private void imaginaerum$debugArrowHitEnd(
            BlockHitResult hit,
            CallbackInfo ci
    ) {
        if (level().isClientSide) return;

        System.out.println(
                "[ARROW HIT END] id=" + getId()
                        + " position=" + position()
                        + " inGround=" + inGround
                        + " velocity=" + getDeltaMovement()
        );
    }
    // ------------------------------------------------------------
    // 3. Следим за кораблём
    // ------------------------------------------------------------

    @Inject(
            method = "tick",
            at = @At("TAIL")
    )
    private void imaginaerum$followShip(
            CallbackInfo ci
    ) {

        if (imaginaerum$shipUUID == null
                || imaginaerum$localBlock == null
                || imaginaerum$localPosition == null) {
            return;
        }

        ShipEntity ship = imaginaerum$shipReference;

        // Корабль мог выгрузиться.
        if (ship != null && ship.isRemoved()) {

            Entity.RemovalReason reason = ship.getRemovalReason();

            if (reason != null && reason.shouldDestroy()) {
                imaginaerum$releaseFromShip(ship);
                return;
            }

            // Обычная выгрузка. Пробуем найти корабль после загрузки.
            imaginaerum$shipReference = null;
            ship = null;
        }

        if (ship == null) {
            ship = ShipProjectileRegistry.getShip(
                    level(),
                    imaginaerum$shipUUID
            );
        }

        // Корабль ещё не появился в загруженном мире.
        // Сохраняем привязку до его загрузки.
        if (ship == null) {
            return;
        }

        imaginaerum$shipReference = ship;

        if (!this.inGround || ship.getPlot() == null) {
            imaginaerum$releaseFromShip(ship);
            return;
        }

        // --------------------------------------------------------
        // Проверяем, существует ли блок, в который попала стрела.
        // --------------------------------------------------------

        BlockState state = ship.getShipBlockState(
                imaginaerum$localBlock
        );

        if (state.isAir()
                || state.getCollisionShape(
                new ShipBlockGetter(ship),
                imaginaerum$localBlock
        ).isEmpty()) {

            imaginaerum$releaseFromShip(ship);
            return;
        }

        // --------------------------------------------------------
        // Пересчитываем положение стрелы с учётом позиции корабля
        // и его текущего yaw.
        // --------------------------------------------------------

        Vec3 worldPosition = ship.localToWorld(
                imaginaerum$localPosition
        );

        setPos(
                worldPosition.x,
                worldPosition.y,
                worldPosition.z
        );

        setYRot(Mth.wrapDegrees(
                ship.getShipYaw() + imaginaerum$localYaw
        ));

        setXRot(imaginaerum$localPitch);
    }

    // ------------------------------------------------------------
    // 4. Освобождение стрелы, если блок уничтожен
    // ------------------------------------------------------------

    @Unique
    private void imaginaerum$releaseFromShip(@Nullable ShipEntity ship) {

        if (ship != null && imaginaerum$localPosition != null) {

            Vec3 worldPosition = ship.localToWorld(
                    imaginaerum$localPosition
            );

            setPos(
                    worldPosition.x,
                    worldPosition.y,
                    worldPosition.z
            );

            /*
             * Передаём стреле скорость корабля:
             * линейную и вращательную.
             */

            double yawDelta = Math.toRadians(
                    Mth.wrapDegrees(
                            ship.getShipYaw() - ship.getShipYawO()
                    )
            );

            Vec3 radius = worldPosition.subtract(
                    new Vec3(ship.getX(), ship.getY(), ship.getZ())
            );

            Vec3 angularVelocity = new Vec3(
                    -radius.z * yawDelta,
                    0.0,
                    radius.x * yawDelta
            );

            Vec3 shipVelocity = ship.getDeltaMovement()
                    .add(angularVelocity);

            setDeltaMovement(
                    getDeltaMovement().add(shipVelocity)
            );
        }

        this.inGround = false;

        imaginaerum$shipUUID = null;
        imaginaerum$shipReference = null;
        imaginaerum$localBlock = null;
        imaginaerum$localPosition = null;
    }

    // ------------------------------------------------------------
    // 5. Сохранение привязки стрелы в NBT
    // ------------------------------------------------------------

    @Inject(
            method = "addAdditionalSaveData",
            at = @At("TAIL")
    )
    private void imaginaerum$saveShipBinding(
            CompoundTag tag,
            CallbackInfo ci
    ) {

        if (imaginaerum$shipUUID == null
                || imaginaerum$localBlock == null
                || imaginaerum$localPosition == null) {
            return;
        }

        CompoundTag data = new CompoundTag();

        data.putUUID("Ship", imaginaerum$shipUUID);
        data.putLong("Block", imaginaerum$localBlock.asLong());

        data.putDouble("X", imaginaerum$localPosition.x);
        data.putDouble("Y", imaginaerum$localPosition.y);
        data.putDouble("Z", imaginaerum$localPosition.z);

        data.putFloat("Yaw", imaginaerum$localYaw);
        data.putFloat("Pitch", imaginaerum$localPitch);

        tag.put(IMAGINAERUM$NBT_KEY, data);
    }

    @Inject(
            method = "readAdditionalSaveData",
            at = @At("TAIL")
    )
    private void imaginaerum$loadShipBinding(
            CompoundTag tag,
            CallbackInfo ci
    ) {

        if (!tag.contains(IMAGINAERUM$NBT_KEY, Tag.TAG_COMPOUND)) {
            return;
        }

        CompoundTag data = tag.getCompound(IMAGINAERUM$NBT_KEY);

        if (!data.hasUUID("Ship")) {
            return;
        }

        imaginaerum$shipUUID = data.getUUID("Ship");

        imaginaerum$localBlock = BlockPos.of(
                data.getLong("Block")
        );

        imaginaerum$localPosition = new Vec3(
                data.getDouble("X"),
                data.getDouble("Y"),
                data.getDouble("Z")
        );

        imaginaerum$localYaw = data.getFloat("Yaw");
        imaginaerum$localPitch = data.getFloat("Pitch");

        imaginaerum$shipReference = null;
    }
}