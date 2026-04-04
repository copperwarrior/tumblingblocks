package org.shipwrights.vskinematics.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.item.PrimedTnt;
import org.joml.Quaternionf;
import org.shipwrights.vskinematics.VSKinematicsPhysicsEntity;
import org.shipwrights.vskinematics.VSKinematicsRenderHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin(targets = "net.minecraft.client.renderer.entity.TntRenderer")
public class TntRendererMixin {

    @Inject(
        at = @At(value = "INVOKE",
                 target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V",
                 shift = At.Shift.AFTER),
        method = "render(Lnet/minecraft/world/entity/item/PrimedTnt;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
    )
    private void vsKinematics$applyPhysicsRotation(
            PrimedTnt entity, float yRot, float partialTick,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            CallbackInfo ci) {
        if (!(entity instanceof VSKinematicsPhysicsEntity physicsEntity)) return;
        if (!physicsEntity.vsKinematics$isPhysicsActive()) return;

        Quaternionf q = VSKinematicsRenderHelper.getPhysicsRenderRotation(physicsEntity);
        poseStack.translate(0.0, 0.5, 0.0);
        poseStack.mulPose(q);
        poseStack.translate(0.0, -0.5, 0.0);
    }
}
