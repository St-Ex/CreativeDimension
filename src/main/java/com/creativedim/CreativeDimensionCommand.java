package com.creativedim;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;

public final class CreativeDimensionCommand implements CommandExecutor, TabCompleter {

    private final CreativeDimensionPlugin plugin;

    public CreativeDimensionCommand(CreativeDimensionPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        if (!p.hasPermission("creativedimension.use")) {
            plugin.send(p, "no-permission");
            return true;
        }

        CreativeWorldManager wm = plugin.worldManager();
        if (wm.world() == null) {
            plugin.send(p, "no-world");
            return true;
        }

        if (wm.isCreativeWorld(p.getWorld())) {
            leave(p);
        } else {
            Location spawn = wm.spawn();
            if (spawn == null) {
                plugin.send(p, "no-world");
                return true;
            }
            // World change fires -> normalization snapshots and applies creative mode.
            p.teleport(spawn);
        }
        return true;
    }

    private void leave(Player p) {
        CreativeWorldManager wm = plugin.worldManager();
        PlayerStateManager.PlayerState state = plugin.stateManager().load(p.getUniqueId());
        Location back = state != null ? state.returnLocation() : null;

        if (back != null && back.getWorld() != null && !wm.isCreativeWorld(back.getWorld())) {
            // World change fires -> normalization restores the survival state.
            p.teleport(back);
            return;
        }

        String fallback = plugin.getConfig().getString("fallback-return-world", "world");
        World w = Bukkit.getWorld(fallback);
        if (w != null) {
            p.teleport(w.getSpawnLocation());
        } else {
            plugin.send(p, "no-world");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return List.of();
    }
}
