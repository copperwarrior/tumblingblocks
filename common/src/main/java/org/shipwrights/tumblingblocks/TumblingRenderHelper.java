package org.shipwrights.tumblingblocks;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.joml.Quaterniondc;
import org.joml.Quaternionf;
import org.valkyrienskies.core.api.ships.properties.ShipTransform;
import org.valkyrienskies.core.internal.world.VsiClientShipWorld;
import org.valkyrienskies.mod.common.IShipObjectWorldClientProvider;

@Environment(EnvType.CLIENT)
public final class TumblingRenderHelper {

    private TumblingRenderHelper() {}

    public static Quaternionf getPhysicsRenderRotation(TumblingPhysicsEntity physicsEntity) {
        VsiClientShipWorld clientWorld = (VsiClientShipWorld)
            ((IShipObjectWorldClientProvider) Minecraft.getInstance()).getShipObjectWorld();
        if (clientWorld != null) {
            long shipId = physicsEntity.tumblingBlocks$getPhysicsShipId();
            ShipTransform transform = clientWorld.getPhysEntityClientRenderTransform(shipId);
            if (transform != null) {
                Quaterniondc q = transform.getShipToWorldRotation();
                return new Quaternionf((float) q.x(), (float) q.y(), (float) q.z(), (float) q.w());
            }
        }
        float qx = physicsEntity.tumblingBlocks$getRotX();
        float qy = physicsEntity.tumblingBlocks$getRotY();
        float qz = physicsEntity.tumblingBlocks$getRotZ();
        float qw = (float) Math.sqrt(Math.max(0.0f, 1.0f - qx * qx - qy * qy - qz * qz));
        return new Quaternionf(qx, qy, qz, qw);
    }
}
