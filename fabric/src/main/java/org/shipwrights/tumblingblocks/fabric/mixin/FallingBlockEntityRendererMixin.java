package org.shipwrights.tumblingblocks.fabric.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import org.joml.Quaternionf;
import org.shipwrights.tumblingblocks.TumblingPhysicsEntity;
import org.shipwrights.tumblingblocks.fabric.TumblingRenderHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.renderer.entity.FallingBlockRenderer")
public class FallingBlockEntityRendererMixin {

    @Inject(
        at = @At(value = "INVOKE",
                 target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V",
                 shift = At.Shift.AFTER),
        method = "render(Lnet/minecraft/world/entity/item/FallingBlockEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
    )
    private void tumblingBlocks$applyPhysicsRotation(
            FallingBlockEntity entity, float yRot, float partialTick,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            CallbackInfo ci) {
        if (!(entity instanceof TumblingPhysicsEntity physicsEntity)) return;
        if (!physicsEntity.tumblingBlocks$isPhysicsActive()) return;

        Quaternionf q = TumblingRenderHelper.getPhysicsRenderRotation(physicsEntity);
        poseStack.translate(0.0, 0.5, 0.0);
        poseStack.mulPose(q);
        poseStack.translate(0.0, -0.5, 0.0);
    }
}
