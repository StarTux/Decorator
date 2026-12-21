package com.cavetale.decorator;

import org.bukkit.Bukkit;
import org.bukkit.World;

/**
 * Optional MagicMap integration via console commands.
 */
final class MagicMap {
    private MagicMap() { }

    static boolean isEnabled() {
        return Bukkit.getPluginManager().isPluginEnabled("MagicMap");
    }

    static void setDisplayName(final World world) {
        final String displayName = switch (world.getName()) {
        case "mine" -> "Mining Overworld";
        case "mine_nether" -> "Mining Nether";
        case "mine_the_end" -> "Mining End";
        default -> null;
        };
        if (displayName == null) return;
        dispatch("magicmap worlds displayname set " + world.getName() + " " + displayName);
    }

    static void renderRegion(final World world, final Vec region) {
        dispatch("magicmap worlds renderregion " + world.getName() + " " + region.x + " " + region.z);
    }

    private static void dispatch(final String command) {
        DecoratorPlugin.getInstance().getLogger().info("Dispatching command: " + command);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
    }
}
