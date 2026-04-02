package org.valkyrienskies.core.api.ships

import org.valkyrienskies.core.api.VsBeta
import org.valkyrienskies.core.api.world.PhysLevel
import org.valkyrienskies.core.api.events.PhysTickEvent
import org.valkyrienskies.core.api.util.PhysTickOnly

/**
 * Interface base for attachments that want to listen to the **Physics Tick**. Provides additional information over something listening to the [PhysTickEvent] related to the ship it's attached to.
 *
 * Can be used to safely apply forces to a ship.
 *
 * @see [PhysShip]
 * @see [PhysLevel]
 *
 * @author Potato
 */
@OptIn(VsBeta::class, PhysTickOnly::class)
interface ShipPhysicsListener {

    /**
     * Called every physics tick.
     *
     * @param physShip The ship in the physics pipeline stage, use this for computing forces.
     * @param physLevel The physics world, containing information about the current state of the physics simulation. IE. Ships, Constraints, etc.
     *
     * @see [PhysShip]
     * @see [PhysLevel]
     */
    fun physTick(physShip: PhysShip, physLevel: PhysLevel)

    /**
     * Called every physics tick.
     *
     * @param physShip The ship in the physics pipeline stage, use this for computing forces.
     * @param physLevel The physics world, containing information about the current state of the physics simulation. IE. Ships, Constraints, etc.
     * @param delta The time since the last physics tick, in milliseconds.
     *
     * @see [PhysShip]
     * @see [PhysLevel]
     */

    fun physTick(physShip: PhysShip, physLevel: PhysLevel, delta: Double) {
        physTick(physShip, physLevel)
    }
}
