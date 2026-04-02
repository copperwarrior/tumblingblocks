package org.shipwrights.tumblingblocks;

import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.PhysShip;
import org.valkyrienskies.core.api.ships.ShipPhysicsListener;
import org.valkyrienskies.core.api.world.PhysLevel;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Physics-thread listener for bubble column and flowing water forces.
 *
 * Bubble column state: 0 = inactive, 1 = upward column, -1 = downward column.
 * Water flow: waterFlowX/Z — flow direction from FluidState.getFlow(), (0,0) when not in water.
 * All fields are set from the game thread and read from the physics thread.
 *
 * Uses a proportional force controller for both:
 *   Bubble column: F_y = mass * (g + clamp(k * (V_target - V_y), ...))
 *   Water flow:    F_xz = mass * clamp(k * (V_target_xz - V_xz), ...)
 */
public class BubbleColumnListener implements ShipPhysicsListener {

    public final AtomicInteger state = new AtomicInteger(0);

    /** Incremented every physics tick. Used to measure actual physics-simulated time. */
    public final java.util.concurrent.atomic.AtomicLong physicsTicks = new java.util.concurrent.atomic.AtomicLong(0);

    // Water flow direction in world space, set each game tick from FluidState.getFlow().
    // Magnitude is 0–1; (0,0) means not in flowing water.
    public volatile float waterFlowX = 0.0f;
    public volatile float waterFlowZ = 0.0f;

    private static final double GRAVITY    = 10.0;  // VS2 default gravity magnitude (m/s²)
    private static final double TARGET_UP  = 14.0;  // 0.7 blocks/tick * 20 (m/s)
    private static final double TARGET_DOWN = -6.0; // vanilla downward cap * 20

    // Bubble column proportional gain — large enough to reach terminal in ~0.7s from rest.
    private static final double GAIN      = 2.0;
    private static final double MAX_ACCEL = 20.0;
    private static final double MAX_DECEL = 10.0;

    // Water flow: target ~1.4 m/s (vanilla terminal ≈ 0.07 blocks/tick * 20) per unit of flow.
    private static final double WATER_TARGET_SPEED = 1.4;
    private static final double WATER_GAIN         = 2.0;
    private static final double WATER_MAX_ACCEL    = 5.0;

    @Override
    public void physTick(PhysShip physShip, PhysLevel physLevel) {
        physicsTicks.incrementAndGet();
        double mass = physShip.getMass();

        // Bubble column vertical force
        int s = state.get();
        if (s != 0) {
            double targetVel = (s > 0) ? TARGET_UP : TARGET_DOWN;
            double velY  = physShip.getVelocity().y();
            double error = targetVel - velY;

            double netAccel = GAIN * error;
            if (netAccel > MAX_ACCEL)  netAccel = MAX_ACCEL;
            if (netAccel < -MAX_DECEL) netAccel = -MAX_DECEL;

            physShip.applyWorldForceToBodyPos(
                new Vector3d(0.0, mass * (GRAVITY + netAccel), 0.0), new Vector3d());
        }

        // Flowing water horizontal force
        float wx = waterFlowX;
        float wz = waterFlowZ;
        if (wx != 0.0f || wz != 0.0f) {
            double velX = physShip.getVelocity().x();
            double velZ = physShip.getVelocity().z();

            double accelX = WATER_GAIN * (wx * WATER_TARGET_SPEED - velX);
            double accelZ = WATER_GAIN * (wz * WATER_TARGET_SPEED - velZ);
            if (accelX >  WATER_MAX_ACCEL) accelX =  WATER_MAX_ACCEL;
            if (accelX < -WATER_MAX_ACCEL) accelX = -WATER_MAX_ACCEL;
            if (accelZ >  WATER_MAX_ACCEL) accelZ =  WATER_MAX_ACCEL;
            if (accelZ < -WATER_MAX_ACCEL) accelZ = -WATER_MAX_ACCEL;

            physShip.applyWorldForceToBodyPos(
                new Vector3d(mass * accelX, 0.0, mass * accelZ), new Vector3d());
        }
    }
}
