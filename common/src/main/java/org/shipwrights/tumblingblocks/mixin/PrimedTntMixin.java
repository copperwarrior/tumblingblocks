package org.shipwrights.tumblingblocks.mixin;

import org.shipwrights.tumblingblocks.BubbleColumnListener;
import org.shipwrights.tumblingblocks.TumblingBlocksConfig;
import org.shipwrights.tumblingblocks.TumblingPhysicsEntity;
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
import org.shipwrights.tumblingblocks.TumblingPhysicsUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;

/**
 * The vanilla tick is NOT cancelled so fuse countdown and explosion run normally.
 * isNoGravity() returns true (entity-data check) on both sides so vanilla does not
 * accumulate gravity in deltaMovement.
 */
@Mixin(PrimedTnt.class)
public abstract class PrimedTntMixin extends Entity implements TumblingPhysicsEntity {

    @Unique private static final Logger LOGGER = LoggerFactory.getLogger("tumblingblocks");

    // Cached mass lookup — TNT always uses the same block state, so compute once.
    @Unique private static double tumblingBlocks$cachedTntMass = Double.NaN;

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

    private static final int    CLIENT_INTERP_STEPS = 3;
    // Box side length — slightly under 1 block to avoid precision-induced initial velocity.
    private static final double BOX_SIDE = 0.98;
    private static final double BOX_HALF = BOX_SIDE / 2.0;

    @Unique @Nullable private PhysicsEntityData  tumblingBlocks$physicsEntityData   = null;
    @Unique @Nullable private PhysicsEntityServer tumblingBlocks$physicsEntityServer = null;

    @Unique @Nullable private Vector3d tumblingBlocks$lerpTarget  = null;
    @Unique private int                tumblingBlocks$lerpSteps   = 0;
    @Unique private boolean            tumblingBlocks$ownSetPos   = false;
    @Unique private double             tumblingBlocks$mass       = 0.0;

    @Unique private double             tumblingBlocks$phantomDx  = 0.0;
    @Unique private double             tumblingBlocks$phantomDy  = 0.0;
    @Unique private double             tumblingBlocks$phantomDz  = 0.0;

    @Unique private boolean            tumblingBlocks$suppressVelocityForce = false;

    @Unique @Nullable private BubbleColumnListener tumblingBlocks$bubbleListener = null;

    public PrimedTntMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public boolean tumblingBlocks$isOwnSetPos() { return tumblingBlocks$ownSetPos; }

    @Override
    public @Nullable PhysicsEntityServer tumblingBlocks$getPhysicsEntityServer() {
        return tumblingBlocks$physicsEntityServer;
    }

    @Override
    public boolean tumblingBlocks$isPhysicsActive() {
        return !this.entityData.get(SHIP_ID_ACCESSOR).isEmpty();
    }

    @Override
    public void tumblingBlocks$onLerpTo(double x, double y, double z) {
        tumblingBlocks$lerpTarget = new Vector3d(x, y, z);
        tumblingBlocks$lerpSteps  = CLIENT_INTERP_STEPS;
    }

    @Override
    public long tumblingBlocks$getPhysicsShipId() {
        String s = this.entityData.get(SHIP_ID_ACCESSOR);
        return s.isEmpty() ? -1L : Long.parseLong(s);
    }

    @Override public float tumblingBlocks$getRotX() { return this.entityData.get(ROTATION_X_ACCESSOR); }
    @Override public float tumblingBlocks$getRotY() { return this.entityData.get(ROTATION_Y_ACCESSOR); }
    @Override public float  tumblingBlocks$getRotZ()  { return this.entityData.get(ROTATION_Z_ACCESSOR); }
    @Override public double tumblingBlocks$getMass()   { return tumblingBlocks$mass; }

    @Override
    public void tumblingBlocks$onSetLevelCallback(boolean leavingWorld) {
        if (this.level() == null || this.level().isClientSide()) return;

        ServerLevel serverLevel = (ServerLevel) this.level();

        if (!leavingWorld && tumblingBlocks$physicsEntityServer == null && TumblingBlocksConfig.tntPhysicsEnabled) {
            tumblingBlocks$createPhysicsEntity(serverLevel);
        } else if (leavingWorld && tumblingBlocks$physicsEntityData != null) {
            try {
                VsiServerShipWorld shipWorld = VSGameUtilsKt.getShipObjectWorld(serverLevel);
                shipWorld.deletePhysicsEntity(tumblingBlocks$physicsEntityData.getShipId());
            } catch (Exception e) {
                // Ignore: world may already be unloading
            }
            tumblingBlocks$physicsEntityServer = null;
            tumblingBlocks$physicsEntityData   = null;
            this.entityData.set(SHIP_ID_ACCESSOR, "");
        }
    }

    @Inject(at = @At("TAIL"), method = "defineSynchedData")
    private void tumblingBlocks$defineSynchedData(CallbackInfo ci) {
        this.entityData.define(SHIP_ID_ACCESSOR, "");
        this.entityData.define(ROTATION_X_ACCESSOR, 0.0f);
        this.entityData.define(ROTATION_Y_ACCESSOR, 0.0f);
        this.entityData.define(ROTATION_Z_ACCESSOR, 0.0f);
    }

    @Override
    public boolean isNoGravity() {
        return tumblingBlocks$isPhysicsActive() || super.isNoGravity();
    }

    @Inject(at = @At("HEAD"), method = "tick")
    private void tumblingBlocks$onTickHead(CallbackInfo ci) {
        if (this.level().isClientSide()) {
            tumblingBlocks$tickLerp();
        }
    }

    @Inject(at = @At("TAIL"), method = "tick")
    private void tumblingBlocks$onTickTail(CallbackInfo ci) {
        if (this.level().isClientSide() || tumblingBlocks$physicsEntityServer == null) return;
        if (!this.isAlive()) return;

        var transform = tumblingBlocks$physicsEntityServer.getShipTransform();
        var pos = transform.getPosition();
        this.setPos(pos.x(), pos.y() - BOX_HALF, pos.z());

        var q = transform.getRotation();
        this.entityData.set(ROTATION_X_ACCESSOR, (float) q.x());
        this.entityData.set(ROTATION_Y_ACCESSOR, (float) q.y());
        this.entityData.set(ROTATION_Z_ACCESSOR, (float) q.z());

        TumblingPhysicsUtils.updateBubbleColumnState((ServerLevel) this.level(), this.blockPosition(), tumblingBlocks$bubbleListener);
        TumblingPhysicsUtils.updateWaterFlowState((ServerLevel) this.level(), this.blockPosition(), tumblingBlocks$bubbleListener);

        tumblingBlocks$suppressVelocityForce = true;
        tryCheckInsideBlocks();
        tumblingBlocks$suppressVelocityForce = false;
    }

    @Unique
    private void tumblingBlocks$tickLerp() {
        // Primary path: VS2 sends UDP_PHYS_ENTITY_TRANSFORM every other physics frame.
        // FallingBlockEntity/PrimedTnt updateInterval=20 means vanilla packets arrive once
        // per second; the VS2 client render transform is far more current.
        var vsTransform = TumblingPhysicsUtils.getClientRenderTransform(tumblingBlocks$getPhysicsShipId());
        if (vsTransform != null) {
            var pos = vsTransform.getPosition();
            tumblingBlocks$ownSetPos = true;
            try {
                setPos(pos.x(), pos.y() - BOX_HALF, pos.z());
            } finally {
                tumblingBlocks$ownSetPos = false;
            }
            tumblingBlocks$lerpSteps = 0;
            return;
        }
        // Fallback: lerp toward the last lerpTo target (20-tick vanilla/VS2 packet cadence).
        if (tumblingBlocks$lerpSteps <= 0 || tumblingBlocks$lerpTarget == null) return;
        tumblingBlocks$ownSetPos = true;
        try {
            if (tumblingBlocks$lerpSteps == 1) {
                setPos(tumblingBlocks$lerpTarget.x, tumblingBlocks$lerpTarget.y, tumblingBlocks$lerpTarget.z);
                tumblingBlocks$lerpSteps = 0;
                return;
            }
            double x = getX() + (tumblingBlocks$lerpTarget.x - getX()) / tumblingBlocks$lerpSteps;
            double y = getY() + (tumblingBlocks$lerpTarget.y - getY()) / tumblingBlocks$lerpSteps;
            double z = getZ() + (tumblingBlocks$lerpTarget.z - getZ()) / tumblingBlocks$lerpSteps;
            --tumblingBlocks$lerpSteps;
            setPos(x, y, z);
        } finally {
            tumblingBlocks$ownSetPos = false;
        }
    }


    @Override
    public void tumblingBlocks$onVanillaSetDeltaMovement(double x, double y, double z) {
        if (tumblingBlocks$suppressVelocityForce) return;

        double dx = x - tumblingBlocks$phantomDx;
        double dy = y - tumblingBlocks$phantomDy;
        double dz = z - tumblingBlocks$phantomDz;
        tumblingBlocks$phantomDx = x;
        tumblingBlocks$phantomDy = y;
        tumblingBlocks$phantomDz = z;

        if (dx*dx + dy*dy + dz*dz < 0.003) return;
        if (tumblingBlocks$physicsEntityServer == null) return;

        // Increment shipTeleportId so the next physics frame doesn't overwrite this velocity.
        org.joml.Vector3dc vel = tumblingBlocks$physicsEntityServer.getLinearVelocity();
        tumblingBlocks$physicsEntityServer.setLinearVelocity(
            new Vector3d(vel.x() + dx * 20.0, vel.y() + dy * 20.0, vel.z() + dz * 20.0));
        tumblingBlocks$physicsEntityServer.setShipTeleportId(
            tumblingBlocks$physicsEntityServer.getShipTeleportId() + 1);
        tumblingBlocks$physicsEntityServer.setNeedsUpdating(true);
    }

    @Unique
    private void tumblingBlocks$createPhysicsEntity(ServerLevel level) {
        try {
            VsiServerShipWorld shipWorld = VSGameUtilsKt.getShipObjectWorld(level);
            String dimId = VSGameUtilsKt.getDimensionId(level);
            long shipId = shipWorld.allocateShipId(dimId);

            if (Double.isNaN(tumblingBlocks$cachedTntMass)) {
                kotlin.Pair<Double, ?> massInfo = BlockStateInfo.INSTANCE.get(Blocks.TNT.defaultBlockState());
                tumblingBlocks$cachedTntMass = (massInfo != null) ? massInfo.getFirst() : VSGameConfig.SERVER.getDefaultBlockMass();
            }
            double mass            = tumblingBlocks$cachedTntMass;
            tumblingBlocks$mass = mass;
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

            tumblingBlocks$physicsEntityData = new PhysicsEntityData(
                shipId, transform, inertiaData,
                new Vector3d(), new Vector3d(),
                collisionShape,
                RigidBodyDefaults.DEFAULT_COLLISION_MASK,
                staticFriction, dynamicFriction, restitution, false
            );

            tumblingBlocks$physicsEntityServer =
                shipWorld.createPhysicsEntity(tumblingBlocks$physicsEntityData, dimId);

            tumblingBlocks$bubbleListener = new BubbleColumnListener();
            tumblingBlocks$physicsEntityServer.getPhysicsListeners().add(tumblingBlocks$bubbleListener);

            this.entityData.set(SHIP_ID_ACCESSOR, String.valueOf(shipId));
        } catch (Exception e) {
            LOGGER.warn("Failed to create physics entity for TNT: {}", e.getMessage());
            tumblingBlocks$physicsEntityData = null;
        }
    }
}
