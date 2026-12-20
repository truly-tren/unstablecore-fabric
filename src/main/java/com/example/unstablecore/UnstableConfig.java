package com.example.unstablecore;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class UnstableConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH =
            FabricLoader.getInstance().getConfigDir().resolve("unstablecore.json");

    public boolean enforceHardcore = true;
    public boolean banOps = true;
    public int kickDelayTicks = 1;
    public String banReason = "You died on the Unstable SMP.";
    public String banSource = "UnstableCore";
    public String kickTitle = "YOU DIED";
    public String kickSubtitle = "Your story on this server has ended.";
    public boolean playDeathSound = true;
    public String deathSoundId = "minecraft:entity.wither.spawn";
    public String deathSoundSource = "MASTER";
    public float deathSoundVolume = 1.0f;
    public float deathSoundPitch = 1.0f;

    public static UnstableConfig load(Logger logger) {
        if (Files.exists(CONFIG_PATH)) {
            try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
                UnstableConfig loaded = GSON.fromJson(reader, UnstableConfig.class);
                if (loaded != null) {
                    loaded.kickDelayTicks = Math.max(1, loaded.kickDelayTicks);
                    return loaded;
                }
            } catch (Exception e) {
                logger.warn("Failed to read {}, using defaults.", CONFIG_PATH, e);
            }
        }

        UnstableConfig defaults = new UnstableConfig();
        defaults.save(logger);
        return defaults;
    }

    private void save(Logger logger) {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException e) {
            logger.warn("Failed to write default config to {}.", CONFIG_PATH, e);
        }
    }
}
