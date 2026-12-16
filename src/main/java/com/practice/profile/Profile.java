package com.practice.profile;

import com.practice.PracticePlugin;
import com.practice.match.Match;

import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class Profile {

    private final UUID id;
    private String name;
    private PlayerState state = PlayerState.LOBBY;
    private Match match;

    // cola
    private String queueKit;
    private boolean queueRanked;
    private long queueSince;
    private boolean queueTeam;

    // stats
    private final Map<String, Integer> elo = new HashMap<String, Integer>();
    private int wins;
    private int losses;

    // editor de kits: distribucion personal del inventario por kit
    private final Map<String, ItemStack[]> layouts = new HashMap<String, ItemStack[]>();
    private String editingKit;

    // modo staff
    private boolean staffMode;
    private boolean vanished;

    // ultima vez que se le cambiaron los items de la hotbar (evita clicks accidentales)
    private long itemsGivenAt;

    public Profile(UUID id, String name) {
        this.id = id;
        this.name = name;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public PlayerState getState() { return state; }
    public void setState(PlayerState state) { this.state = state; }

    public Match getMatch() { return match; }
    public void setMatch(Match match) { this.match = match; }

    public String getQueueKit() { return queueKit; }
    public boolean isQueueRanked() { return queueRanked; }
    public long getQueueSince() { return queueSince; }

    public boolean isQueueTeam() { return queueTeam; }

    public void setQueue(String kit, boolean ranked) {
        setQueue(kit, ranked, false);
    }

    public void setQueue(String kit, boolean ranked, boolean team) {
        this.queueKit = kit;
        this.queueRanked = ranked;
        this.queueTeam = team;
        this.queueSince = System.currentTimeMillis();
    }

    public void clearQueue() {
        this.queueKit = null;
        this.queueTeam = false;
        this.queueSince = 0;
    }

    public int getElo(String kit) {
        Integer v = elo.get(kit.toLowerCase());
        return v == null ? PracticePlugin.get().getConfig().getInt("elo.start", 1000) : v;
    }

    public void setElo(String kit, int value) { elo.put(kit.toLowerCase(), Math.max(0, value)); }

    public Map<String, Integer> getEloMap() { return elo; }

    public String getEditingKit() { return editingKit; }
    public void setEditingKit(String editingKit) { this.editingKit = editingKit; }

    public boolean isStaffMode() { return staffMode; }
    public void setStaffMode(boolean staffMode) { this.staffMode = staffMode; }
    public boolean isVanished() { return vanished; }
    public void setVanished(boolean vanished) { this.vanished = vanished; }

    public long getItemsGivenAt() { return itemsGivenAt; }
    public void touchItems() { this.itemsGivenAt = System.currentTimeMillis(); }

    public Map<String, ItemStack[]> getLayouts() { return layouts; }

    public ItemStack[] getLayout(String kit) {
        ItemStack[] l = layouts.get(kit.toLowerCase());
        return l == null ? null : cloneArray(l);
    }

    public void setLayout(String kit, ItemStack[] layout) { layouts.put(kit.toLowerCase(), cloneArray(layout)); }
    public void removeLayout(String kit) { layouts.remove(kit.toLowerCase()); }

    private static ItemStack[] cloneArray(ItemStack[] src) {
        ItemStack[] out = new ItemStack[src.length];
        for (int i = 0; i < src.length; i++) out[i] = src[i] == null ? null : src[i].clone();
        return out;
    }

    public int getWins() { return wins; }
    public int getLosses() { return losses; }
    public void setWins(int wins) { this.wins = wins; }
    public void setLosses(int losses) { this.losses = losses; }
    public void addWin() { wins++; }
    public void addLoss() { losses++; }

    /** true si esta en un match pero ya murio, o si esta espectando. */
    public boolean isGhost() {
        if (state == PlayerState.SPECTATING) return true;
        return state == PlayerState.MATCH && match != null && !match.isAlive(id);
    }
}
