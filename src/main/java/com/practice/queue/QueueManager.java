package com.practice.queue;

import com.practice.PracticePlugin;
import com.practice.arena.Arena;
import com.practice.kit.Kit;
import com.practice.party.Party;
import com.practice.profile.PlayerState;
import com.practice.profile.Profile;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class QueueManager {

    private static class Entry {
        final UUID id;
        final long since;
        final int elo;
        final Party party; // solo en 2v2

        Entry(UUID id, long since, int elo, Party party) {
            this.id = id;
            this.since = since;
            this.elo = elo;
            this.party = party;
        }
    }

    private final PracticePlugin plugin;
    private final Map<String, List<Entry>> queues = new HashMap<String, List<Entry>>();

    public QueueManager(PracticePlugin plugin) {
        this.plugin = plugin;
        new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(plugin, 20L, 10L);
    }

    private String key(Kit kit, QueueMode mode) {
        String c = mode == QueueMode.RANKED ? "r" : mode == QueueMode.DUO ? "d" : "u";
        return kit.getName() + ":" + c;
    }

    private List<Entry> list(String key) {
        List<Entry> l = queues.get(key);
        if (l == null) {
            l = new ArrayList<Entry>();
            queues.put(key, l);
        }
        return l;
    }

    // ------------------------------------------------------------------ Solo (Unranked / Ranked)

    public void join(Player p, Kit kit, boolean ranked) {
        Profile pr = plugin.getProfiles().get(p);
        if (pr.getState() != PlayerState.LOBBY || pr.isStaffMode()) {
            plugin.msg(p, "&cSolo podes entrar a la cola desde el lobby (y fuera del modo staff).");
            return;
        }
        if (plugin.getParties().get(p) != null) {
            plugin.msg(p, "&cEstas en una party. Usa las opciones de la party o salite con el item de &cSalir de la party&c.");
            return;
        }
        if (!kit.isEnabled() || !kit.isQueueable()) {
            plugin.msg(p, "&cEse kit no esta disponible para colas (es solo para TeamFights o esta deshabilitado).");
            return;
        }
        if (ranked && !kit.isRanked()) {
            plugin.msg(p, "&cEse kit no esta disponible en ranked.");
            return;
        }
        QueueMode mode = ranked ? QueueMode.RANKED : QueueMode.UNRANKED;
        list(key(kit, mode)).add(new Entry(p.getUniqueId(), System.currentTimeMillis(), pr.getElo(kit.getName()), null));
        pr.setQueue(kit.getName(), ranked, false);
        pr.setState(PlayerState.QUEUE);
        plugin.getLobby().giveItems(p, "queue");
        plugin.msg(p, "&aBuscando match &7(" + (ranked ? "&bRanked" : "&aUnranked") + "&7) con el kit " + kit.getDisplay() + "&7...");
    }

    // ------------------------------------------------------------------ 2v2 (party de exactamente 2)

    public void joinDuo(Player leader, Kit kit) {
        Party party = plugin.getParties().get(leader);
        if (party == null || !party.isLeader(leader.getUniqueId())) {
            plugin.msg(leader, "&cSolo el lider de la party puede buscar 2v2.");
            return;
        }
        if (party.size() != 2) {
            plugin.msg(leader, "&cLa party debe tener exactamente 2 jugadores para 2v2 (tiene " + party.size() + ").");
            return;
        }
        if (!kit.isEnabled() || !kit.isQueueable()) {
            plugin.msg(leader, "&cEse kit no esta disponible para 2v2.");
            return;
        }
        List<Player> members = new ArrayList<Player>();
        for (UUID u : party.getMembers()) {
            Player m = Bukkit.getPlayer(u);
            if (m == null) {
                plugin.msg(leader, "&cUn miembro de la party esta desconectado.");
                return;
            }
            if (plugin.getProfiles().get(m).getState() != PlayerState.LOBBY) {
                plugin.msg(leader, "&c" + m.getName() + " no esta en el lobby.");
                return;
            }
            members.add(m);
        }
        list(key(kit, QueueMode.DUO)).add(new Entry(leader.getUniqueId(), System.currentTimeMillis(), 0, party));
        for (Player m : members) {
            Profile pm = plugin.getProfiles().get(m);
            pm.setQueue(kit.getName(), false, true);
            pm.setState(PlayerState.QUEUE);
            plugin.getLobby().giveItems(m, "queue");
            plugin.msg(m, "&aBuscando &d2v2 &7con el kit " + kit.getDisplay() + "&7...");
        }
    }

    /** Saca a toda la party de la cola 2v2 y los devuelve al lobby. */
    public void cancelParty(Party party, boolean notify) {
        if (party == null) return;
        for (List<Entry> l : queues.values()) {
            for (int i = l.size() - 1; i >= 0; i--) {
                if (l.get(i).party == party) l.remove(i);
            }
        }
        for (UUID u : new ArrayList<UUID>(party.getMembers())) {
            Player m = Bukkit.getPlayer(u);
            if (m == null) continue;
            Profile pm = plugin.getProfiles().get(m);
            if (pm.getState() == PlayerState.QUEUE && pm.isQueueTeam()) {
                pm.clearQueue();
                pm.setState(PlayerState.LOBBY);
                plugin.getLobby().refreshItems(m);
                if (notify) plugin.msg(m, "&cLa party salio de la cola 2v2.");
            }
        }
    }

    // ------------------------------------------------------------------ Comunes

    public void leave(Player p, boolean notify) {
        Profile pr = plugin.getProfiles().get(p);
        if (pr.getState() != PlayerState.QUEUE) return;
        if (pr.isQueueTeam()) {
            cancelParty(plugin.getParties().get(p), notify);
            return;
        }
        remove(p.getUniqueId());
        pr.clearQueue();
        pr.setState(PlayerState.LOBBY);
        plugin.getLobby().refreshItems(p);
        if (notify) plugin.msg(p, "&cSaliste de la cola.");
    }

    /** Quita al jugador de las colas solo (sin tocar su estado). */
    public void remove(UUID id) {
        for (List<Entry> l : queues.values()) {
            for (int i = l.size() - 1; i >= 0; i--) {
                if (l.get(i).party == null && l.get(i).id.equals(id)) l.remove(i);
            }
        }
    }

    public int countAll() {
        int n = 0;
        for (List<Entry> l : queues.values()) {
            for (Entry e : l) n += e.party != null ? e.party.size() : 1;
        }
        return n;
    }

    public int count(Kit kit, QueueMode mode) {
        List<Entry> l = queues.get(key(kit, mode));
        if (l == null) return 0;
        return mode == QueueMode.DUO ? l.size() * 2 : l.size();
    }

    /** Rango de ELO actual de busqueda para un jugador en cola. */
    public int currentRange(long since) {
        int base = plugin.getConfig().getInt("ranked.elo-range", 100);
        int expand = plugin.getConfig().getInt("ranked.range-expand-per-5s", 50);
        int max = plugin.getConfig().getInt("ranked.max-range", 600);
        long secs = (System.currentTimeMillis() - since) / 1000L;
        return (int) Math.min(max, base + (secs / 5) * expand);
    }

    // ------------------------------------------------------------------ Matchmaking

    private void tick() {
        for (Map.Entry<String, List<Entry>> e : queues.entrySet()) {
            String[] parts = e.getKey().split(":");
            Kit kit = plugin.getKits().get(parts[0]);
            List<Entry> list = e.getValue();
            if (parts[1].equals("d")) {
                tickDuo(kit, list);
                continue;
            }
            boolean ranked = parts[1].equals("r");

            for (int i = list.size() - 1; i >= 0; i--) {
                if (Bukkit.getPlayer(list.get(i).id) == null) list.remove(i);
            }
            if (kit == null || list.size() < 2) continue;

            Entry fa = null;
            Entry fb = null;
            outer:
            for (int i = 0; i < list.size(); i++) {
                for (int j = i + 1; j < list.size(); j++) {
                    Entry a = list.get(i);
                    Entry b = list.get(j);
                    if (ranked) {
                        long oldest = Math.min(a.since, b.since);
                        int range = currentRange(oldest);
                        if (Math.abs(a.elo - b.elo) > range) continue;
                    }
                    fa = a;
                    fb = b;
                    break outer;
                }
            }
            if (fa == null) continue;

            Arena arena = plugin.getArenas().getFree(kit.getArenaType());
            if (arena == null) continue; // esperan a que se libere una arena de ese tipo

            list.remove(fa);
            list.remove(fb);
            plugin.getMatches().create(Arrays.asList(fa.id), Arrays.asList(fb.id), kit, ranked, arena);
        }
    }

    private void tickDuo(Kit kit, List<Entry> list) {
        for (int i = list.size() - 1; i >= 0; i--) {
            if (i >= list.size()) continue;
            Entry en = list.get(i);
            if (!validParty(en)) cancelParty(en.party, true);
        }
        if (kit == null || list.size() < 2) return;
        Entry a = list.get(0);
        Entry b = list.get(1);
        Arena arena = plugin.getArenas().getFree(kit.getArenaType());
        if (arena == null) return;
        list.remove(a);
        list.remove(b);
        plugin.getMatches().create(new ArrayList<UUID>(a.party.getMembers()),
                new ArrayList<UUID>(b.party.getMembers()), kit, false, arena);
    }

    private boolean validParty(Entry en) {
        if (en.party == null || en.party.size() != 2) return false;
        for (UUID u : en.party.getMembers()) {
            if (Bukkit.getPlayer(u) == null) return false;
        }
        return true;
    }
}
