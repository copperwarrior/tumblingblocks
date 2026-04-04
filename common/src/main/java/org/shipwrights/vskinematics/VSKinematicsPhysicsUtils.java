package org.shipwrights.vskinematics;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.valkyrienskies.core.api.ships.properties.ShipTransform;
import org.valkyrienskies.core.internal.world.VsiClientShipWorld;
import org.valkyrienskies.mod.common.IShipObjectWorldClientProvider;

import javax.annotation.Nullable;

public final class VSKinematicsPhysicsUtils {

    private VSKinematicsPhysicsUtils() {}

    public static void updateBubbleColumnState(ServerLevel level, BlockPos pos, BubbleColumnListener listener) {
        var state = level.getBlockState(pos);
        if (!state.is(Blocks.BUBBLE_COLUMN)) {
            listener.state.set(0);
        } else {
            listener.state.set(state.getValue(BubbleColumnBlock.DRAG_DOWN) ? -1 : 1);
        }
    }

    public static void updateWaterFlowState(ServerLevel level, BlockPos pos, BubbleColumnListener listener) {
        FluidState fluid = level.getFluidState(pos);
        if (fluid.is(FluidTags.WATER)) {
            Vec3 flow = fluid.getFlow(level, pos);
            listener.waterFlowX = (float) flow.x;
            listener.waterFlowZ = (float) flow.z;
        } else {
            listener.waterFlowX = 0.0f;
            listener.waterFlowZ = 0.0f;
        }
    }

    /** Stripped on the server by the fabric/forge transformer — only safe to call client-side. */
    @Environment(EnvType.CLIENT)
    @Nullable
    public static ShipTransform getClientRenderTransform(long shipId) {
        if (shipId == -1L) return null;
        VsiClientShipWorld cw = ((IShipObjectWorldClientProvider) Minecraft.getInstance()).getShipObjectWorld();
        if (cw == null) return null;
        return cw.getPhysEntityClientRenderTransform(shipId);
    }
}
