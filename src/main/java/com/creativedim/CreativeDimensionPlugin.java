package com.creativedim;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class CreativeDimensionPlugin extends JavaPlugin {

    private CreativeWorldManager worldManager;
    private PlayerStateManager stateManager;
    private DimensionService service;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        worldManager = new CreativeWorldManager(this);
        stateManager = new PlayerStateManager(this);
        service = new DimensionService(this);

        worldManager.loadOrCreate();

        getServer().getPluginManager().registerEvents(new DimensionListener(this), this);

        PluginCommand command = getCommand("creativedim");
        if (command != null) {
            CreativeDimensionCommand executor = new CreativeDimensionCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        getLogger().info("CreativeDimension enabled (creative world: " + worldManager.worldName() + ")");
    }

    public CreativeWorldManager worldManager() {
        return worldManager;
    }

    public PlayerStateManager stateManager() {
        return stateManager;
    }

    public DimensionService service() {
        return service;
    }

    /** Sends a configured message (messages.<key>) prefixed with messages.prefix. */
    public void send(Player player, String key) {
        String prefix = getConfig().getString("messages.prefix", "");
        String body = getConfig().getString("messages." + key, key);
        player.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(prefix + body));
    }
}
