package org.shipwrights.tumblingblocks;

import java.nio.file.Path;

public class TumblingBlocksMod {
    public static final String MOD_ID = "tumblingblocks";

    public static void init(Path configDir) {
        TumblingBlocksConfig.load(configDir);
    }

    public static void initClient() {
    }
}
