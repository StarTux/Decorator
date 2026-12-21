package com.cavetale.decorator;

import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

/**
 * Reference counted plugin chunk tickets of one world.  Bukkit keeps
 * at most one ticket per plugin and chunk, but neighboring chunk jobs
 * share chunks.
 */
@RequiredArgsConstructor
final class ChunkTickets {
    private final Plugin plugin;
    private final World world;
    private final Map<Vec, Integer> counts = new HashMap<>();

    void acquire(final Chunk chunk) {
        final Vec vec = new Vec(chunk.getX(), chunk.getZ());
        final int count = counts.getOrDefault(vec, 0);
        if (count == 0) chunk.addPluginChunkTicket(plugin);
        counts.put(vec, count + 1);
    }

    void release(final Vec vec) {
        final Integer count = counts.get(vec);
        if (count == null) {
            plugin.getLogger().severe("Releasing chunk ticket which is not held: " + world.getName() + " " + vec);
            return;
        }
        if (count == 1) {
            counts.remove(vec);
            world.removePluginChunkTicket(vec.x, vec.z, plugin);
        } else {
            counts.put(vec, count - 1);
        }
    }

    int size() {
        return counts.size();
    }
}
