package com.creativedim;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Core state machine:
 *  - a player inside the creative world is ALWAYS marked, creative and item-free,
 *  - a marked player outside the creative world is ALWAYS restored,
 * so no object acquired in the dimension can ever reach a survival world.
 */
public final class DimensionService {

    private final CreativeDimensionPlugin plugin;
    private final Map<UUID, Location> pendingReturn = new ConcurrentHashMap<>();

    public DimensionService(CreativeDimensionPlugin plugin) {
        this.plugin = plugin;
    }

    private CreativeWorldManager wm() {
        return plugin.worldManager();
    }

    private PlayerStateManager states() {
        return plugin.stateManager();
    }

    /** Single normalization point: called on every world change, join and respawn. */
    public void normalize(Player p) {
        boolean inCreative = wm().isCreativeWorld(p.getWorld());
        boolean marked = states().hasState(p);

        if (inCreative) {
            boolean fresh = !marked;
            if (fresh) {
                capture(p);
            }
            applyCreative(p);
            if (fresh) {
                plugin.send(p, "enter");
            }
        } else if (marked) {
            restore(p);
        }
    }

    /** Snapshots the survival state and writes it to disk BEFORE anything is cleared. */
    private void capture(Player p) {
        UUID id = p.getUniqueId();
        Location back = pendingReturn.remove(id);
        if (back == null) {
            back = p.getLocation();
        }

        PlayerStateManager.PlayerState state = new PlayerStateManager.PlayerState(
                PlayerStateManager.toBase64(p.getInventory().getStorageContents()),
                PlayerStateManager.toBase64(p.getInventory().getArmorContents()),
                PlayerStateManager.toBase64(p.getInventory().getExtraContents()),
                p.getLevel(),
                p.getExp(),
                p.getGameMode(),
                back);
        states().save(id, state);
    }

    /** Empty inventory, empty cursor, zero XP, creative mode. */
    public void applyCreative(Player p) {
        applyEmpty(p);
        p.setLevel(0);
        p.setExp(0.0f);
        p.setGameMode(GameMode.CREATIVE);
    }

    /** Clears every item slot: storage, armor, offhand and cursor. */
    private void applyEmpty(Player p) {
        p.closeInventory();
        var inv = p.getInventory();
        inv.setStorageContents(new ItemStack[inv.getStorageContents().length]);
        inv.setArmorContents(new ItemStack[4]);
        inv.setExtraContents(new ItemStack[inv.getExtraContents().length]);
        p.getOpenInventory().setCursor(null);
        p.updateInventory();
    }

    /** Wipes everything gathered in the dimension and puts the saved survival state back. */
    public void restore(Player p) {
        UUID id = p.getUniqueId();
        PlayerStateManager.PlayerState state = states().load(id);

        // Wipe anything from the dimension first.
        applyEmpty(p);

        boolean ok = false;
        if (state != null) {
            try {
                var inv = p.getInventory();
                inv.setStorageContents(fit(PlayerStateManager.fromBase64(state.storage()), inv.getStorageContents().length));
                inv.setArmorContents(fit(PlayerStateManager.fromBase64(state.armor()), 4));
                inv.setExtraContents(fit(PlayerStateManager.fromBase64(state.offhand()), inv.getExtraContents().length));
                p.setLevel(state.xpLevel());
                p.setExp(state.xpProgress());
                p.setGameMode(state.gameMode());
                ok = true;
            } catch (Exception ex) {
                // Never delete the file on failure: admin can recover it manually.
                plugin.getLogger().severe("Could not restore survival inventory for " + p.getName()
                        + " (" + id + "). Keeping the state file for manual recovery: " + ex.getMessage());
                p.setGameMode(GameMode.SURVIVAL);
            }
        } else {
            p.setGameMode(GameMode.SURVIVAL);
            ok = true; // nothing to restore, nothing to keep
        }

        if (plugin.getConfig().getBoolean("safety.clear-potion-effects-on-exit", true)) {
            for (PotionEffect effect : p.getActivePotionEffects()) {
                p.removePotionEffect(effect.getType());
            }
        }

        p.updateInventory();

        Location back = state != null ? state.returnLocation() : null;
        if (back == null || back.getWorld() == null || wm().isCreativeWorld(back.getWorld())) {
            teleportFallback(p);
        } else {
            p.teleport(back);
        }

        if (ok) {
            states().delete(id);
            plugin.send(p, "exit");
        }
    }

    private void teleportFallback(Player p) {
        String name = plugin.getConfig().getString("fallback-return-world", "world");
        World w = Bukkit.getWorld(name);
        if (w != null) {
            p.teleport(w.getSpawnLocation());
        }
    }

    /** Remembers where a player was just BEFORE teleporting into the dimension. */
    public void recordReturn(UUID id, Location location) {
        pendingReturn.put(id, location.clone());
    }

    public void forget(UUID id) {
        pendingReturn.remove(id);
    }

    /** Pads or truncates a restored array so it always fits the target inventory. */
    private static ItemStack[] fit(ItemStack[] items, int size) {
        ItemStack[] out = new ItemStack[size];
        int n = Math.min(items.length, size);
        for (int i = 0; i < n; i++) {
            out[i] = items[i];
        }
        return out;
    }
}
