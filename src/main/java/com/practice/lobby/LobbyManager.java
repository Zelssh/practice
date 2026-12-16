package com.practice.lobby;

import com.practice.PracticePlugin;
import com.practice.arena.Arena;
import com.practice.arena.ArenaType;
import com.practice.kit.Kit;
import com.practice.match.Match;
import com.practice.party.Party;
import com.practice.profile.PlayerState;
import com.practice.profile.Profile;
import com.practice.queue.QueueMode;
import com.practice.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class LobbyManager {

    private final PracticePlugin plugin;

    public LobbyManager(PracticePlugin plugin) {
        this.plugin = plugin;
    }

    public Location getLobbyLocation() {
        Location l = Util.deserialize(plugin.getConfig().getString("lobby", ""));
        if (l == null) l = Bukkit.getWorlds().get(0).getSpawnLocation();
        return l;
    }

    /** Seccion de items de config.yml que le corresponde al jugador en el lobby. */
    public String lobbySection(Player p) {
        if (plugin.getProfiles().get(p).isStaffMode()) return "staff";
        Party party = plugin.getParties().get(p);
        if (party == null) return "lobby";
        return party.isLeader(p.getUniqueId()) ? "party-leader" : "party-member";
    }

    /** Resetea al jugador, lo manda al spawn y le da los items de lobby (o de party). */
    public void sendToLobby(Player p) {
        Profile pr = plugin.getProfiles().get(p);
        plugin.getQueues().remove(p.getUniqueId());
        pr.clearQueue();
        pr.setMatch(null);
        pr.setState(PlayerState.LOBBY);
        Util.resetPlayer(p);
        p.teleport(getLobbyLocation());
        giveItems(p, lobbySection(p));
        p.getInventory().setHeldItemSlot(0);
        refreshVisibility(p);
        plugin.getScoreboards().create(p);
    }

    /** Vuelve a dar los items de lobby/party segun el estado actual (si esta en el lobby). */
    public void refreshItems(Player p) {
        Profile pr = plugin.getProfiles().get(p);
        if (pr.getState() == PlayerState.LOBBY) giveItems(p, lobbySection(p));
    }

    /** section: lobby | party-leader | party-member | queue | spectate (config.yml > items) */
    public void giveItems(Player p, String section) {
        if (section.equals("staff")) { // hotbar del modo staff (vanish segun estado)
            plugin.getStaff().giveItems(p);
            return;
        }
        plugin.getProfiles().get(p).touchItems(); // ver handleAction: evita clicks accidentales justo al cambiar la hotbar
        p.getInventory().clear();
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("items." + section);
        if (s != null) {
            for (String key : s.getKeys(false)) {
                ConfigurationSection it = s.getConfigurationSection(key);
                if (it == null) continue;
                int slot = it.getInt("slot", 0);
                if (slot < 0 || slot > 8) continue;
                p.getInventory().setItem(slot, Util.itemFromConfig(it));
            }
        }
        p.updateInventory();
    }

    /** Devuelve la accion del item que el jugador tiene en la mano (o null). */
    public String getAction(Player p, String section) {
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("items." + section);
        if (s == null) return null;
        int held = p.getInventory().getHeldItemSlot();
        for (String key : s.getKeys(false)) {
            if (s.getInt(key + ".slot", -1) == held) return s.getString(key + ".action");
        }
        return null;
    }

    public void handleAction(Player p, String action) {
        if (action == null) return;
        Profile pr = plugin.getProfiles().get(p);
        Party party = plugin.getParties().get(p);

        // Si la hotbar acaba de cambiar (ej. al terminar un match), se ignoran los clicks por un momento.
        // Asi un jugador que seguia clickeando (pociones, flechas...) no toca sin querer "Salir de la party".
        long delay = plugin.getConfig().getLong("item-click-delay-ms", 1000L);
        if (System.currentTimeMillis() - pr.getItemsGivenAt() < delay) return;

        if (action.equalsIgnoreCase("UNRANKED")) {
            openKitMenu(p, QueueMode.UNRANKED);
        } else if (action.equalsIgnoreCase("RANKED")) {
            openKitMenu(p, QueueMode.RANKED);
        } else if (action.equalsIgnoreCase("VANISH")) {
            if (plugin.getStaff().isStaff(p)) plugin.getStaff().toggleVanish(p);
        } else if (action.equalsIgnoreCase("STAFF_EXIT")) {
            if (pr.isStaffMode()) plugin.getStaff().toggleStaffMode(p);
        } else if (action.equalsIgnoreCase("FREEZE")) {
            p.sendMessage(Util.color("&bHaz click derecho sobre un jugador para congelarlo/descongelarlo."));
        } else if (action.equalsIgnoreCase("EDITOR")) {
            if (party != null) {
                plugin.msg(p, "&cSalite de la party para editar kits.");
                return;
            }
            openKitMenu(p, QueueMode.EDIT);
        } else if (action.equalsIgnoreCase("PARTY")) {
            plugin.getParties().create(p);
            if (plugin.getParties().get(p) != null) {
                p.sendMessage(Util.color("&7Invita jugadores con &f/party invite <jugador>&7. Usa los items para elegir el modo."));
            }
        } else if (action.equalsIgnoreCase("PARTY_2V2")) {
            if (party == null || !party.isLeader(p.getUniqueId())) return;
            if (party.size() != 2) {
                plugin.msg(p, "&cLa party debe tener exactamente 2 jugadores para 2v2 (tiene " + party.size() + ").");
                return;
            }
            openKitMenu(p, QueueMode.DUO);
        } else if (action.equalsIgnoreCase("PARTY_TEAMFIGHT")) {
            if (party == null || !party.isLeader(p.getUniqueId())) return;
            if (party.size() < 2) {
                plugin.msg(p, "&cNecesitas al menos 2 jugadores en la party para un TeamFight.");
                return;
            }
            openMapMenu(p);
        } else if (action.equalsIgnoreCase("PARTY_CLASSES")) {
            if (party == null || !party.isLeader(p.getUniqueId())) return;
            openClassMenu(p, party);
        } else if (action.equalsIgnoreCase("PARTY_INFO")) {
            plugin.getParties().info(p);
        } else if (action.equalsIgnoreCase("PARTY_LEAVE")) {
            plugin.getParties().leave(p);
        } else if (action.equalsIgnoreCase("LEAVE_QUEUE")) {
            plugin.getQueues().leave(p, true);
        } else if (action.equalsIgnoreCase("LEAVE_SPECTATE")) {
            if (pr.isGhost()) sendToLobby(p);
        }
    }

    // ------------------------------------------------------------------ Menu de kits (Unranked / Ranked / 2v2)

    public void openKitMenu(Player p, QueueMode mode) {
        boolean ranked = mode == QueueMode.RANKED;
        List<Kit> list = new ArrayList<Kit>();
        for (Kit k : plugin.getKits().all()) {
            if (!k.isEnabled() || !k.isQueueable()) continue;
            if (ranked && !k.isRanked()) continue;
            if (mode == QueueMode.EDIT && !k.hasItems()) continue; // Sumo/Boxing no tienen nada que editar
            list.add(k);
        }
        if (list.isEmpty()) {
            plugin.msg(p, "&cNo hay kits disponibles.");
            return;
        }
        Profile pr = plugin.getProfiles().get(p);
        KitMenu holder = new KitMenu(mode);
        int size = Math.max(9, ((list.size() + 8) / 9) * 9);
        if (size > 54) size = 54;
        String titleKey = ranked ? "menu.ranked-title" : mode == QueueMode.DUO ? "menu.duo-title"
                : mode == QueueMode.EDIT ? "menu.editor-title" : "menu.unranked-title";
        Inventory inv = Bukkit.createInventory(holder, size, title(plugin.getConfig().getString(titleKey, "Kits")));
        holder.setInventory(inv);

        int slot = 0;
        for (Kit k : list) {
            if (slot >= size) break;
            ItemStack icon = k.getIcon() != null ? k.getIcon().clone() : new ItemStack(Material.DIAMOND_SWORD);
            ItemMeta meta = icon.getItemMeta();
            meta.setDisplayName(Util.color(k.getDisplay()));
            List<String> lore = new ArrayList<String>();
            if (mode == QueueMode.EDIT) {
                lore.add(Util.color("&7Reorganiza los items a tu gusto"));
                lore.add("");
                lore.add(Util.color("&eClick para editar"));
            } else {
                lore.add(Util.color("&7En cola: &f" + plugin.getQueues().count(k, mode)));
                lore.add(Util.color("&7Jugando: &f" + plugin.getMatches().countPlayers(k)));
                if (ranked) lore.add(Util.color("&7Tu ELO: &6" + pr.getElo(k.getName())));
                lore.add("");
                lore.add(Util.color("&eClick para buscar match"));
            }
            meta.setLore(lore);
            icon.setItemMeta(meta);
            inv.setItem(slot, icon);
            holder.getSlots().put(slot, k);
            slot++;
        }
        p.openInventory(inv);
    }

    // ------------------------------------------------------------------ Menu de mapas (TeamFight)

    public void openMapMenu(Player p) {
        List<Arena> list = new ArrayList<Arena>();
        for (Arena a : plugin.getArenas().all()) {
            if (!a.getType().isTeamFightMap() || !a.isReady()) continue; // solo mapas TEAMFIGHT (y Citadel)
            list.add(a);
        }
        if (list.isEmpty()) {
            plugin.msg(p, "&cNo hay mapas de TeamFight. Crealos con &f/arena create <nombre> set TEAMFIGHT&c.");
            return;
        }
        MapMenu holder = new MapMenu();
        int size = Math.max(9, ((list.size() + 8) / 9) * 9);
        if (size > 54) size = 54;
        Inventory inv = Bukkit.createInventory(holder, size, title(plugin.getConfig().getString("menu.map-title", "Mapas")));
        holder.setInventory(inv);

        int slot = 0;
        for (Arena a : list) {
            if (slot >= size) break;
            int data = a.getType() == ArenaType.CITADEL ? 14 : 11;
            List<String> lore = new ArrayList<String>();
            lore.add("&7Tipo: &f" + a.getType().getDisplay());
            lore.add(a.getType() == ArenaType.CITADEL ? "&7Ender pearls: &cNo" : "&7Ender pearls: &aSi");
            lore.add(a.isInUse() ? "&cEn uso" : "&aLibre");
            lore.add("");
            lore.add(a.isInUse() ? "&7No disponible ahora" : "&eClick para empezar");
            inv.setItem(slot, Util.item(Material.WOOL, 1, data, "&f" + a.getName(), lore));
            holder.getSlots().put(slot, a);
            slot++;
        }
        p.openInventory(inv);
    }

    // ------------------------------------------------------------------ Menu de clases (TeamFight kits)

    public void openClassMenu(Player p, Party party) {
        if (plugin.getKits().teamfightKits().isEmpty()) {
            plugin.msg(p, "&cNo hay kits de TeamFight configurados.");
            return;
        }
        ClassMenu holder = new ClassMenu();
        int count = Math.min(party.size(), 54);
        int size = Math.max(9, ((count + 8) / 9) * 9);
        Inventory inv = Bukkit.createInventory(holder, size, title(plugin.getConfig().getString("menu.class-title", "Clases")));
        holder.setInventory(inv);

        int slot = 0;
        for (UUID u : party.getMembers()) {
            if (slot >= size) break;
            inv.setItem(slot, buildHead(party, u));
            holder.getSlots().put(slot, u);
            slot++;
        }
        p.openInventory(inv);
    }

    /** Cabeza del jugador con su clase actual. */
    public ItemStack buildHead(Party party, UUID u) {
        Player m = Bukkit.getPlayer(u);
        String name = m != null ? m.getName() : plugin.getProfiles().getOrLoad(u).getName();
        Kit k = plugin.getParties().classKit(party, u);
        ItemStack head = new ItemStack(Material.SKULL_ITEM, 1, (short) 3);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwner(name);
        meta.setDisplayName(Util.color((party.isLeader(u) ? "&6" : "&f") + name));
        List<String> lore = new ArrayList<String>();
        lore.add(Util.color("&7Clase: " + (k != null ? k.getDisplay() : "&7-")));
        lore.add("");
        lore.add(Util.color("&eClick izquierdo: siguiente clase"));
        lore.add(Util.color("&eClick derecho: clase anterior"));
        meta.setLore(lore);
        head.setItemMeta(meta);
        return head;
    }

    private String title(String raw) {
        String t = Util.color(raw);
        return t.length() > 32 ? t.substring(0, 32) : t;
    }

    // ------------------------------------------------------------------ Visibilidad

    /** Recalcula quien ve a quien para este jugador (en ambos sentidos). */
    public void refreshVisibility(Player p) {
        Profile pp = plugin.getProfiles().get(p);
        for (Player o : Util.online()) {
            if (o.equals(p)) continue;
            Profile po = plugin.getProfiles().get(o);
            apply(p, o, canSee(p, pp, o, po));
            apply(o, p, canSee(o, po, p, pp));
        }
    }

    private boolean canSee(Player viewer, Profile pv, Player other, Profile po) {
        // Staff en vanish: solo otros staff los ven
        if (po.isVanished() && !plugin.getStaff().isStaff(viewer)) return false;
        Match mv = pv.getMatch();
        Match mo = po.getMatch();
        if (mv == null && mo == null) return true;
        if (mv != mo) return false;
        return mv.canSee(viewer.getUniqueId(), other.getUniqueId());
    }

    private void apply(Player viewer, Player target, boolean show) {
        boolean sees = viewer.canSee(target);
        if (show && !sees) viewer.showPlayer(target);
        else if (!show && sees) viewer.hidePlayer(target);
    }
}
