package com.creativedim;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.PortalCreateEvent;

import java.util.Locale;

public final class DimensionListener implements Listener {

    private final CreativeDimensionPlugin plugin;

    public DimensionListener(CreativeDimensionPlugin plugin) {
        this.plugin = plugin;
    }

    private CreativeWorldManager wm() {
        return plugin.worldManager();
    }

    private PlayerStateManager states() {
        return plugin.stateManager();
    }

    private boolean safety(String key, boolean def) {
        return plugin.getConfig().getBoolean("safety." + key, def);
    }

    private boolean bypass(Player p) {
        return p.hasPermission("creativedimension.bypass");
    }

    // ------------------------------------------------------------------
    // Entering / leaving: one normalization point covers every path
    // (command, teleport, Multiverse, portals, respawn, join, plugins)
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent e) {
        plugin.service().normalize(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        plugin.service().normalize(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        plugin.getServer().getScheduler().runTask(plugin, () -> plugin.service().normalize(p));
    }

    // Remember where the player came from, BEFORE the world change happens.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (e.getTo() == null || !wm().isCreativeWorld(e.getTo().getWorld())) {
            return;
        }
        if (wm().isCreativeWorld(e.getFrom().getWorld())) {
            return; // already inside
        }
        Player p = e.getPlayer();
        if (states().hasState(p)) {
            return; // already has a pending survival state
        }
        plugin.service().recordReturn(p.getUniqueId(), e.getFrom());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.service().forget(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------
    // No object from the dimension may hit the ground
    // ------------------------------------------------------------------

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (!safety("block-item-drops", true)) {
            return;
        }
        if (!wm().isCreativeWorld(e.getPlayer().getWorld())) {
            return;
        }
        e.setCancelled(true);
        plugin.send(e.getPlayer(), "drop-blocked");
    }

    @EventHandler(ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        if (!safety("clear-death-drops", true)) {
            return;
        }
        if (!wm().isCreativeWorld(e.getEntity().getWorld())) {
            return;
        }
        e.getDrops().clear();
        e.setDroppedExp(0);
    }

    // ------------------------------------------------------------------
    // Ender chests are per-player and shared across worlds: hard block
    // ------------------------------------------------------------------

    @EventHandler(ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent e) {
        if (!safety("block-ender-chest", true)) {
            return;
        }
        if (!(e.getPlayer() instanceof Player p)) {
            return;
        }
        if (!wm().isCreativeWorld(p.getWorld())) {
            return;
        }
        if (e.getInventory().getType() == InventoryType.ENDER_CHEST) {
            e.setCancelled(true);
            plugin.send(p, "ender-chest-blocked");
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (!safety("block-ender-chest", true)) {
            return;
        }
        if (!wm().isCreativeWorld(e.getPlayer().getWorld())) {
            return;
        }
        if (e.getClickedBlock() != null && e.getClickedBlock().getType() == Material.ENDER_CHEST) {
            e.setUseInteractedBlock(Event.Result.DENY);
            plugin.send(e.getPlayer(), "ender-chest-blocked");
        }
    }

    // ------------------------------------------------------------------
    // Portals: the only sanctioned way out is /cd
    // ------------------------------------------------------------------

    @EventHandler(ignoreCancelled = true)
    public void onPortalUse(PlayerPortalEvent e) {
        if (!safety("block-portals", true)) {
            return;
        }
        if (!wm().isCreativeWorld(e.getPlayer().getWorld())) {
            return;
        }
        e.setCancelled(true);
        plugin.send(e.getPlayer(), "portal-blocked");
    }

    @EventHandler(ignoreCancelled = true)
    public void onPortalCreate(PortalCreateEvent e) {
        if (!safety("block-portals", true)) {
            return;
        }
        if (!wm().isCreativeWorld(e.getWorld())) {
            return;
        }
        e.setCancelled(true);
    }

    // ------------------------------------------------------------------
    // Command blacklist while inside the dimension
    // ------------------------------------------------------------------

    @EventHandler(ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (bypass(p)) {
            return;
        }
        if (!wm().isCreativeWorld(p.getWorld())) {
            return;
        }

        String raw = e.getMessage().substring(1).trim();
        if (raw.isEmpty()) {
            return;
        }
        String name = raw.split(" ")[0].toLowerCase(Locale.ROOT);
        if (name.contains(":")) {
            name = name.substring(name.indexOf(':') + 1);
        }

        for (String blocked : plugin.getConfig().getStringList("safety.blocked-commands")) {
            if (name.equalsIgnoreCase(blocked)) {
                e.setCancelled(true);
                plugin.send(p, "command-blocked");
                return;
            }
        }
    }

    // ------------------------------------------------------------------
    // Gamemode is managed by the plugin, in both directions
    // ------------------------------------------------------------------

    @EventHandler(ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent e) {
        Player p = e.getPlayer();
        if (bypass(p)) {
            return;
        }

        boolean inCreative = wm().isCreativeWorld(p.getWorld());
        boolean newCreative = e.getNewGameMode() == GameMode.CREATIVE;

        if (inCreative && safety("enforce-creative-inside", true) && !newCreative) {
            e.setCancelled(true);
            plugin.send(p, "gamemode-blocked");
        } else if (!inCreative && safety("restrict-creative-to-dimension", true)
                && newCreative && !states().hasState(p)) {
            e.setCancelled(true);
            plugin.send(p, "gamemode-blocked");
        }
    }
}
