package com.winthier.decorator;

import lombok.Getter;
import org.bukkit.plugin.java.JavaPlugin;

public final class DecoratorPlugin extends JavaPlugin {
    @Getter private static DecoratorPlugin instance;
    @Getter private Settings settings;
    @Getter private Generator generator;

    @Override
    public void onLoad() {
        instance = this;
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        generator = new Generator(this);
        generator.loadTodo();
        new DecoratorCommand(this).enable();
        getServer().getPluginManager().registerEvents(new EventListener(generator), this);
        getServer().getScheduler().runTaskTimer(this, generator::tick, 1L, 1L);
    }

    @Override
    public void onDisable() {
        generator.saveTodo();
    }

    void loadSettings() {
        reloadConfig();
        settings = Settings.of(getConfig());
    }
}
