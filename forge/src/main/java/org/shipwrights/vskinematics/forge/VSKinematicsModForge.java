package org.shipwrights.vskinematics.forge;

import static org.shipwrights.vskinematics.VSKinematicsMod.init;
import static org.shipwrights.vskinematics.VSKinematicsMod.initClient;

import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;
import org.shipwrights.vskinematics.VSKinematicsMod;

@Mod(VSKinematicsMod.MOD_ID)
public class VSKinematicsModForge {
    public VSKinematicsModForge() {
        final IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(this::clientSetup);
        init(FMLPaths.CONFIGDIR.get());
    }

    private void clientSetup(final FMLClientSetupEvent event) {
        initClient();
    }
}
