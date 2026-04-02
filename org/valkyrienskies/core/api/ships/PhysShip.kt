package org.valkyrienskies.core.api.ships

import org.jetbrains.annotations.ApiStatus.Experimental
import org.joml.Matrix3dc
import org.joml.Vector3d
import org.joml.Vector3dc
import org.valkyrienskies.core.api.VsBeta
import org.valkyrienskies.core.api.events.PhysTickEvent
import org.valkyrienskies.core.api.util.PhysTickOnly
import org.valkyrienskies.core.api.world.PhysLevel

/**
 * # PhysShip
 *
 * A ship as represented in the physics engine. For use on the Physics Thread.
 *
 * Do not store/access references to PhysShips on the Game Thread, as they may be removed by the Physics Thread and therefore are **not** thread-safe.
 *
 * PhysShips are accessible through [PhysLevel.getShipById], or when provided by a [ShipPhysicsListener] attachment. Using the internal api and casing PhysLevel to VsiPhysLevel, you can also
 * get a map of all PhysShips and their IDs.
 *
 * ## Force and Torque Application
 * To apply forces or torques to a body, call the force application methods on its [PhysShip] from the physics thread. See [ShipPhysicsListener] and [PhysTickEvent].
 *
 * ### Body, Model, and World Space
 *
 * There are three spaces which forces and torques can be applied in,
 *
 * #### Body Space
 * The '**Body**' space is relative to the [PhysShip]'s Center of Mass, with no transforms applied. This means that the origin of (0,0,0) is located at the ship's Center of Mass,
 * and no rotations or scaling have to be accounted for when applying forces/torques.
 *
 * You can also think of the a position in Body Space as an "offset" from the Center of Mass. For example, applying a force at (10, 0, 0) would be 10 blocks on the X axis away from the Center of Mass.
 *
 * This space is the 'raw' method of force application, meaning that no transforms are applied within VS Core before these forces/torques are sent to the engine.
 *
 * #### Model Space
 * The '**Model**' space takes in a global-grid coordinate, but should be one from in the shipyard, then translates that to a COM offset / local-space force behind the scenes for you.
 *
 * Everything in Model space is where Minecraft reports it to be when you hover over it (in F3), and where blocks are actually located when a ship is assembled.
 *
 * This space is most useful for block-based force appliers, such as a thruster on a ship, allowing them to apply forces without transforms or additional math by using their own position.
 *
 * A note: If you give a non-shipyard coordinate, such as (20, 5, 30), that will be **very** far offset from the COM, and will mostt likely fling your ship wildly. For that, use World Space instead.
 *
 * #### World Space
 * The '**World**' space also takes in a global-grid coordinate, but is translated to the shipyard before being offset from the COM. This means that if your ship is nearby (20, 5, 30), and you apply a force at (20, 5, 30), it will be nearby your ships COM and (hopefully) not fling it unexpectedly. In world space all positions, directions, and magnitudes are relative to the world-grid, and are moved to the shipyard for you.
 *
 * This space is most useful for external sources of force being applied to a ship, such as a fan's airstream, that aren't located in the ship's space or relative to it in any way. It is also useful for a balloon or similar force applier that should invariantly apply a force upwards against gravity.
 *
 * ### Usage
 *
 * @see [PhysLevel]
 */
@OptIn(VsBeta::class)
@PhysTickOnly
interface PhysShip : Ship {

    /**
     * Whether this ship is set as a Kinematic body rather than a Dynamic.
     *
     * Kinematic actors do not report continuous collision events, and do not move without a Kinematic Target.
     * They can still collide with Dynamic bodies.
     */
    var isStatic: Boolean

    /**
     * The buoyant factor of this ship.
     */
    @get:Experimental @set:Experimental
    var buoyantFactor: Double

    /**
     * Whether this ship should experience drag in fluids such as when floating in water.
     */
    @get:Experimental @set:Experimental
    var doFluidDrag: Boolean

    /**
     * The mass of this body, in kg, with scaling applied.
     */
    val mass: Double

    /**
     * The center of mass of this body, in model-space.
     */
    @get:Experimental
    val centerOfMass: Vector3dc

    /**
     * The moment of inertia tensor for this body, in model-space,
     * with scaling applied.
     */
    val momentOfInertia: Matrix3dc

    /**
     * The relative amount of blocks colliding with water (or other fluids), from 0 to 1.
     *
     * For example, a single block half in the water will have a liquidOverlap of 0.5.
     *
     * This value is only updated after each physics tick.
     */
    @get:Experimental
    val liquidOverlap: Double

    /**
     * Returns true if this PhysShip is sleeping, meaning it has stopped moving and Krunch is no longer simulating
     * physics on it.
     */
    @get:Experimental
    val isSleeping: Boolean

//    @Deprecated("sussy")
//    val physicsWorld: PhysicsWorld

    /// SECTION : FORCE / TORQUE APPLICATION

    /**
     * Applies a force in World Space to a ship at a World Space position. A World Space force is independent of the ship's transform, and is always global; for example, up in World Space
     * is ALWAYS (0, 1, 0) (as in, towards the sky), regardless of the ship's orientation.
     *
     * @param forceInWorld The force vector in World Space.
     * @param posInWorld The position in World Space where the force is applied. Defaults to the ship's center of mass in World Space.
     */
    fun applyWorldForce(forceInWorld: Vector3dc, posInWorld: Vector3dc = kinematics.position)
    /**
     * Applies a torque in World Space to a ship at a World Space position. A World Space torque is independent of the ship's transform, and is always global; for example, up in World Space
     * is ALWAYS (0, 1, 0) (as in, towards the sky), regardless of the ship's orientation.
     *
     * @param torqueInWorld The force vector in World Space.
     */
    fun applyWorldTorque(torqueInWorld: Vector3dc)


    /**
     * Applies a force in Model Space to a ship at a Model Space position. A Model Space force is relative to the ship's transform, meaning that it rotates and scales with the ship; for example,
     * a ship rotated on its side applying a force pointing to (0, 1, 0) in Model Space would be **perpendicular** to World Space up.
     *
     * This is useful for a Thruster or similar block that should apply a force relative to the ship's orientation.
     *
     * @param forceInShip The force vector in Model Space.
     * @param posInShip The position in Model Space where the force is applied. Defaults to the ship's center of mass in Model Space.
     */
    fun applyModelForce(forceInShip: Vector3dc, posInShip: Vector3dc = kinematics.positionInModel)
    /**
     * Applies a torque in Model Space to a ship at a Model Space position. A Model Space torque is relative to the ship's transform, meaning that it rotates and scales with the ship.
     *
     * @param torqueInShip The torque vector in Model Space.
     * @param posInShip The position in Model Space where the torque is applied. Defaults to the ship's center of mass in Model Space.
     */
    fun applyModelTorque(torqueInShip: Vector3dc)
    /**
     * Applies a force in World Space to a ship at a Model Space position. A World Space force is independent of the ship's transform, and is always global; for example, up in World Space
     * is ALWAYS (0, 1, 0) (as in, towards the sky), regardless of the ship's orientation.
     *
     * This is useful for a balloon or similar block that should apply a force relative to the world, such as always pushing up against gravity.
     *
     * @param forceInWorld The force vector in World Space.
     * @param posInShip The position in Model Space where the force is applied. Defaults to the ship's center of mass in Model Space.
     */
    fun applyWorldForceToModelPos(forceInWorld: Vector3dc, posInShip: Vector3dc = kinematics.positionInModel)

    /**
     * Applies a force in Body Space to a ship at a Body Space position. A Body Space force is positionally relative to the ship's Center of Mass, and applies relative to the ship's transform, meaning that it rotates and scales with the ship.
     *
     * @param forceInBody The force vector in Body Space.
     * @param posInBody The position in Body Space where the force is applied. Defaults to (0,0,0), the ship's center of mass.
     */
    fun applyBodyForce(forceInBody: Vector3dc, posInBody: Vector3dc = Vector3d())
    /**
     * Applies a torque in Body Space to a ship at a Body Space position. A Body Space torque is positionally relative to the ship's Center of Mass, and applies relative to the ship's transform, meaning that it rotates and scales with the ship.
     *
     * @param torqueInBody The force vector in Body Space.
     * @param posInBody The position in Body Space where the force is applied. Defaults to (0,0,0), the ship's center of mass.
     */
    fun applyBodyTorque(torqueInBody: Vector3dc)
    /**
     * Applies a force in World Space to a ship at a Body Space position. A World Space force is independent of the ship's transform, and is always global; for example, up in World Space
     * is ALWAYS (0, 1, 0) (as in, towards the sky), regardless of the ship's orientation.
     *
     * @param forceInWorld The force vector in World Space.
     * @param posInBody The position in Body Space where the force is applied. Defaults to (0,0,0), the ship's center of mass.
     */
    fun applyWorldForceToBodyPos(forceInWorld: Vector3dc, posInBody: Vector3dc = Vector3d())


    /// SECTION: OLD FORCE METHODS
    /**
     * Applies a force to the ship's Center of Mass that changes relative to its rotation.
     *
     * For example, a propeller block could use this function to apply a force that correctly updates with the ship's rotation as the plane flies.
     *
     * @param force is a vector defining the untransformed direction and magnitude of the force applied.
     *
     * @see applyInvariantForce
     */
    @Deprecated("Use applyModelForce or applyBodyForce instead", ReplaceWith("applyBodyForce(force, posInBody)"))
    fun applyRotDependentForce(force: Vector3dc)

    /**
     * Applies a force to the ship's Center of Mass that does not change relative to its rotation.
     *
     * For example, a block that applies a constant force in the same direction, like some form of balloon, could use this function.
     *
     * @param force is a vector defining the untransformed direction and magnitude of the force applied.
     *
     * @see applyRotDependentForce
     */
    @Deprecated("Use applyWorldForce instead", ReplaceWith("applyWorldForce(force, posInWorld)"))
    fun applyInvariantForce(force: Vector3dc)

    /**
     * Applies a force to a position on a ship relative to its Center of Mass that changes relative to its rotation.
     *
     * For example, a propeller block could use this function to apply a force that correctly updates with the ship's rotation as the plane flies.
     *
     * @param force is a vector defining the untransformed direction and magnitude of the force applied.
     * @param pos is the position the force is applied to relative to the ship's center of mass.
     *
     * @see applyInvariantForceToPos
     */
    @Deprecated("Use applyModelForce or applyBodyForce instead", ReplaceWith("applyBodyForce(force, pos)"))
    fun applyRotDependentForceToPos(force: Vector3dc, pos: Vector3dc)

    /**
     * Applies a force to a position on a ship relative to its Center of Mass that does not change relative to its rotation.
     *
     * For example, a block that applies a constant force in the same direction, like some form of balloon, could use this function.
     *
     * @param force is a vector defining the untransformed direction and magnitude of the force applied.
     * @param pos is the position the force is applied to relative to the ship's center of mass.
     *
     * @see applyRotDependentForceToPos
     */
    @Deprecated("Use applyWorldForce instead", ReplaceWith("applyWorldForce(force, pos)"))
    fun applyInvariantForceToPos(force: Vector3dc, pos: Vector3dc)

    /**
     * Applies a torque relative to the ship's Center of Mass that changes relative to its rotation.
     *
     * @see applyInvariantTorque
     */
    @Deprecated("Use applyModelTorque or applyBodyTorque instead", ReplaceWith("applyBodyTorque(torque)"))
    fun applyRotDependentTorque(torque: Vector3dc)

    /**
     * Applies a torque relative to the ship's Center of Mass that does not change relative to its rotation.
     *
     * @see applyRotDependentTorque
     */
    @Deprecated("Use applyWorldTorque instead", ReplaceWith("applyWorldTorque(torque)"))
    fun applyInvariantTorque(torque: Vector3dc)
}
