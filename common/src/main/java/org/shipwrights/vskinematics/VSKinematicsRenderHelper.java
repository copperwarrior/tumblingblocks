package org.shipwrights.vskinematics;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.joml.Quaterniondc;
import org.joml.Quaternionf;
import org.valkyrienskies.core.api.ships.properties.ShipTransform;
import org.valkyrienskies.core.internal.world.VsiClientShipWorld;
import org.valkyrienskies.mod.common.IShipObjectWorldClientProvider;

@Environment(EnvType.CLIENT)
public final class VSKinematicsRenderHelper {

    private VSKinematicsRenderHelper() {}

    public static Quaternionf getPhysicsRenderRotation(VSKinematicsPhysicsEntity physicsEntity) {
        VsiClientShipWorld clientWorld =
            ((IShipObjectWorldClientProvider) Minecraft.getInstance()).getShipObjectWorld();
        if (clientWorld != null) {
            long shipId = physicsEntity.vsKinematics$getPhysicsShipId();
            ShipTransform transform = clientWorld.getPhysEntityClientRenderTransform(shipId);
            if (transform != null) {
                Quaterniondc q = transform.getShipToWorldRotation();
                return new Quaternionf((float) q.x(), (float) q.y(), (float) q.z(), (float) q.w());
            }
        }
        float qx = physicsEntity.vsKinematics$getRotX();
        float qy = physicsEntity.vsKinematics$getRotY();
        float qz = physicsEntity.vsKinematics$getRotZ();
        float qw = (float) Math.sqrt(Math.max(0.0f, 1.0f - qx * qx - qy * qy - qz * qz));
        return new Quaternionf(qx, qy, qz, qw);
    }
}
