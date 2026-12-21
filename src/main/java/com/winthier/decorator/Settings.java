package com.winthier.decorator;

import lombok.Value;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Values from config.yml.
 */
@Value
final class Settings {
    int concurrentChunks;
    int memoryThreshold;
    int memoryWaitTime;
    boolean batchMode;

    static Settings of(final FileConfiguration config) {
        return new Settings(
            Math.max(1, config.getInt("concurrent-chunks")),
            config.getInt("memory-threshold"),
            config.getInt("memory-wait-time"),
            config.getBoolean("batch-mode")
        );
    }
}
