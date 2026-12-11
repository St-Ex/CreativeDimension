package com.creativedim;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stores each player's survival snapshot on disk (playerdata/<uuid>.yml).
 * The file is written BEFORE the inventory is cleared and deleted only AFTER
 * a successful restore, so a crash can never lose items.
 */
public final class PlayerStateManager {

    public record PlayerState(
            String storage,   // base64 ItemStack[]
            String armor,     // base64 ItemStack[]
            String offhand,   // base64 ItemStack[]
            int xpLevel,
            float xpProgress,
            GameMode gameMode,
            Location returnLocation) {
    }

    private final CreativeDimensionPlugin plugin;
    private final File folder;
    private final Map<UUID, PlayerState> cache = new ConcurrentHashMap<>();

    public PlayerStateManager(CreativeDimensionPlugin plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "playerdata");
    }

    public boolean hasState(UUID id) {
        return cache.containsKey(id) || fileFor(id).isFile();
    }

    public boolean hasState(org.bukkit.entity.Player p) {
        return hasState(p.getUniqueId());
    }

    public PlayerState load(UUID id) {
        PlayerState cached = cache.get(id);
        if (cached != null) {
            return cached;
        }
        File file = fileFor(id);
        if (!file.isFile()) {
            return null;
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        PlayerState state = new PlayerState(
                yml.getString("storage", ""),
                yml.getString("armor", ""),
                yml.getString("offhand", ""),
                yml.getInt("xp-level", 0),
                (float) yml.getDouble("xp-progress", 0.0),
                parseGameMode(yml.getString("gamemode", "SURVIVAL")),
                deserializeLocation(yml, "return"));
        cache.put(id, state);
        return state;
    }

    /** Persists immediately: called BEFORE the player's inventory is cleared. */
    public void save(UUID id, PlayerState state) {
        cache.put(id, state);
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("storage", state.storage());
        yml.set("armor", state.armor());
        yml.set("offhand", state.offhand());
        yml.set("xp-level", state.xpLevel());
        yml.set("xp-progress", (double) state.xpProgress());
        yml.set("gamemode", state.gameMode().name());
        serializeLocation(yml, "return", state.returnLocation());
        try {
            folder.mkdirs();
            yml.save(fileFor(id));
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save survival state for " + id + ": " + e.getMessage());
        }
    }

    /** Called only after a successful restore. */
    public void delete(UUID id) {
        cache.remove(id);
        File file = fileFor(id);
        if (file.isFile()) {
            file.delete();
        }
    }

    private File fileFor(UUID id) {
        return new File(folder, id + ".yml");
    }

    private static GameMode parseGameMode(String name) {
        try {
            return GameMode.valueOf(name);
        } catch (IllegalArgumentException e) {
            return GameMode.SURVIVAL;
        }
    }

    private static void serializeLocation(YamlConfiguration yml, String path, Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        yml.set(path + ".world", loc.getWorld().getName());
        yml.set(path + ".x", loc.getX());
        yml.set(path + ".y", loc.getY());
        yml.set(path + ".z", loc.getZ());
        yml.set(path + ".yaw", (double) loc.getYaw());
        yml.set(path + ".pitch", (double) loc.getPitch());
    }

    private static Location deserializeLocation(YamlConfiguration yml, String path) {
        String worldName = yml.getString(path + ".world");
        if (worldName == null) {
            return null;
        }
        World w = Bukkit.getWorld(worldName);
        if (w == null) {
            return null;
        }
        return new Location(w,
                yml.getDouble(path + ".x"),
                yml.getDouble(path + ".y"),
                yml.getDouble(path + ".z"),
                (float) yml.getDouble(path + ".yaw"),
                (float) yml.getDouble(path + ".pitch"));
    }

    // ---- ItemStack[] <-> Base64 ----

    public static String toBase64(ItemStack[] items) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             BukkitObjectOutputStream data = new BukkitObjectOutputStream(out)) {
            data.writeInt(items.length);
            for (ItemStack item : items) {
                data.writeObject(item);
            }
            data.flush();
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException("Failed to serialize inventory", e);
        }
    }

    public static ItemStack[] fromBase64(String base64) {
        if (base64 == null || base64.isEmpty()) {
            return new ItemStack[0];
        }
        try (ByteArrayInputStream in = new ByteArrayInputStream(Base64.getDecoder().decode(base64));
             BukkitObjectInputStream data = new BukkitObjectInputStream(in)) {
            int length = data.readInt();
            ItemStack[] items = new ItemStack[length];
            for (int i = 0; i < length; i++) {
                items[i] = (ItemStack) data.readObject();
            }
            return items;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to deserialize inventory", e);
        }
    }
}
