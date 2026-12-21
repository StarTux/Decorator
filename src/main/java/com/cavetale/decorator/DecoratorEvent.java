package com.cavetale.decorator;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.bukkit.Chunk;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Called once per pass for every chunk within the world border, after
 * it has been fully generated.  The 8 neighboring chunks are loaded
 * as well.
 *
 * In the rare event of a crash, chunks decorated since the last save
 * of todo.json will receive this event again.
 */
@RequiredArgsConstructor
public final class DecoratorEvent extends Event {
    @Getter private final Chunk chunk;
    @Getter private final int pass;

    @Getter private static HandlerList handlerList = new HandlerList();

    @Override
    public HandlerList getHandlers() {
        return handlerList;
    }
}
