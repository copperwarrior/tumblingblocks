package org.shipwrights.vskinematics;

/**
 * Implemented by entities (via mixin) that are directly registered with VS2's physics simulation.
 */
public interface VSKinematicsPhysicsEntity {

    /**
     * True when physics is active. Works on both sides: server has a non-null PhysicsEntityServer;
     * client checks whether the ship ID has been synced via entity data (VSPhysicsEntity pattern).
     */
    boolean vsKinematics$isPhysicsActive();

    void vsKinematics$onLerpTo(double x, double y, double z);

    // Same hook VSPhysicsEntity uses — VS2's physics thread locks are held during tick() so
    // creating/deleting physics entities there risks deadlock.
    void vsKinematics$onSetLevelCallback(boolean leavingWorld);

    long vsKinematics$getPhysicsShipId();

    // W reconstructed from unit-quaternion constraint: w = sqrt(max(0, 1-x²-y²-z²)).
    float vsKinematics$getRotX();
    float vsKinematics$getRotY();
    float vsKinematics$getRotZ();

    void vsKinematics$onVanillaSetDeltaMovement(double x, double y, double z);

    /**
     * Returns true while the entity's own tickLerp is calling setPos, so the EntityMixin
     * setPos intercept can pass those calls through. All other setPos calls on the client
     * (VS2 PacketEntityShipMotion snap, drag delta, teleporting-with-no-step snap, etc.)
     * are cancelled when physics is active to prevent external code from overriding our
     * physics-driven position.
     */
    boolean vsKinematics$isOwnSetPos();
}
