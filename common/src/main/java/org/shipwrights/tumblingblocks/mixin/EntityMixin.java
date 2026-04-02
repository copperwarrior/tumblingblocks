package org.shipwrights.tumblingblocks.mixin;

import org.shipwrights.tumblingblocks.TumblingPhysicsEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Shared hooks applied to all Entity instances.
 *
 * setLevelCallback() is used (not tick()) to create/delete physics entities because VS2's internal
 * physics thread locks are held during tick processing — hooking tick() risks deadlock.
 */
@Mixin(Entity.class)
public abstract class EntityMixin {

    @Inject(at = @At("TAIL"), method = "setLevelCallback")
    private void tumblingBlocks$onSetLevelCallback(EntityInLevelCallback callback, CallbackInfo ci) {
        if (!(this instanceof TumblingPhysicsEntity physicsEntity)) return;
        boolean leavingWorld = callback == null || callback == EntityInLevelCallback.NULL;
        physicsEntity.tumblingBlocks$onSetLevelCallback(leavingWorld);
    }

    /**
     * Intercepts server-sent position updates and stores them as our lerp target.
     * Cancels vanilla lerpTo so its lerpSteps / xOld logic doesn't fight ours.
     */
    @Inject(
        at = @At("HEAD"),
        method = "lerpTo(DDDFFIZ)V",
        cancellable = true
    )
    private void tumblingBlocks$onLerpTo(double x, double y, double z,
                                          float yRot, float xRot, int steps,
                                          boolean teleport, CallbackInfo ci) {
        if (!(this instanceof TumblingPhysicsEntity physicsEntity)) return;
        if (!physicsEntity.tumblingBlocks$isPhysicsActive()) return;
        physicsEntity.tumblingBlocks$onLerpTo(x, y, z);
        ci.cancel();
    }

    /**
     * Cancels external setPos calls on the CLIENT when physics is active.
     *
     * VS2's PacketEntityShipMotion client handler calls entity.setPos(previousWorldPosition)
     * immediately before entity.lerpTo(worldPosition). The setPos snap uses a stale ship-local
     * position recorded 20 ticks ago, causing the entity to appear to teleport back to where it
     * spawned every second. VS2's entity-drag and teleport-with-no-step handlers also call setPos
     * directly, bypassing our lerpTo intercept.
     *
     * By cancelling all external setPos calls (passing through only our own tickLerp calls via
     * tumblingBlocks$isOwnSetPos()), the client position is driven exclusively by lerpTo, which
     * our intercept already routes smoothly to the physics position.
     */
    @Inject(at = @At("HEAD"), method = "setPos(DDD)V", cancellable = true)
    private void tumblingBlocks$onSetPos(double x, double y, double z, CallbackInfo ci) {
        if (!(this instanceof TumblingPhysicsEntity physicsEntity)) return;
        if (!physicsEntity.tumblingBlocks$isPhysicsActive()) return;
        Entity self = (Entity)(Object)this;
        if (!self.level().isClientSide()) return;
        if (physicsEntity.tumblingBlocks$isOwnSetPos()) return;
        ci.cancel();
    }

    /**
     * Cancels vanilla move() while VS2 physics is active.
     * isPhysicsActive() uses entity data so this works on the client too.
     */
    @Inject(
        at = @At("HEAD"),
        method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
        cancellable = true
    )
    private void tumblingBlocks$onMove(MoverType moverType, Vec3 movement, CallbackInfo ci) {
        if (!(this instanceof TumblingPhysicsEntity physicsEntity)) return;
        if (physicsEntity.tumblingBlocks$isPhysicsActive()) {
            ci.cancel();
        }
    }

    /**
     * Intercepts vanilla setDeltaMovement calls while VS2 physics is active.
     *
     * Client side: cancel so the stale deltaMovement field stays at zero (we use lerpTo instead).
     * Server side: do NOT cancel — let the entity.deltaMovement field update so that incremental
     * forces (e.g. bubble columns add +0.06/tick by reading getDeltaMovement() as their base)
     * accumulate correctly. We also forward the delta to the VS2 physics engine.
     */
    @Inject(at = @At("HEAD"), method = "setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V", cancellable = true)
    private void tumblingBlocks$onSetDeltaMovement(Vec3 deltaMovement, CallbackInfo ci) {
        if (!(this instanceof TumblingPhysicsEntity physicsEntity)) return;
        if (!physicsEntity.tumblingBlocks$isPhysicsActive()) return;
        Entity self = (Entity)(Object)this;
        if (self.level().isClientSide()) {
            ci.cancel();
            return;
        }
        // Server: let vanilla update entity.deltaMovement (no cancel), but also push to VS2.
        physicsEntity.tumblingBlocks$onVanillaSetDeltaMovement(
            deltaMovement.x(), deltaMovement.y(), deltaMovement.z());
    }
}
