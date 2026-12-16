package com.practice.staff;

import com.practice.PracticePlugin;
import com.practice.profile.Profile;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.List;

public class StaffListener implements Listener {

    private final PracticePlugin plugin;

    public StaffListener(PracticePlugin plugin) {
        this.plugin = plugin;
    }

    /** Un jugador congelado no puede moverse (si puede girar la cabeza). */
    @EventHandler(priority = EventPriority.HIGH)
    public void onMove(PlayerMoveEvent e) {
        if (!plugin.getStaff().isFrozen(e.getPlayer().getUniqueId())) return;
        Location f = e.getFrom();
        Location t = e.getTo();
        if (f.getX() == t.getX() && f.getY() == t.getY() && f.getZ() == t.getZ()) return;
        Location n = f.clone();
        n.setYaw(t.getYaw());
        n.setPitch(t.getPitch());
        e.setTo(n);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (!plugin.getStaff().isFrozen(p.getUniqueId())) return;
        String raw = e.getMessage().substring(1).trim().toLowerCase();
        String label = raw.split(" ")[0];
        if (label.contains(":")) label = label.substring(label.indexOf(':') + 1);
        List<String> allowed = plugin.getConfig().getStringList("freeze.allowed-commands");
        for (String a : allowed) {
            if (a.equalsIgnoreCase(label)) return;
        }
        e.setCancelled(true);
        p.sendMessage(com.practice.util.Util.color("&cNo podes usar comandos mientras estas congelado."));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onChat(AsyncPlayerChatEvent e) {
        final Player p = e.getPlayer();
        final String msg = e.getMessage();
        if (plugin.getStaff().isFrozen(p.getUniqueId())) {
            e.setCancelled(true);
            Bukkit.getScheduler().runTask(plugin, new Runnable() {
                @Override
                public void run() {
                    plugin.getStaff().sendFrozenChat(p, msg);
                }
            });
        } else if (plugin.getStaff().isStaffChatOn(p.getUniqueId())) {
            e.setCancelled(true);
            Bukkit.getScheduler().runTask(plugin, new Runnable() {
                @Override
                public void run() {
                    plugin.getStaff().sendStaffChat(p.getName(), msg);
                }
            });
        }
    }

    /** Click derecho a un jugador con el item de Freeze (modo staff). */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        if (plugin.getStaff().isFrozen(p.getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        if (!(e.getRightClicked() instanceof Player)) return;
        Profile pr = plugin.getProfiles().get(p);
        if (!pr.isStaffMode() || !plugin.getStaff().isStaff(p)) return;
        if ("FREEZE".equalsIgnoreCase(plugin.getLobby().getAction(p, "staff"))) {
            e.setCancelled(true);
            plugin.getStaff().toggleFreeze(p.getName(), (Player) e.getRightClicked());
        }
    }
}
