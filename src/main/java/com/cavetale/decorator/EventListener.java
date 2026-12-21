package com.cavetale.decorator;

import lombok.RequiredArgsConstructor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkPopulateEvent;

@RequiredArgsConstructor
final class EventListener implements Listener {
    private final Generator generator;

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkPopulate(ChunkPopulateEvent event) {
        generator.onChunkPopulate(event.getChunk());
    }
}
