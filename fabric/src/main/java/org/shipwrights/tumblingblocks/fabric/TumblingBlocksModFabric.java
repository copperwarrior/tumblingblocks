package org.shipwrights.tumblingblocks.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.valkyrienskies.mod.fabric.common.ValkyrienSkiesModFabric;

import static org.shipwrights.tumblingblocks.TumblingBlocksMod.init;
import static org.shipwrights.tumblingblocks.TumblingBlocksMod.initClient;

public class TumblingBlocksModFabric implements ModInitializer {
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
