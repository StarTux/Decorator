package com.winthier.decorator;

import java.util.ArrayList;
import java.util.List;

/**
 * The content of todo.json.
 */
public final class Todo {
    List<TodoWorld> worlds = new ArrayList<>();

    TodoWorld findUnfinished() {
        for (TodoWorld todoWorld : worlds) {
            if (!todoWorld.done) return todoWorld;
        }
        return null;
    }
}
