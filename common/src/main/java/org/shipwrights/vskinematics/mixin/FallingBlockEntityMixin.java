package org.shipwrights.vskinematics.mixin;

import org.shipwrights.vskinematics.BubbleColumnListener;
import org.shipwrights.vskinematics.VSKinematicsConfig;
import org.shipwrights.vskinematics.VSKinematicsPhysicsEntity;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.tags.BlockTags;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.valkyrienskies.core.api.ships.Ship;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.joml.Vector3d;
import org.shipwrights.vskinematics.VSKinematicsPhysicsUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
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

import javax.annotation.Nullable;

/**
 * The first vanilla tick still runs (time == 0) so the source block is removed from the world.
 */
@Mixin(FallingBlockEntity.class)
public abstract class FallingBlockEntityMixin extends Entity implements VSKinematicsPhysicsEntity {

    @Unique private static final Logger LOGGER = LoggerFactory.getLogger("vs_kinematics");

    // Ship ID synced to client as String — no built-in LONG serializer, same as VSPhysicsEntity.
    @Unique
    private static final EntityDataAccessor<String> SHIP_ID_ACCESSOR =
        SynchedEntityData.defineId(FallingBlockEntity.class, EntityDataSerializers.STRING);

    @Unique
    private static final EntityDataAccessor<Float> ROTATION_X_ACCESSOR =
        SynchedEntityData.defineId(FallingBlockEntity.class, EntityDataSerializers.FLOAT);
    @Unique
    private static final EntityDataAccessor<Float> ROTATION_Y_ACCESSOR =
        SynchedEntityData.defineId(FallingBlockEntity.class, EntityDataSerializers.FLOAT);
    @Unique
    private static final EntityDataAccessor<Float> ROTATION_Z_ACCESSOR =
        SynchedEntityData.defineId(FallingBlockEntity.class, EntityDataSerializers.FLOAT);

    @Unique private static final int CLIENT_INTERP_STEPS = 3;

    @Shadow public int time;
    @Shadow private BlockState blockState;
    @Shadow @Nullable private CompoundTag blockData;
    @Shadow private boolean cancelDrop;
    @Shadow private boolean dropItem;
    @Shadow public boolean hurtEntities;
    @Shadow public float fallDamagePerDistance;
    @Shadow public int fallDamageMax;

    @Unique @Nullable private PhysicsEntityData  vsKinematics$physicsEntityData   = null;
    @Unique @Nullable private PhysicsEntityServer vsKinematics$physicsEntityServer = null;

    // 30s × 60 Hz. Advances via physTick so lag and config changes are reflected automatically.
    @Unique private static final long SETTLE_PHYSICS_TICKS = 1800L;
    @Unique private int    vsKinematics$stationaryTicks  = 0;
    @Unique private double vsKinematics$lastX            = Double.NaN;
    @Unique private double vsKinematics$lastY            = Double.NaN;
    @Unique private double vsKinematics$lastZ            = Double.NaN;

    @Unique @Nullable private Vector3d vsKinematics$lerpTarget  = null;
    @Unique private int                vsKinematics$lerpSteps   = 0;
    @Unique private boolean            vsKinematics$ownSetPos   = false;
    @Unique private double             vsKinematics$boxHalfY   = 0.5;
    @Unique private double             vsKinematics$mass       = 0.0;

    // Tracks vanilla's view of the entity velocity (blocks/tick). Used to compute true impulse
    // deltas from setDeltaMovement calls, filtering out repeated gravity-sync noise.
    @Unique private double             vsKinematics$phantomDx  = 0.0;
    @Unique private double             vsKinematics$phantomDy  = 0.0;
    @Unique private double             vsKinematics$phantomDz  = 0.0;

    // When true, velocity changes from tryCheckInsideBlocks are suppressed. We handle fluid
    // forces (bubble columns, etc.) manually after the call to avoid double-application from
    // the entity AABB spanning multiple block positions.
    @Unique private boolean            vsKinematics$suppressVelocityForce = false;

    @Unique @Nullable private BubbleColumnListener vsKinematics$bubbleListener = null;

    public FallingBlockEntityMixin(EntityType<?> type, Level level) {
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

        if (!leavingWorld && vsKinematics$physicsEntityServer == null && blockState != null && VSKinematicsConfig.fallingBlockPhysicsEnabled) {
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

    @Inject(at = @At("HEAD"), method = "tick", cancellable = true)
    private void vsKinematics$onTick(CallbackInfo ci) {
        if (!VSKinematicsConfig.fallingBlockPhysicsEnabled) return;
        // Tick 0: let vanilla run so it removes the source block from the world.
        if (this.time == 0) return;

        if (this.level().isClientSide()) {
            // Time is not synced to client so for when mods use client time, they will not match if physics speed changes. Too bad!
            // baseTick() is never called when we cancel, so xo/yo/zo would stall and the renderer would stop interpolating.
            this.xo = this.getX();
            this.yo = this.getY();
            this.zo = this.getZ();
            vsKinematics$tickLerp();
            ci.cancel();
            return;
        }

        if (vsKinematics$physicsEntityServer == null) {
            ci.cancel();
            return;
        }

        if (this.isRemoved()) {
            ci.cancel();
            return;
        }

        // Advance lifetime counter — vanilla does this at the top of its tick, but we cancel it.
        this.time++;

        var transform = vsKinematics$physicsEntityServer.getShipTransform();
        var pos = transform.getPosition();
        this.setPos(pos.x(), pos.y() - vsKinematics$boxHalfY, pos.z());

        // Discard if fallen below the world.
        if (this.getY() < this.level().getMinBuildHeight()) {
            if (dropItem && this.level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
                this.spawnAtLocation(new ItemStack(blockState.getBlock().asItem()));
            }
            this.discard();
            ci.cancel();
            return;
        }

        // Concrete powder solidifies on contact with water.
        if (blockState.getBlock() instanceof ConcretePowderBlock powderBlock) {
            ServerLevel sl = (ServerLevel) this.level();
            BlockPos blockPos = this.blockPosition();
            boolean inWater = sl.getFluidState(blockPos).is(FluidTags.WATER);

            // When moving faster than 1 block/tick, raycast from the previous position to
            // catch water sources the entity passed through without stopping on, matching
            // vanilla FallingBlockEntity. VS2 intercepts level.clip() so ship water is covered.
            if (!inWater && !Double.isNaN(vsKinematics$lastY)) {
                double mdx = pos.x() - vsKinematics$lastX;
                double mdy = pos.y() - vsKinematics$lastY;
                double mdz = pos.z() - vsKinematics$lastZ;
                if (mdx*mdx + mdy*mdy + mdz*mdz > 1.0) {
                    Vec3 from = new Vec3(vsKinematics$lastX, vsKinematics$lastY - vsKinematics$boxHalfY, vsKinematics$lastZ);
                    Vec3 to   = new Vec3(pos.x(), pos.y() - vsKinematics$boxHalfY, pos.z());
                    var hit = sl.clip(new ClipContext(from, to,
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.SOURCE_ONLY, (Entity)(Object)this));
                    if (hit.getType() != HitResult.Type.MISS
                            && sl.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
                        blockPos = hit.getBlockPos();
                        inWater = true;
                    }
                }
            }

            if (inWater) {
                sl.setBlock(blockPos, powderBlock.concrete, 3);
                this.discard();
                ci.cancel();
                return;
            }
        }

        VSKinematicsPhysicsUtils.updateBubbleColumnState((ServerLevel) this.level(), this.blockPosition(), vsKinematics$bubbleListener);
        VSKinematicsPhysicsUtils.updateWaterFlowState((ServerLevel) this.level(), this.blockPosition(), vsKinematics$bubbleListener);

        // Apply block-inside side effects (fire from magma, portal detection, etc.) but
        // suppress velocity forwarding — bubble column force is handled by the listener.
        vsKinematics$suppressVelocityForce = true;
        tryCheckInsideBlocks();
        vsKinematics$suppressVelocityForce = false;

        vsKinematics$maybeCauseFallDamage((ServerLevel) this.level());

        double dx = Math.abs(pos.x() - vsKinematics$lastX);
        double dy = Math.abs(pos.y() - vsKinematics$lastY);
        double dz = Math.abs(pos.z() - vsKinematics$lastZ);

        if (!Double.isNaN(vsKinematics$lastY) && dx + dy + dz < 0.005) {
            vsKinematics$stationaryTicks++;
        } else {
            vsKinematics$stationaryTicks = 0;
        }

        vsKinematics$lastX = pos.x();
        vsKinematics$lastY = pos.y();
        vsKinematics$lastZ = pos.z();

        // Only sync rotation while moving — stationary entities don't need per-tick rotation packets.
        if (vsKinematics$stationaryTicks == 0) {
            var q = transform.getRotation();
            this.entityData.set(ROTATION_X_ACCESSOR, (float) q.x());
            this.entityData.set(ROTATION_Y_ACCESSOR, (float) q.y());
            this.entityData.set(ROTATION_Z_ACCESSOR, (float) q.z());
        }

        if (vsKinematics$stationaryTicks >= 10 || vsKinematics$bubbleListener.physicsTicks.get() > SETTLE_PHYSICS_TICKS) {
            vsKinematics$landOrDiscard((ServerLevel) this.level());
        }

        ci.cancel();
    }

    @Unique
    private void vsKinematics$maybeCauseFallDamage(ServerLevel level) {
        float speed = (float) vsKinematics$physicsEntityServer.getLinearVelocity().length();
        // Skip damage when nearly stationary to avoid harassing entities the block has settled near.
        if (speed < 1.0f) return;
        Entity self = this;

        if (blockState.is(Blocks.POINTED_DRIPSTONE)) {
            // Dripstone bypasses hurtEntities in vanilla; always applies stalactite damage.
            float damage = Math.min(speed, 40.0f);
            for (Entity entity : level.getEntities(self, self.getBoundingBox())) {
                if (!entity.isIgnoringBlockTriggers()) {
                    entity.hurt(level.damageSources().fallingStalactite(self), damage);
                }
            }
        } else if (hurtEntities) {
            // Use the block's custom damage source if it implements Fallable (e.g. anvil → anvil source).
            DamageSource source = blockState.getBlock() instanceof Fallable fallable
                ? fallable.getFallDamageSource(self)
                : level.damageSources().fallingBlock(self);
            float scalar = blockState.is(BlockTags.ANVIL) ? VSKinematicsConfig.anvilDamageScalar : 1.0f;
            float damage = Math.min(speed * fallDamagePerDistance * scalar, fallDamageMax);
            for (Entity entity : level.getEntities(self, self.getBoundingBox())) {
                entity.hurt(source, damage);
            }
        } else if (VSKinematicsConfig.fallingBlockDamageEnabled) {
            // Scale by mass relative to the VS2 default (100 kg) so heavier blocks hit harder.
            float damage = Math.min((float) (vsKinematics$mass / 100.0 * speed * 0.5), 40.0f);
            for (Entity entity : level.getEntities(self, self.getBoundingBox())) {
                entity.hurt(level.damageSources().fallingBlock(self), damage);
            }
        }
    }

    @Unique
    private void vsKinematics$tickLerp() {
        // Primary path: VS2 sends UDP_PHYS_ENTITY_TRANSFORM every other physics frame.
        // FallingBlockEntity's updateInterval=20 means vanilla packets only arrive once
        // per second; the VS2 client render transform is far more current.
        var vsTransform = VSKinematicsPhysicsUtils.getClientRenderTransform(vsKinematics$getPhysicsShipId());
        if (vsTransform != null) {
            var pos = vsTransform.getPosition();
            vsKinematics$ownSetPos = true;
            try {
                setPos(pos.x(), pos.y() - vsKinematics$boxHalfY, pos.z());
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

        // Threshold: 0.003 blocks²/tick² ≈ 0.055 blocks/tick total magnitude.
        // Passes bubble column increments (+0.06/tick = 0.0036) and explosion impulses,
        // while filtering pure zero-deltas (same repeated call) and sub-gravity noise.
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

            var shape = blockState.getCollisionShape(level, this.blockPosition());
            AABB aabb = shape.isEmpty() ? new AABB(0, 0, 0, 1, 1, 1) : shape.bounds();
            double lx = Math.max(aabb.getXsize(), 0.1);
            double ly = Math.max(aabb.getYsize(), 0.1);
            double lz = Math.max(aabb.getZsize(), 0.1);
            double hx = lx / 2.0, hy = ly / 2.0, hz = lz / 2.0;
            vsKinematics$boxHalfY = hy;

            // Mass: BlockStateInfo uses the full provider registry (datapacks + defaults).
            // Friction/elasticity: no public per-block API in VS2; use the config defaults.
            kotlin.Pair<Double, ?> massInfo = BlockStateInfo.INSTANCE.get(blockState);
            double mass            = (massInfo != null) ? massInfo.getFirst() : VSGameConfig.SERVER.getDefaultBlockMass();
            vsKinematics$mass = mass;
            double dynamicFriction = VSGameConfig.SERVER.getDefaultBlockFriction();
            double staticFriction  = Math.min(1.0, dynamicFriction * 1.2);
            double restitution     = VSGameConfig.SERVER.getDefaultBlockElasticity();

            double ixx = (1.0 / 12.0) * mass * (ly * ly + lz * lz);
            double iyy = (1.0 / 12.0) * mass * (lx * lx + lz * lz);
            double izz = (1.0 / 12.0) * mass * (lx * lx + ly * ly);

            var vsCore = ValkyrienSkiesMod.getVsCore();

            // Inherit the rotation of any ship the block detached from, and correct the
            // physics center position. VS2's freshEntityInShipyard transforms the entity's
            // FEET through shipToWorld, so (entity.x, y, z) are world-space feet coords.
            // For tilted ships: worldFeet + (0, hy, 0) ≠ shipToWorld(worldToShip(worldFeet) + (0, hy, 0)).
            Quaterniond initialRotation = new Quaterniond();
            Vector3d worldCenter = new Vector3d(this.getX(), this.getY() + hy, this.getZ());
            for (Ship ship : VSGameUtilsKt.getShipsIntersecting(level, this.getBoundingBox())) {
                org.joml.Quaterniondc q = ship.getTransform().getShipToWorldRotation();
                initialRotation.set(q.x(), q.y(), q.z(), q.w());
                // Map world-space feet → ship-local feet, add the vertical half-extent in ship
                // space, then map back to world space. This gives the true world-space center of
                // the block regardless of the ship's orientation.
                Vector3d shipLocalFeet = new Vector3d(this.getX(), this.getY(), this.getZ());
                ship.getWorldToShip().transformPosition(shipLocalFeet);
                worldCenter.set(shipLocalFeet.x, shipLocalFeet.y + hy, shipLocalFeet.z);
                ship.getShipToWorld().transformPosition(worldCenter);
                break;
            }

            var transform = vsCore.newShipTransform(
                worldCenter,
                new Vector3d(), initialRotation, new Vector3d(1.0, 1.0, 1.0));
            var inertiaData = vsCore.newShipInertiaData(
                new Vector3d(), mass, new Matrix3d(ixx, 0, 0, 0, iyy, 0, 0, 0, izz));
            var collisionShape = new VSBoxCollisionShapeData(hx - 0.001, hy - 0.001, hz - 0.001);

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

            // Snap entity position and rotation to physics initial state so the spawn packet
            // carries the correct values and there is no one-tick visual blip.
            var initTransform = vsKinematics$physicsEntityServer.getShipTransform();
            var initPos = initTransform.getPosition();
            this.setPos(initPos.x(), initPos.y() - hy, initPos.z());
            var initRot = initTransform.getRotation();
            this.entityData.set(ROTATION_X_ACCESSOR, (float) initRot.x());
            this.entityData.set(ROTATION_Y_ACCESSOR, (float) initRot.y());
            this.entityData.set(ROTATION_Z_ACCESSOR, (float) initRot.z());

            this.entityData.set(SHIP_ID_ACCESSOR, String.valueOf(shipId));
        } catch (Exception e) {
            LOGGER.warn("Failed to create physics entity for falling block {}: {}", blockState, e.getMessage());
            vsKinematics$physicsEntityData = null;
        }
    }

    @Unique
    private void vsKinematics$landOrDiscard(ServerLevel level) {
        Block block = blockState.getBlock();

        // Degrade anvil state on landing impact, matching vanilla causeFallDamage behavior.
        if (blockState.is(BlockTags.ANVIL)) {
            float speed = (float) vsKinematics$physicsEntityServer.getLinearVelocity().length();
            if (speed >= 1.0f) {
                BlockState degraded = AnvilBlock.damage(blockState);
                if (degraded == null) {
                    cancelDrop = true;
                } else {
                    blockState = degraded;
                    block = blockState.getBlock();
                }
            }
        }

        Vector3d entityCenter = new Vector3d(this.getX(), this.getY() + vsKinematics$boxHalfY, this.getZ());
        BlockPos physicsCenter = BlockPos.containing(entityCenter.x, entityCenter.y, entityCenter.z);

        if (cancelDrop) {
            this.discard();
            ((FallingBlockEntity)(Object)this).callOnBrokenAfterFall(block, physicsCenter);
            return;
        }

        AABB inflated = this.getBoundingBox().inflate(0.1);
        List<Ship> nearbyShips = new ArrayList<>();
        for (Ship s : VSGameUtilsKt.getShipsIntersecting(level, inflated)) nearbyShips.add(s);

        List<BlockPos> positions = new ArrayList<>(27 * (1 + nearbyShips.size()));
        List<Ship>     owners    = new ArrayList<>(27 * (1 + nearbyShips.size()));

        for (int dy = -1; dy <= 1; dy++)
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    positions.add(physicsCenter.offset(dx, dy, dz));
                    owners.add(null);
                }

        Vector3d tmp = new Vector3d();
        for (Ship ship : nearbyShips) {
            tmp.set(entityCenter);
            ship.getWorldToShip().transformPosition(tmp);
            BlockPos shipCenter = BlockPos.containing(tmp.x, tmp.y, tmp.z);
            for (int dy = -1; dy <= 1; dy++)
                for (int dx = -1; dx <= 1; dx++)
                    for (int dz = -1; dz <= 1; dz++) {
                        positions.add(shipCenter.offset(dx, dy, dz));
                        owners.add(ship);
                    }
        }

        int n = positions.size();
        int[] tiers = new int[n];
        Arrays.fill(tiers, Integer.MAX_VALUE);

        for (int i = 0; i < n; i++) {
            BlockPos pos   = positions.get(i);
            Ship     owner = owners.get(i);

            if (vsKinematics$worldDistSqr(pos, owner, entityCenter) > 0.5625) continue; // 0.75² blocks
            // Use the contextual canBeReplaced to match vanilla (e.g. slabs, snow respect direction).
            if (!level.getBlockState(pos).canBeReplaced(
                    new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP))) continue;
            if (!blockState.canSurvive(level, pos)) continue;
            if (owner == null && vsKinematics$isOccupiedByShip(level, nearbyShips, pos)) continue;

            tiers[i] = vsKinematics$supportTier(level, pos, owner, nearbyShips);
        }

        BlockPos bestPos  = null;
        int      bestTier = Integer.MAX_VALUE;
        double   bestDist = Double.MAX_VALUE;

        for (int i = 0; i < n; i++) {
            if (tiers[i] == Integer.MAX_VALUE) continue;
            double dist = vsKinematics$worldDistSqr(positions.get(i), owners.get(i), entityCenter);
            if (tiers[i] < bestTier || (tiers[i] == bestTier && dist < bestDist)) {
                bestTier = tiers[i];
                bestDist = dist;
                bestPos  = positions.get(i);
            }
        }

        if (bestPos != null) {
            // Apply WATERLOGGED=true when landing in a water source block.
            BlockState placeState = blockState;
            if (placeState.hasProperty(BlockStateProperties.WATERLOGGED)
                    && level.getFluidState(bestPos).getType() == Fluids.WATER) {
                placeState = placeState.setValue(BlockStateProperties.WATERLOGGED, true);
            }
            BlockState oldState = level.getBlockState(bestPos);
            if (level.setBlock(bestPos, placeState, 3)) {
                if (block instanceof Fallable fallable) {
                    fallable.onLand(level, bestPos, placeState, oldState, (FallingBlockEntity)(Object)this);
                }
                if (blockData != null && placeState.hasBlockEntity()) {
                    BlockEntity be = level.getBlockEntity(bestPos);
                    if (be != null) {
                        try {
                            CompoundTag merged = be.saveWithoutMetadata();
                            for (String key : blockData.getAllKeys()) {
                                merged.put(key, blockData.get(key).copy());
                            }
                            merged.putInt("x", bestPos.getX());
                            merged.putInt("y", bestPos.getY());
                            merged.putInt("z", bestPos.getZ());
                            be.load(merged);
                            be.setChanged();
                        } catch (Exception e) {
                            LOGGER.error("Failed to load block entity from falling block", e);
                        }
                    }
                }
            } else if (dropItem && level.getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
                ((FallingBlockEntity)(Object)this).callOnBrokenAfterFall(block, bestPos);
                this.spawnAtLocation(new ItemStack(block.asItem()));
            }
        } else if (dropItem && level.getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
            ((FallingBlockEntity)(Object)this).callOnBrokenAfterFall(block, physicsCenter);
            this.spawnAtLocation(new ItemStack(block.asItem()));
        }
        this.discard();
    }

    @Unique
    private int vsKinematics$supportTier(ServerLevel level, BlockPos pos, @Nullable Ship owner, List<Ship> nearbyShips) {
        boolean isShipCandidate = (owner != null);

        boolean shipBelow = false;
        List<Ship> belowShips = isShipCandidate ? List.of(owner) : nearbyShips;
        for (Ship ship : belowShips) {
            if (!FallingBlock.isFree(level.getBlockState(vsKinematics$toShipLocal(pos, owner, ship).below()))) {
                shipBelow = true;
                break;
            }
        }

        // Ship candidates require a solid ship block directly below in ship space.
        // Without it, the settled block would float unsupported in ship space.
        if (isShipCandidate) return shipBelow ? 1 : Integer.MAX_VALUE;

        boolean worldBelow = !FallingBlock.isFree(level.getBlockState(vsKinematics$worldEquiv(pos, owner).below()));

        return worldBelow ? 2 : Integer.MAX_VALUE;
    }

    @Unique
    private static BlockPos vsKinematics$worldEquiv(BlockPos pos, @Nullable Ship owner) {
        if (owner == null) return pos;
        Vector3d wc = new Vector3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        owner.getShipToWorld().transformPosition(wc);
        return BlockPos.containing(wc.x, wc.y, wc.z);
    }

    @Unique
    private static BlockPos vsKinematics$toShipLocal(BlockPos pos, @Nullable Ship owner, Ship ship) {
        if (owner == ship) return pos;
        Vector3d sc = new Vector3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        if (owner != null) owner.getShipToWorld().transformPosition(sc); // ship-local → world first
        ship.getWorldToShip().transformPosition(sc);
        return BlockPos.containing(sc.x, sc.y, sc.z);
    }

    @Unique
    private static double vsKinematics$worldDistSqr(BlockPos pos, @Nullable Ship owner, Vector3d ref) {
        Vector3d wc = new Vector3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        if (owner != null) owner.getShipToWorld().transformPosition(wc);
        double dx = wc.x - ref.x, dy = wc.y - ref.y, dz = wc.z - ref.z;
        return dx*dx + dy*dy + dz*dz;
    }

    @Unique
    private static boolean vsKinematics$isOccupiedByShip(ServerLevel level, List<Ship> ships, BlockPos worldPos) {
        Vector3d shipCoord = new Vector3d();
        for (Ship ship : ships) {
            shipCoord.set(worldPos.getX() + 0.5, worldPos.getY() + 0.5, worldPos.getZ() + 0.5);
            ship.getWorldToShip().transformPosition(shipCoord);
            if (!level.getBlockState(BlockPos.containing(shipCoord.x, shipCoord.y, shipCoord.z)).isAir()) return true;
        }
        return false;
    }
}
