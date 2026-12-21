package com.cavetale.decorator;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;

/**
 * Works through the todo list, one world, pass and region at a time.
 *
 * A chunk stays in the todo list until its job is done, so chunks
 * which are in progress during a shutdown or crash are generated
 * again later.  The generator only advances to the next region, pass
 * or world once no jobs are pending.
 */
final class Generator {
    private static final String TODO_FILE = "todo.json";
    private static final long SAVE_INTERVAL = 10_000L;
    private static final long SHUTDOWN_TIMEOUT = 60_000L;
    private static final int SHUTDOWN_DELAY = 20 * 20;
    private static final double MAX_BORDER_RADIUS = 100_000.0;
    private final DecoratorPlugin plugin;
    private final Logger logger;
    private final Map<Vec, ChunkJob> pending = new HashMap<>();
    @Getter private Todo todo;
    @Getter private boolean paused;
    @Getter private boolean shutdownRequested;
    private long shutdownRequestTime;
    private int shutdownTicks;
    @Getter private int memoryCooldown;
    private long lastSave;
    private boolean finished;
    // The world being worked on
    @Getter private TodoWorld todoWorld;
    @Getter private World world;
    private ChunkTickets tickets;

    Generator(final DecoratorPlugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
    }

    boolean isEnabled() {
        return plugin.isEnabled();
    }

    Settings settings() {
        return plugin.getSettings();
    }

    // Persistence

    void loadTodo() {
        final File file = new File(plugin.getDataFolder(), TODO_FILE);
        if (!file.exists() && settings().isBatchMode()) {
            plugin.saveResource(TODO_FILE, true);
        }
        todo = Json.load(file, Todo.class, Todo::new);
    }

    void saveTodo() {
        if (todo == null) return;
        Json.save(new File(plugin.getDataFolder(), TODO_FILE), todo, true);
        lastSave = System.currentTimeMillis();
    }

    void saveAll() {
        saveTodo();
        if (world != null) world.save();
    }

    // Commands

    /**
     * Replace the todo list.  Pending jobs finish loading but no
     * longer call DecoratorEvent.
     */
    void setTodo(final Todo newTodo) {
        for (ChunkJob job : pending.values()) {
            job.cancel();
        }
        todo = newTodo;
        todoWorld = null;
        finished = false;
        saveTodo();
    }

    boolean togglePaused() {
        paused = !paused;
        return paused;
    }

    void requestShutdown() {
        if (shutdownRequested) return;
        shutdownRequested = true;
        shutdownRequestTime = System.currentTimeMillis();
        logger.info("Shutdown requested");
    }

    int getPendingCount() {
        return pending.size();
    }

    int getTicketCount() {
        return tickets != null ? tickets.size() : 0;
    }

    // Tick

    void tick() {
        if (todo == null) return;
        if (shutdownRequested) {
            tickShutdown();
            return;
        }
        if (paused) return;
        if (memoryCooldown > 0) {
            memoryCooldown -= 1;
            return;
        }
        if (freeMemory() < (long) settings().getMemoryThreshold() * 1024L * 1024L) {
            logger.info("Low on memory. Waiting " + settings().getMemoryWaitTime() + " seconds...");
            memoryCooldown = 20 * settings().getMemoryWaitTime();
            saveAll();
            System.gc();
            return;
        }
        final TodoWorld next = todo.findUnfinished();
        if (next != todoWorld && !pending.isEmpty()) return;
        if (next == null) {
            onAllDone();
            return;
        }
        if (next != todoWorld && !activate(next)) return;
        if (!todoWorld.initialized) {
            startPass();
            return;
        }
        dispatch();
        if (pending.isEmpty() && todoWorld.chunks.isEmpty()) {
            advance();
        } else if (System.currentTimeMillis() - lastSave > SAVE_INTERVAL) {
            saveTodo();
        }
    }

    private static long freeMemory() {
        final Runtime rt = Runtime.getRuntime();
        return rt.freeMemory() + rt.maxMemory() - rt.totalMemory();
    }

    private boolean activate(final TodoWorld next) {
        final World newWorld = Bukkit.getWorld(next.world);
        if (newWorld == null) {
            logger.severe("World not found: " + next.world + ". Pausing.");
            paused = true;
            return false;
        }
        todoWorld = next;
        world = newWorld;
        tickets = new ChunkTickets(plugin, world);
        if (todoWorld.initialized) {
            logger.info(world.getName() + ": Resuming pass " + todoWorld.pass + "/" + todoWorld.passes);
        }
        return true;
    }

    private void onAllDone() {
        if (finished) return;
        finished = true;
        todoWorld = null;
        world = null;
        tickets = null;
        logger.info("All worlds complete");
        if (settings().isBatchMode()) {
            touch(new File("DONE"));
            requestShutdown();
        }
    }

    /**
     * Start jobs until the configured amount is pending.
     */
    private void dispatch() {
        final int amount = settings().getConcurrentChunks() - pending.size();
        if (amount <= 0) return;
        final List<Vec> vecs = new ArrayList<>(amount);
        for (Vec vec : todoWorld.chunks) {
            if (pending.containsKey(vec)) continue;
            vecs.add(vec);
            if (vecs.size() >= amount) break;
        }
        for (Vec vec : vecs) {
            final ChunkJob job = new ChunkJob(this, tickets, world, todoWorld, vec, todoWorld.pass);
            pending.put(vec, job);
            job.start();
        }
    }

    void onJobDone(final ChunkJob job) {
        if (pending.get(job.getVec()) == job) {
            pending.remove(job.getVec());
        }
        if (job.isCancelled()) return;
        job.getTodoWorld().chunks.remove(job.getVec());
        job.getTodoWorld().populated.remove(job.getVec());
    }

    /**
     * Called by ChunkPopulateEvent, when a chunk becomes fully
     * generated for the first time.
     */
    void onChunkPopulate(final Chunk chunk) {
        if (todoWorld == null || todoWorld.allChunks || !todoWorld.initialized) return;
        if (!chunk.getWorld().equals(world)) return;
        if (!todoWorld.contains(chunk.getX(), chunk.getZ())) return;
        todoWorld.populated.add(new Vec(chunk.getX(), chunk.getZ()));
    }

    boolean wasPopulated(final TodoWorld theTodoWorld, final Vec vec) {
        return theTodoWorld.populated.contains(vec);
    }

    // State machine

    /**
     * The current region is done and no jobs are pending.  Move on to
     * the next region, pass or world.
     */
    private void advance() {
        if (todoWorld.currentRegion != null) {
            finishRegion();
            return;
        }
        if (!todoWorld.regions.isEmpty()) {
            startRegion();
            return;
        }
        if (settings().isBatchMode() && todoWorld.pass == 1 && !todoWorld.structures) {
            todoWorld.structures = true;
            saveTodo();
            try (PrintStream out = new PrintStream(new FileOutputStream("ProcessStructures", true))) {
                out.println(todoWorld.world);
            } catch (IOException ioe) {
                throw new IllegalStateException("Writing ProcessStructures", ioe);
            }
            logger.info(todoWorld.world + ": ProcessStructures scheduled");
            requestShutdown();
            return;
        }
        if (todoWorld.postWorld < todoWorld.pass) {
            if (new DecoratorPostWorldEvent(world, todoWorld.pass).callEvent()) {
                todoWorld.postWorld = todoWorld.pass;
                saveTodo();
            }
            return;
        }
        if (todoWorld.pass < todoWorld.passes) {
            startPass();
            return;
        }
        todoWorld.done = true;
        saveTodo();
        logger.info(todoWorld.world + ": World complete");
    }

    /**
     * Initialize a new pass of the current world, covering all chunks
     * within the world border.
     */
    private void startPass() {
        final WorldBorder border = world.getWorldBorder();
        final double radius = border.getSize() * 0.5;
        if (radius > MAX_BORDER_RADIUS) {
            logger.severe(world.getName() + ": World border radius too large: " + radius + ". Pausing.");
            paused = true;
            return;
        }
        final Location center = border.getCenter();
        // Block coordinates of the outermost blocks within the border
        final int minX = (int) Math.floor(center.getX() - radius);
        final int minZ = (int) Math.floor(center.getZ() - radius);
        final int maxX = (int) Math.ceil(center.getX() + radius) - 1;
        final int maxZ = (int) Math.ceil(center.getZ() + radius) - 1;
        todoWorld.lboundx = minX >> 4;
        todoWorld.lboundz = minZ >> 4;
        todoWorld.uboundx = maxX >> 4;
        todoWorld.uboundz = maxZ >> 4;
        todoWorld.regions.clear();
        for (int z = todoWorld.lboundz >> 5; z <= todoWorld.uboundz >> 5; z += 1) {
            for (int x = todoWorld.lboundx >> 5; x <= todoWorld.uboundx >> 5; x += 1) {
                todoWorld.regions.add(new Vec(x, z));
            }
        }
        todoWorld.totalRegions = todoWorld.regions.size();
        todoWorld.currentRegion = null;
        todoWorld.lastRegion = null;
        todoWorld.chunks.clear();
        todoWorld.totalChunks = 0;
        todoWorld.populated.clear();
        todoWorld.pass += 1;
        todoWorld.initialized = true;
        saveTodo();
        logger.info(world.getName() + ": Pass " + todoWorld.pass + "/" + todoWorld.passes
                    + ", " + todoWorld.totalRegions + " regions");
        if (todoWorld.pass == 2 && MagicMap.isEnabled()) {
            MagicMap.setDisplayName(world);
        }
    }

    /**
     * Pick the remaining region closest to the previous one and
     * schedule all its chunks within the world border.
     */
    private void startRegion() {
        final Vec origin = todoWorld.lastRegion;
        Vec region = null;
        long regionDist = 0L;
        for (Vec vec : todoWorld.regions) {
            final long dist = origin != null
                ? distanceSquared(origin, vec)
                : 0L;
            if (region == null || dist < regionDist || (dist == regionDist && compare(vec, region) < 0)) {
                region = vec;
                regionDist = dist;
            }
        }
        todoWorld.regions.remove(region);
        todoWorld.currentRegion = region;
        todoWorld.chunks.clear();
        for (int z = 0; z < 32; z += 1) {
            for (int x = 0; x < 32; x += 1) {
                final int cx = region.x * 32 + x;
                final int cz = region.z * 32 + z;
                if (todoWorld.contains(cx, cz)) {
                    todoWorld.chunks.add(new Vec(cx, cz));
                }
            }
        }
        todoWorld.totalChunks = todoWorld.chunks.size();
        saveTodo();
        logger.info(world.getName() + ": Region " + region + ", " + todoWorld.chunks.size() + " chunks, "
                    + todoWorld.regions.size() + "/" + todoWorld.totalRegions + " regions remaining");
    }

    private void finishRegion() {
        final Vec region = todoWorld.currentRegion;
        world.save();
        if (todoWorld.pass == todoWorld.passes && MagicMap.isEnabled()) {
            MagicMap.renderRegion(world, region);
        }
        todoWorld.lastRegion = region;
        todoWorld.currentRegion = null;
        saveTodo();
    }

    private static long distanceSquared(final Vec a, final Vec b) {
        final long dx = a.x - b.x;
        final long dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    private static int compare(final Vec a, final Vec b) {
        return a.z != b.z
            ? Integer.compare(a.z, b.z)
            : Integer.compare(a.x, b.x);
    }

    // Shutdown

    private void tickShutdown() {
        if (!pending.isEmpty()) {
            if (System.currentTimeMillis() - shutdownRequestTime < SHUTDOWN_TIMEOUT) return;
            logger.warning("Shutting down with " + pending.size() + " chunks pending");
            pending.clear();
        }
        if (shutdownTicks == 0) saveAll();
        shutdownTicks += 1;
        if (shutdownTicks >= SHUTDOWN_DELAY) {
            Bukkit.shutdown();
        } else if (shutdownTicks % 100 == 0) {
            logger.info("Shutdown in " + ((SHUTDOWN_DELAY - shutdownTicks) / 20) + "s");
        }
    }

    private static void touch(final File file) {
        try {
            if (!file.exists()) {
                new FileOutputStream(file).close();
            }
        } catch (IOException ioe) {
            throw new IllegalStateException("Touching " + file, ioe);
        }
        file.setLastModified(System.currentTimeMillis());
    }
}
