package com.winthier.decorator;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

@RequiredArgsConstructor
public final class DecoratorCommand implements CommandExecutor, TabCompleter {
    private static final List<String> COMMANDS = List.of("init", "pause", "reload", "save", "cancel", "info", "shutdown");
    private final DecoratorPlugin plugin;

    public DecoratorCommand enable() {
        plugin.getCommand("decorator").setExecutor(this);
        plugin.getCommand("decorator").setTabCompleter(this);
        return this;
    }

    private Generator generator() {
        return plugin.getGenerator();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) return false;
        switch (args[0].toLowerCase()) {
        case "init": return init(sender, args);
        case "pause": {
            if (args.length != 1) return false;
            sender.sendMessage(generator().togglePaused() ? "Decorator paused" : "Decorator unpaused");
            return true;
        }
        case "reload": {
            if (args.length != 1) return false;
            plugin.loadSettings();
            sender.sendMessage("Config reloaded");
            return true;
        }
        case "save": {
            if (args.length != 1) return false;
            generator().saveAll();
            sender.sendMessage("Todo and world saved");
            return true;
        }
        case "cancel": {
            if (args.length != 1) return false;
            generator().setTodo(new Todo());
            sender.sendMessage("Cancelled");
            return true;
        }
        case "info": {
            if (args.length != 1) return false;
            printInfo(sender);
            return true;
        }
        case "shutdown": {
            if (args.length != 1) return false;
            generator().requestShutdown();
            sender.sendMessage("Shutdown scheduled");
            return true;
        }
        default: return false;
        }
    }

    private boolean init(CommandSender sender, String[] args) {
        if (args.length > 3) return false;
        final World world;
        if (args.length >= 2) {
            world = Bukkit.getWorld(args[1]);
            if (world == null) {
                sender.sendMessage("World not found: " + args[1] + "!");
                return true;
            }
        } else {
            world = Bukkit.getWorlds().get(0);
        }
        final boolean all;
        if (args.length >= 3) {
            if (!args[2].equals("all")) return false;
            all = true;
        } else {
            all = false;
        }
        final Todo todo = new Todo();
        final TodoWorld todoWorld = new TodoWorld();
        todoWorld.world = world.getName();
        todoWorld.allChunks = all;
        todo.worlds.add(todoWorld);
        generator().setTodo(todo);
        sender.sendMessage("Decorating " + world.getName() + (all ? ", all chunks" : ", missing chunks only"));
        return true;
    }

    private void printInfo(CommandSender sender) {
        final Generator generator = generator();
        for (TodoWorld todoWorld : generator.getTodo().worlds) {
            final int total = todoWorld.totalRegions;
            final int done = total - todoWorld.regions.size();
            final int percent = total > 0 ? done * 100 / total : 0;
            sender.sendMessage(String.format(
                "%s pass:%d/%d region:%d/%d (%d%%) chunks:%d/%d current:%s%s",
                todoWorld.world,
                todoWorld.pass,
                todoWorld.passes,
                done,
                total,
                percent,
                todoWorld.totalChunks - todoWorld.chunks.size(),
                todoWorld.totalChunks,
                todoWorld.currentRegion,
                todoWorld.done ? " done" : ""
            ));
        }
        final Settings settings = plugin.getSettings();
        final long free = Runtime.getRuntime().freeMemory() + Runtime.getRuntime().maxMemory() - Runtime.getRuntime().totalMemory();
        sender.sendMessage("Pending=" + generator.getPendingCount() + "/" + settings.getConcurrentChunks()
                           + " Tickets=" + generator.getTicketCount()
                           + " Free=" + (free / 1024L / 1024L) + "MiB"
                           + " MemoryThreshold=" + settings.getMemoryThreshold() + "MiB"
                           + " MemoryCooldown=" + generator.getMemoryCooldown()
                           + " BatchMode=" + settings.isBatchMode()
                           + " Paused=" + generator.isPaused()
                           + " Shutdown=" + generator.isShutdownRequested());
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            return COMMANDS.stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("init")) {
            return Bukkit.getWorlds().stream().map(World::getName).filter(s -> s.startsWith(args[1])).toList();
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("init")) {
            return List.of("all");
        }
        return List.of();
    }
}
