package org.shipwrights.tumblingblocks.forge;

import org.shipwrights.tumblingblocks.TumblingBlocksMod;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import static org.shipwrights.tumblingblocks.TumblingBlocksMod.init;
import static org.shipwrights.tumblingblocks.TumblingBlocksMod.initClient;

@Mod(TumblingBlocksMod.MOD_ID)
public class TumblingBlocksModForge {
    public TumblingBlocksModForge() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(this::clientSetup);
        init();
    }

    private void clientSetup(FMLClientSetupEvent event) {
        initClient();
    }
}
