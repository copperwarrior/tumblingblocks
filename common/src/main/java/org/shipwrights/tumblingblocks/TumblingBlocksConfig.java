package org.shipwrights.tumblingblocks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;

public final class TumblingBlocksConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger("tumblingblocks");
    private static final String FILE_NAME = "tumblingblocks.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Multiplier applied to anvil damage dealt to nearby entities. */
    public static float anvilDamageScalar = 0.5f;
    /** When false, primed TNT uses vanilla movement instead of VS2 physics. */
    public static boolean tntPhysicsEnabled = true;

    private TumblingBlocksConfig() {}

    public static void load(Path configDir) {
        Path file = configDir.resolve(FILE_NAME);
        if (Files.exists(file)) {
            try {
                JsonObject obj = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if (obj.has("anvilDamageScalar")) anvilDamageScalar = obj.get("anvilDamageScalar").getAsFloat();
                if (obj.has("tntPhysicsEnabled"))  tntPhysicsEnabled  = obj.get("tntPhysicsEnabled").getAsBoolean();
            } catch (Exception e) {
                LOGGER.warn("Failed to read config, using defaults: {}", e.getMessage());
            }
        }
        save(configDir, file);
    }

    private static void save(Path configDir, Path file) {
        try {
            Files.createDirectories(configDir);
            JsonObject obj = new JsonObject();
            obj.addProperty("anvilDamageScalar", anvilDamageScalar);
            obj.addProperty("tntPhysicsEnabled", tntPhysicsEnabled);
            Files.writeString(file, GSON.toJson(obj));
        } catch (Exception e) {
            LOGGER.warn("Failed to write config: {}", e.getMessage());
        }
    }
}
