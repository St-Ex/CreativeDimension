package com.creativedim;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;

/** Loads (or creates) the creative world and answers "is this the creative world?". */
public final class CreativeWorldManager {

    private final CreativeDimensionPlugin plugin;
    private World world;

    public CreativeWorldManager(CreativeDimensionPlugin plugin) {
        this.plugin = plugin;
    }

    public String worldName() {
        return plugin.getConfig().getString("world.name", "creative_world");
    }

    public void loadOrCreate() {
        String name = worldName();
        world = Bukkit.getWorld(name);
        if (world != null) {
            return;
        }

        if (!plugin.getConfig().getBoolean("world.auto-create", true)) {
            plugin.getLogger().warning("Creative world '" + name + "' is not loaded and auto-create is disabled.");
            return;
        }

        WorldCreator creator = new WorldCreator(name)
                .type(WorldType.FLAT)
                .environment(World.Environment.NORMAL)
                .generateStructures(false);

        String preset = plugin.getConfig().getString("world.flat-preset", "");
        if (preset != null && !preset.isBlank()) {
            creator.generatorSettings(preset);
        }

        world = creator.createWorld();
        plugin.getLogger().info("Created creative world '" + name + "'.");
    }

    public World world() {
        return world;
    }

    public boolean isCreativeWorld(World w) {
        return world != null && w != null && w.getName().equals(world.getName());
    }

    /** A safe spawn point on the surface of the flat world. */
    public Location spawn() {
        if (world == null) {
            return null;
        }
        int x = world.getSpawnLocation().getBlockX();
        int z = world.getSpawnLocation().getBlockZ();
        int y = world.getHighestBlockYAt(x, z) + 1;
        return new Location(world, x + 0.5, y, z + 0.5);
    }
}
