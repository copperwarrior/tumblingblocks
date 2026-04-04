package org.shipwrights.vskinematics.fabric;

import static org.shipwrights.vskinematics.VSKinematicsMod.init;
import static org.shipwrights.vskinematics.VSKinematicsMod.initClient;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.valkyrienskies.mod.fabric.common.ValkyrienSkiesModFabric;

public class VSKinematicsModFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        // Force VS2 to load before this mod
        new ValkyrienSkiesModFabric().onInitialize();
        init(FabricLoader.getInstance().getConfigDir());
    }

    @Environment(EnvType.CLIENT)
    public static class Client implements ClientModInitializer {
        @Override
        public void onInitializeClient() {
            initClient();
        }
    }
}
