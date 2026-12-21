package com.cavetale.decorator;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.bukkit.Chunk;
import org.bukkit.World;

/**
 * Generate and decorate one chunk.
 *
 * The chunk and its 8 neighbors are loaded to full status and held by
 * plugin chunk tickets, so that DecoratorEvent handlers may edit
 * blocks across the chunk border.  Then the event is called and the
 * tickets are released.
 */
@RequiredArgsConstructor
final class ChunkJob {
    private final Generator generator;
    private final ChunkTickets tickets;
    private final World world;
    @Getter private final TodoWorld todoWorld;
    @Getter private final Vec vec;
    private final int pass;
    private final List<Vec> held = new ArrayList<>();
    private int remaining;
    private Chunk center;
    @Getter private boolean cancelled;

    /**
     * Start the job.  Callbacks may run before this method returns.
     */
    void start() {
        if (todoWorld.allChunks) {
            loadArea();
            return;
        }
        // Only chunks which did not exist before need decorating.
        world.getChunkAtAsync(vec.x, vec.z, false, chunk -> {
                if (!generator.isEnabled()) return;
                if (chunk != null && !generator.wasPopulated(todoWorld, vec)) {
                    generator.onJobDone(this);
                } else {
                    loadArea();
                }
            });
    }

    void cancel() {
        cancelled = true;
    }

    private void loadArea() {
        remaining = 9;
        for (int dz = -1; dz <= 1; dz += 1) {
            for (int dx = -1; dx <= 1; dx += 1) {
                world.getChunkAtAsync(vec.x + dx, vec.z + dz, true, this::onChunkLoaded);
            }
        }
    }

    private void onChunkLoaded(final Chunk chunk) {
        if (!generator.isEnabled()) return;
        tickets.acquire(chunk);
        held.add(new Vec(chunk.getX(), chunk.getZ()));
        if (chunk.getX() == vec.x && chunk.getZ() == vec.z) {
            center = chunk;
        }
        remaining -= 1;
        if (remaining > 0) return;
        try {
            if (!cancelled) {
                new DecoratorEvent(center, pass).callEvent();
            }
        } finally {
            for (Vec it : held) {
                tickets.release(it);
            }
            held.clear();
            generator.onJobDone(this);
        }
    }
}
