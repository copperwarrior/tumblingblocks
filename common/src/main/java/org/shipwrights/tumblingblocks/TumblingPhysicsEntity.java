package org.shipwrights.tumblingblocks;

import org.valkyrienskies.core.internal.physics.PhysicsEntityServer;

import javax.annotation.Nullable;

/**
 * Implemented by entities (via mixin) that are directly registered with VS2's physics simulation.
 */
public interface TumblingPhysicsEntity {

    /** Server-side physics handle; null on the client or before the entity enters the world. */
    @Nullable
    PhysicsEntityServer tumblingBlocks$getPhysicsEntityServer();

    /**
     * True when physics is active. Works on both sides: server has a non-null PhysicsEntityServer;
     * client checks whether the ship ID has been synced via entity data (VSPhysicsEntity pattern).
     */
    boolean tumblingBlocks$isPhysicsActive();

    void tumblingBlocks$onLerpTo(double x, double y, double z);

    /**
     * Called by EntityMixin on setLevelCallback — the same hook VSPhysicsEntity uses.
     * If leavingWorld is false: create the VS2 physics entity.
     * If leavingWorld is true:  delete it.
     */
    void tumblingBlocks$onSetLevelCallback(boolean leavingWorld);

    /**
     * The VS2 ship ID for this physics entity, used client-side to look up
     * {@code VsiClientShipWorld.getPhysEntityClientRenderTransform}.
     * Returns -1 when physics is not active.
     */
    long tumblingBlocks$getPhysicsShipId();

    /**
     * Physics rotation quaternion XYZ components, synced to the client via entity data.
     * W is reconstructed from the unit-quaternion constraint: w = sqrt(max(0, 1-x²-y²-z²)).
     * Used as a fallback when the VS2 client render transform is unavailable.
     */
    float tumblingBlocks$getRotX();
    float tumblingBlocks$getRotY();
    float tumblingBlocks$getRotZ();

    /** VS2 mass of this physics entity in kg, used to scale impulses correctly. */
    double tumblingBlocks$getMass();

    /**
     * Called server-side by EntityMixin when vanilla calls setDeltaMovement(Vec3) while physics is
     * active. Internally tracks the phantom deltaMovement and only forwards significant deltas
     * (impulses from explosions, knockback, etc.) to the VS2 physics engine.
     */
    void tumblingBlocks$onVanillaSetDeltaMovement(double x, double y, double z);

    /**
     * Returns true while the entity's own tickLerp is calling setPos, so the EntityMixin
     * setPos intercept can pass those calls through. All other setPos calls on the client
     * (VS2 PacketEntityShipMotion snap, drag delta, teleporting-with-no-step snap, etc.)
     * are cancelled when physics is active to prevent external code from overriding our
     * physics-driven position.
     */
    boolean tumblingBlocks$isOwnSetPos();
}
