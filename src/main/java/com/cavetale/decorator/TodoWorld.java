package com.cavetale.decorator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Represents the progress of decorating one world.
 * JSONable.
 */
public final class TodoWorld {
    String world;
    int passes = 1;
    boolean allChunks;
    // Progress of the current pass
    int pass;
    boolean initialized;
    boolean structures;
    int postWorld;
    boolean done;
    Set<Vec> regions = new HashSet<>();
    int totalRegions;
    /** The region whose chunks are being worked, or null. */
    Vec currentRegion;
    /** The previous region, to pick a nearby one next. */
    Vec lastRegion;
    /** Chunks of the current region which are not yet decorated. */
    List<Vec> chunks = new ArrayList<>();
    int totalChunks;
    /**
     * Unless allChunks is set: chunks which became fully generated
     * during this pass and are not yet decorated.
     */
    Set<Vec> populated = new HashSet<>();
    // World border, in chunk coordinates, inclusive
    int lboundx;
    int lboundz;
    int uboundx;
    int uboundz;

    boolean contains(final int x, final int z) {
        return x >= lboundx && x <= uboundx && z >= lboundz && z <= uboundz;
    }
}
