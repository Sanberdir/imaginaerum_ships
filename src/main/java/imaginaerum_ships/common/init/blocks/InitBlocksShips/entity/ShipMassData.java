
package imaginaerum_ships.common.init.blocks.InitBlocksShips.entity;

import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;

import org.joml.Matrix3d;
import org.joml.Matrix3dc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

public final class ShipMassData implements MassData {

    // Одинаковая условная масса для любого корабля.
    public static final double SHIP_MASS = 1000.0;

    // Одинаковая инерция по всем трём осям.
    public static final double SHIP_INERTIA = 1000.0;

    private final double inverseMass;

    private final Matrix3d inertiaTensor;
    private final Matrix3d inverseInertiaTensor;

    private final Vector3d centerOfMass;

    public ShipMassData(BoundingBox3ic bounds) {

        this.inverseMass = 1.0 / SHIP_MASS;

        this.inertiaTensor = new Matrix3d()
                .identity()
                .scale(SHIP_INERTIA);

        this.inverseInertiaTensor = new Matrix3d()
                .identity()
                .scale(1.0 / SHIP_INERTIA);

        // Геометрический центр всей конструкции.
        this.centerOfMass = new Vector3d(
                (bounds.minX() + bounds.maxX() + 1.0) * 0.5,
                (bounds.minY() + bounds.maxY() + 1.0) * 0.5,
                (bounds.minZ() + bounds.maxZ() + 1.0) * 0.5
        );
    }

    @Override
    public double getMass() {
        return SHIP_MASS;
    }

    @Override
    public double getInverseMass() {
        return inverseMass;
    }

    @Override
    public Matrix3dc getInertiaTensor() {
        return inertiaTensor;
    }

    @Override
    public Matrix3dc getInverseInertiaTensor() {
        return inverseInertiaTensor;
    }

    @Override
    public Vector3dc getCenterOfMass() {
        return centerOfMass;
    }
}
