package org.shipwrights.vskinematics;

import java.nio.file.Path;

public class VSKinematicsMod {
    public static final String MOD_ID = "vs_kinematics";

    public static void init(Path configDir) {
        VSKinematicsConfig.load(configDir);
    }

    public static void initClient() {
    }
}
