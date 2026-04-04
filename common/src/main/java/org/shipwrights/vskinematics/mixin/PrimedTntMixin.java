package org.shipwrights.vskinematics.mixin;

import org.shipwrights.vskinematics.BubbleColumnListener;
import org.shipwrights.vskinematics.VSKinematicsConfig;
import org.shipwrights.vskinematics.VSKinematicsPhysicsEntity;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.Level;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.valkyrienskies.core.internal.physics.PhysicsEntityData;
import org.valkyrienskies.core.internal.physics.PhysicsEntityServer;
import org.valkyrienskies.core.internal.physics.VSBoxCollisionShapeData;
import org.valkyrienskies.core.internal.world.VsiServerShipWorld;
import org.valkyrienskies.core.internal.physics.RigidBodyDefaults;
import org.valkyrienskies.mod.common.BlockStateInfo;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.ValkyrienSkiesMod;
import org.valkyrienskies.mod.common.config.VSGameConfig;
import net.minecraft.world.level.block.Blocks;
import org.shipwrights.vskinematics.VSKinematicsPhysicsUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;

/**
 * The vanilla tick is NOT cancelled so fuse countdown and explosion run normally.
 * isNoGravity() returns true (entity-data check) on both sides so vanilla does not
 * accumulate gravity in deltaMovement.
 */
@Mixin(PrimedTnt.class)
public abstract class PrimedTntMixin extends Entity implements VSKinematicsPhysicsEntity {

    @Unique private static final Logger LOGGER = LoggerFactory.getLogger("vs_kinematics");

    // Cached mass lookup — TNT always uses the same block state, so compute once.
    @Unique private static double vsKinematics$cachedTntMass = Double.NaN;

    @Unique
    private static final EntityDataAccessor<String> SHIP_ID_ACCESSOR =
        SynchedEntityData.defineId(PrimedTnt.class, EntityDataSerializers.STRING);

    @Unique
    private static final EntityDataAccessor<Float> ROTATION_X_ACCESSOR =
        SynchedEntityData.defineId(PrimedTnt.class, EntityDataSerializers.FLOAT);
    @Unique
    private static final EntityDataAccessor<Float> ROTATION_Y_ACCESSOR =
        SynchedEntityData.defineId(PrimedTnt.class, EntityDataSerializers.FLOAT);
    @Unique
    private static final EntityDataAccessor<Float> ROTATION_Z_ACCESSOR =
        SynchedEntityData.defineId(PrimedTnt.class, EntityDataSerializers.FLOAT);

    @Unique private static final int    CLIENT_INTERP_STEPS = 3;
    // Box side length — slightly under 1 block to avoid precision-induced initial velocity.
    @Unique private static final double BOX_SIDE = 0.98;
    @Unique private static final double BOX_HALF = BOX_SIDE / 2.0;

    @Unique @Nullable private PhysicsEntityData  vsKinematics$physicsEntityData   = null;
    @Unique @Nullable private PhysicsEntityServer vsKinematics$physicsEntityServer = null;

    @Unique @Nullable private Vector3d vsKinematics$lerpTarget  = null;
    @Unique private int                vsKinematics$lerpSteps   = 0;
    @Unique private boolean            vsKinematics$ownSetPos   = false;
    @Unique private double             vsKinematics$mass       = 0.0;

    @Unique private double             vsKinematics$phantomDx  = 0.0;
    @Unique private double             vsKinematics$phantomDy  = 0.0;
    @Unique private double             vsKinematics$phantomDz  = 0.0;

    @Unique private boolean            vsKinematics$suppressVelocityForce = false;

    @Unique @Nullable private BubbleColumnListener vsKinematics$bubbleListener = null;

    public PrimedTntMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public boolean vsKinematics$isOwnSetPos() { return vsKinematics$ownSetPos; }

    @Override
    public boolean vsKinematics$isPhysicsActive() {
        return !this.entityData.get(SHIP_ID_ACCESSOR).isEmpty();
    }

    @Override
    public void vsKinematics$onLerpTo(double x, double y, double z) {
        vsKinematics$lerpTarget = new Vector3d(x, y, z);
        vsKinematics$lerpSteps  = CLIENT_INTERP_STEPS;
    }

    @Override
    public long vsKinematics$getPhysicsShipId() {
        String s = this.entityData.get(SHIP_ID_ACCESSOR);
        return s.isEmpty() ? -1L : Long.parseLong(s);
    }

    @Override public float vsKinematics$getRotX() { return this.entityData.get(ROTATION_X_ACCESSOR); }
    @Override public float vsKinematics$getRotY() { return this.entityData.get(ROTATION_Y_ACCESSOR); }
    @Override public float vsKinematics$getRotZ() { return this.entityData.get(ROTATION_Z_ACCESSOR); }

    @Override
    public void vsKinematics$onSetLevelCallback(boolean leavingWorld) {
        if (this.level() == null || this.level().isClientSide()) return;

        ServerLevel serverLevel = (ServerLevel) this.level();

        if (!leavingWorld && vsKinematics$physicsEntityServer == null && VSKinematicsConfig.tntPhysicsEnabled) {
            vsKinematics$createPhysicsEntity(serverLevel);
        } else if (leavingWorld && vsKinematics$physicsEntityData != null) {
            try {
                VsiServerShipWorld shipWorld = VSGameUtilsKt.getShipObjectWorld(serverLevel);
                shipWorld.deletePhysicsEntity(vsKinematics$physicsEntityData.getShipId());
            } catch (Exception e) {
                // Ignore: world may already be unloading
            }
            vsKinematics$physicsEntityServer = null;
            vsKinematics$physicsEntityData   = null;
            this.entityData.set(SHIP_ID_ACCESSOR, "");
        }
    }

    @Inject(at = @At("TAIL"), method = "defineSynchedData")
    private void vsKinematics$defineSynchedData(CallbackInfo ci) {
        this.entityData.define(SHIP_ID_ACCESSOR, "");
        this.entityData.define(ROTATION_X_ACCESSOR, 0.0f);
        this.entityData.define(ROTATION_Y_ACCESSOR, 0.0f);
        this.entityData.define(ROTATION_Z_ACCESSOR, 0.0f);
    }

    @Override
    public boolean isNoGravity() {
        return vsKinematics$isPhysicsActive() || super.isNoGravity();
    }

    @Inject(at = @At("HEAD"), method = "tick")
    private void vsKinematics$onTickHead(CallbackInfo ci) {
        if (this.level().isClientSide()) {
            vsKinematics$tickLerp();
        }
    }

    @Inject(at = @At("TAIL"), method = "tick")
    private void vsKinematics$onTickTail(CallbackInfo ci) {
        if (this.level().isClientSide() || vsKinematics$physicsEntityServer == null) return;
        if (!this.isAlive()) return;

        var transform = vsKinematics$physicsEntityServer.getShipTransform();
        var pos = transform.getPosition();
        this.setPos(pos.x(), pos.y() - BOX_HALF, pos.z());

        var q = transform.getRotation();
        this.entityData.set(ROTATION_X_ACCESSOR, (float) q.x());
        this.entityData.set(ROTATION_Y_ACCESSOR, (float) q.y());
        this.entityData.set(ROTATION_Z_ACCESSOR, (float) q.z());

        VSKinematicsPhysicsUtils.updateBubbleColumnState((ServerLevel) this.level(), this.blockPosition(), vsKinematics$bubbleListener);
        VSKinematicsPhysicsUtils.updateWaterFlowState((ServerLevel) this.level(), this.blockPosition(), vsKinematics$bubbleListener);

        vsKinematics$suppressVelocityForce = true;
        tryCheckInsideBlocks();
        vsKinematics$suppressVelocityForce = false;
    }

    @Unique
    private void vsKinematics$tickLerp() {
        // Primary path: VS2 sends UDP_PHYS_ENTITY_TRANSFORM every other physics frame.
        // FallingBlockEntity/PrimedTnt updateInterval=20 means vanilla packets arrive once
        // per second; the VS2 client render transform is far more current.
        var vsTransform = VSKinematicsPhysicsUtils.getClientRenderTransform(vsKinematics$getPhysicsShipId());
        if (vsTransform != null) {
            var pos = vsTransform.getPosition();
            vsKinematics$ownSetPos = true;
            try {
                setPos(pos.x(), pos.y() - BOX_HALF, pos.z());
            } finally {
                vsKinematics$ownSetPos = false;
            }
            vsKinematics$lerpSteps = 0;
            return;
        }
        // Fallback: lerp toward the last lerpTo target (20-tick vanilla/VS2 packet cadence).
        if (vsKinematics$lerpSteps <= 0 || vsKinematics$lerpTarget == null) return;
        vsKinematics$ownSetPos = true;
        try {
            if (vsKinematics$lerpSteps == 1) {
                setPos(vsKinematics$lerpTarget.x, vsKinematics$lerpTarget.y, vsKinematics$lerpTarget.z);
                vsKinematics$lerpSteps = 0;
                return;
            }
            double x = getX() + (vsKinematics$lerpTarget.x - getX()) / vsKinematics$lerpSteps;
            double y = getY() + (vsKinematics$lerpTarget.y - getY()) / vsKinematics$lerpSteps;
            double z = getZ() + (vsKinematics$lerpTarget.z - getZ()) / vsKinematics$lerpSteps;
            --vsKinematics$lerpSteps;
            setPos(x, y, z);
        } finally {
            vsKinematics$ownSetPos = false;
        }
    }


    @Override
    public void vsKinematics$onVanillaSetDeltaMovement(double x, double y, double z) {
        if (vsKinematics$suppressVelocityForce) return;

        double dx = x - vsKinematics$phantomDx;
        double dy = y - vsKinematics$phantomDy;
        double dz = z - vsKinematics$phantomDz;
        vsKinematics$phantomDx = x;
        vsKinematics$phantomDy = y;
        vsKinematics$phantomDz = z;

        if (dx*dx + dy*dy + dz*dz < 0.003) return;
        if (vsKinematics$physicsEntityServer == null) return;

        // Increment shipTeleportId so the next physics frame doesn't overwrite this velocity.
        org.joml.Vector3dc vel = vsKinematics$physicsEntityServer.getLinearVelocity();
        vsKinematics$physicsEntityServer.setLinearVelocity(
            new Vector3d(vel.x() + dx * 20.0, vel.y() + dy * 20.0, vel.z() + dz * 20.0));
        vsKinematics$physicsEntityServer.setShipTeleportId(
            vsKinematics$physicsEntityServer.getShipTeleportId() + 1);
        vsKinematics$physicsEntityServer.setNeedsUpdating(true);
    }

    @Unique
    private void vsKinematics$createPhysicsEntity(ServerLevel level) {
        try {
            VsiServerShipWorld shipWorld = VSGameUtilsKt.getShipObjectWorld(level);
            String dimId = VSGameUtilsKt.getDimensionId(level);
            long shipId = shipWorld.allocateShipId(dimId);

            if (Double.isNaN(vsKinematics$cachedTntMass)) {
                kotlin.Pair<Double, ?> massInfo = BlockStateInfo.INSTANCE.get(Blocks.TNT.defaultBlockState());
                vsKinematics$cachedTntMass = (massInfo != null) ? massInfo.getFirst() : VSGameConfig.SERVER.getDefaultBlockMass();
            }
            double mass            = vsKinematics$cachedTntMass;
            vsKinematics$mass = mass;
            double dynamicFriction = VSGameConfig.SERVER.getDefaultBlockFriction();
            double staticFriction  = Math.min(1.0, dynamicFriction * 1.2);
            double restitution     = VSGameConfig.SERVER.getDefaultBlockElasticity();

            double i = (1.0 / 6.0) * mass * BOX_SIDE * BOX_SIDE;

            var vsCore = ValkyrienSkiesMod.getVsCore();
            // Box center = entity feet + BOX_HALF so the box bottom aligns with entity feet.
            var transform = vsCore.newShipTransform(
                new Vector3d(this.getX(), this.getY() + BOX_HALF, this.getZ()),
                new Vector3d(), new Quaterniond(), new Vector3d(1.0, 1.0, 1.0));
            var inertiaData = vsCore.newShipInertiaData(
                new Vector3d(), mass, new Matrix3d(i, 0, 0, 0, i, 0, 0, 0, i));
            // Shrink by epsilon to avoid boundary precision issues.
            var collisionShape = new VSBoxCollisionShapeData(BOX_HALF - 0.001, BOX_HALF - 0.001, BOX_HALF - 0.001);

            vsKinematics$physicsEntityData = new PhysicsEntityData(
                shipId, transform, inertiaData,
                new Vector3d(), new Vector3d(),
                collisionShape,
                RigidBodyDefaults.DEFAULT_COLLISION_MASK,
                staticFriction, dynamicFriction, restitution, false
            );

            vsKinematics$physicsEntityServer =
                shipWorld.createPhysicsEntity(vsKinematics$physicsEntityData, dimId);

            vsKinematics$bubbleListener = new BubbleColumnListener();
            vsKinematics$physicsEntityServer.getPhysicsListeners().add(vsKinematics$bubbleListener);

            this.entityData.set(SHIP_ID_ACCESSOR, String.valueOf(shipId));
        } catch (Exception e) {
            LOGGER.warn("Failed to create physics entity for TNT: {}", e.getMessage());
            vsKinematics$physicsEntityData = null;
        }
    }
}
