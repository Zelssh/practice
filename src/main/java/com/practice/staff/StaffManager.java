package com.practice.staff;

import com.practice.PracticePlugin;
import com.practice.profile.PlayerState;
import com.practice.profile.Profile;
import com.practice.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Herramientas de staff: modo staff (/staff), vanish, freeze y chat de staff (/schat).
 * Permiso: staff.use (los OPs siempre pueden).
 */
public class StaffManager {

    private final PracticePlugin plugin;
    private final Map<UUID, Long> frozen = new HashMap<UUID, Long>();
    private final Map<UUID, Long> lastMessage = new HashMap<UUID, Long>();
    private final Set<UUID> timeUp = new HashSet<UUID>();
    private final Set<UUID> staffChat = new HashSet<UUID>();

    public StaffManager(PracticePlugin plugin) {
        this.plugin = plugin;
        new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    public boolean isStaff(CommandSender s) {
        return s.isOp() || s.hasPermission("staff.use");
    }

    public boolean isFrozen(UUID u) {
        return frozen.containsKey(u);
    }

    // ------------------------------------------------------------------ Modo staff

    public void toggleStaffMode(Player p) {
        Profile pr = plugin.getProfiles().get(p);
        if (pr.isStaffMode()) {
            pr.setStaffMode(false);
            if (pr.isVanished()) {
                pr.setVanished(false);
                plugin.getLobby().refreshVisibility(p);
            }
            p.setFlying(false);
            p.setAllowFlight(false);
            plugin.getLobby().giveItems(p, plugin.getLobby().lobbySection(p));
            p.sendMessage(Util.color(plugin.getConfig().getString("staff.mode-disabled-message", "&cModo staff DESACTIVADO.")));
            return;
        }
        if (pr.getState() != PlayerState.LOBBY || plugin.getParties().get(p) != null) {
            plugin.msg(p, "&cSolo podes activar el modo staff desde el lobby y sin party.");
            return;
        }
        pr.setStaffMode(true);
        giveItems(p);
        p.sendMessage(Util.color(plugin.getConfig().getString("staff.mode-enabled-message", "&aModo staff ACTIVADO.")));
    }

    /** Hotbar de staff (config.yml > items.staff). */
    public void giveItems(Player p) {
        Profile pr = plugin.getProfiles().get(p);
        p.getInventory().clear();
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("items.staff");
        if (s != null) {
            for (String key : s.getKeys(false)) {
                ConfigurationSection it = s.getConfigurationSection(key);
                if (it == null) continue;
                int slot = it.getInt("slot", 0);
                if (slot < 0 || slot > 8) continue;
                boolean isVanish = "VANISH".equalsIgnoreCase(it.getString("action"));
                p.getInventory().setItem(slot, isVanish ? vanishItem(pr) : Util.itemFromConfig(it));
            }
        }
        p.setAllowFlight(true);
        p.updateInventory();
    }

    private ItemStack vanishItem(Profile pr) {
        ConfigurationSection v = plugin.getConfig().getConfigurationSection(pr.isVanished() ? "staff.vanish-on" : "staff.vanish-off");
        return v != null ? Util.itemFromConfig(v) : new ItemStack(Material.INK_SACK, 1, (short) (pr.isVanished() ? 10 : 8));
    }

    public void toggleVanish(Player p) {
        Profile pr = plugin.getProfiles().get(p);
        pr.setVanished(!pr.isVanished());
        plugin.getLobby().refreshVisibility(p);
        if (pr.isStaffMode() && pr.getState() == PlayerState.LOBBY) {
            ConfigurationSection s = plugin.getConfig().getConfigurationSection("items.staff");
            if (s != null) {
                for (String key : s.getKeys(false)) {
                    if ("VANISH".equalsIgnoreCase(s.getString(key + ".action"))) {
                        p.getInventory().setItem(s.getInt(key + ".slot", 1), vanishItem(pr));
                    }
                }
            }
            p.updateInventory();
        }
        p.sendMessage(Util.color(pr.isVanished()
                ? "&aVanish &lACTIVADO&a: los jugadores ya no te ven."
                : "&cVanish &lDESACTIVADO&c: los jugadores te ven."));
    }

    // ------------------------------------------------------------------ Freeze

    public void toggleFreeze(String staffName, Player target) {
        UUID id = target.getUniqueId();
        if (frozen.containsKey(id)) {
            frozen.remove(id);
            lastMessage.remove(id);
            timeUp.remove(id);
            for (String line : plugin.getConfig().getStringList("freeze.unfreeze-message")) {
                target.sendMessage(Util.color(line.replace("%staff%", staffName).replace("%player%", target.getName())));
            }
            notifyStaff("&a" + staffName + " &7descongelo a &a" + target.getName() + "&7.");
            return;
        }
        if (isStaff(target)) {
            notifyStaff("&c" + staffName + "&7: no se puede congelar a otro staff.");
            return;
        }
        long now = System.currentTimeMillis();
        frozen.put(id, now);
        lastMessage.put(id, now);
        timeUp.remove(id);
        sendFrozenMessage(target);
        notifyStaff("&c" + staffName + " &7congelo a &c" + target.getName() + "&7.");
    }

    public void sendFrozenMessage(Player p) {
        String time = timeLeft(p.getUniqueId());
        String discord = plugin.getConfig().getString("freeze.discord", "");
        for (String line : plugin.getConfig().getStringList("freeze.message")) {
            p.sendMessage(Util.color(line.replace("%discord%", discord)
                    .replace("%time%", time).replace("%player%", p.getName())));
        }
    }

    private String timeLeft(UUID u) {
        Long start = frozen.get(u);
        if (start == null) return "0s";
        int limit = plugin.getConfig().getInt("freeze.time-limit-seconds", 300);
        long elapsed = (System.currentTimeMillis() - start) / 1000L;
        long left = Math.max(0, limit - elapsed);
        return left >= 60 ? (left / 60) + "m " + (left % 60) + "s" : left + "s";
    }

    private void tick() {
        if (frozen.isEmpty()) return;
        long now = System.currentTimeMillis();
        long interval = Math.max(1, plugin.getConfig().getInt("freeze.message-interval-seconds", 10)) * 1000L;
        int limit = plugin.getConfig().getInt("freeze.time-limit-seconds", 300);
        for (UUID u : new ArrayList<UUID>(frozen.keySet())) {
            Player p = Bukkit.getPlayer(u);
            if (p == null) continue;
            Long last = lastMessage.get(u);
            if (last == null || now - last >= interval) {
                sendFrozenMessage(p);
                lastMessage.put(u, now);
            }
            if (limit > 0 && !timeUp.contains(u) && (now - frozen.get(u)) / 1000L >= limit) {
                timeUp.add(u);
                notifyStaff("&cSe acabo el tiempo de freeze de &f" + p.getName() + "&c.");
            }
        }
    }

    /** Llamar al desconectarse un jugador. */
    public void onQuit(Player p) {
        UUID u = p.getUniqueId();
        staffChat.remove(u);
        if (frozen.remove(u) != null) {
            lastMessage.remove(u);
            timeUp.remove(u);
            notifyStaff("&c" + p.getName() + " &7se desconecto estando congelado!");
            String cmd = plugin.getConfig().getString("freeze.quit-command", "");
            if (cmd != null && !cmd.trim().isEmpty()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
            }
        }
    }

    // ------------------------------------------------------------------ Chat de staff

    /** @return true si quedo activado el modo "todo lo que escribo va al staff chat". */
    public boolean toggleStaffChat(Player p) {
        UUID u = p.getUniqueId();
        if (staffChat.remove(u)) return false;
        staffChat.add(u);
        return true;
    }

    public boolean isStaffChatOn(UUID u) {
        return staffChat.contains(u);
    }

    public void sendStaffChat(String playerName, String message) {
        String fmt = plugin.getConfig().getString("staff.chat-format", "&8[&cStaffChat&8] &c%player%&7: &f%message%");
        broadcastToStaff(Util.color(fmt.replace("%player%", playerName)).replace("%message%", message));
    }

    /** Lo que escribe un jugador congelado: solo lo ven el staff y el propio jugador. */
    public void sendFrozenChat(Player p, String message) {
        String fmt = plugin.getConfig().getString("freeze.chat-format", "&8[&bFrozen&8] &f%player%&7: &f%message%");
        String out = Util.color(fmt.replace("%player%", p.getName())).replace("%message%", message);
        broadcastToStaff(out);
        if (!isStaff(p)) p.sendMessage(out);
    }

    public void notifyStaff(String message) {
        broadcastToStaff(Util.color("&8[&cStaff&8] &7" + message));
    }

    private void broadcastToStaff(String colored) {
        for (Player o : Util.online()) {
            if (isStaff(o)) o.sendMessage(colored);
        }
        Bukkit.getConsoleSender().sendMessage(colored);
    }
}
