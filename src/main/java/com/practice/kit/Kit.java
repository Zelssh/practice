package com.practice.kit;

import com.practice.arena.ArenaType;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class Kit {

    /** Reglas especiales del kit. */
    public enum Rule {
        NORMAL,
        /** Sin dano; se pierde al caer al agua/vacio. */
        SUMO,
        /** Sin dano; gana quien llegue primero a X golpes (boxing.hits). */
        BOXING;

        public static Rule parse(String s) {
            if (s == null) return null;
            try {
                return valueOf(s.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    private final String name;
    private String display;
    private ItemStack icon;
    private ItemStack[] contents = new ItemStack[36];
    private ItemStack[] armor = new ItemStack[4];
    private boolean ranked = true;
    private boolean enabled = true;
    /** Aparece en los menus de Unranked / Ranked / 2v2. */
    private boolean queueable = true;
    /** Se puede asignar a jugadores en los TeamFights (Diamond, Bard, Rogue, Archer...). */
    private boolean teamfight = false;
    private ArenaType arenaType = ArenaType.NORMAL;
    private Rule rule = Rule.NORMAL;

    public Kit(String name) {
        this.name = name.toLowerCase();
        this.display = name;
    }

    public String getName() { return name; }
    public String getDisplay() { return display; }
    public void setDisplay(String display) { this.display = display; }
    public ItemStack getIcon() { return icon; }
    public void setIcon(ItemStack icon) { this.icon = icon; }
    public ItemStack[] getContents() { return contents; }
    public void setContents(ItemStack[] contents) { this.contents = contents; }
    public ItemStack[] getArmor() { return armor; }
    public void setArmor(ItemStack[] armor) { this.armor = armor; }
    public boolean isRanked() { return ranked; }
    public void setRanked(boolean ranked) { this.ranked = ranked; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isQueueable() { return queueable; }
    public void setQueueable(boolean queueable) { this.queueable = queueable; }
    public boolean isTeamfight() { return teamfight; }
    public void setTeamfight(boolean teamfight) { this.teamfight = teamfight; }
    public ArenaType getArenaType() { return arenaType; }
    public void setArenaType(ArenaType arenaType) { this.arenaType = arenaType; }
    public Rule getRule() { return rule; }
    public void setRule(Rule rule) { this.rule = rule; }

    /** Guarda el inventario y armadura actuales del jugador en este kit. */
    public void loadFrom(Player p) {
        this.contents = cloneArray(p.getInventory().getContents());
        this.armor = cloneArray(p.getInventory().getArmorContents());
    }

    /** Entrega el kit al jugador (reemplaza su inventario). */
    public void apply(Player p) {
        p.getInventory().clear();
        p.getInventory().setContents(cloneArray(contents));
        p.getInventory().setArmorContents(cloneArray(armor));
        p.updateInventory();
    }

    /** true si el kit tiene al menos un item (Sumo y Boxing no tienen). */
    public boolean hasItems() {
        for (ItemStack i : contents) if (i != null && i.getType() != Material.AIR) return true;
        return false;
    }

    /**
     * Valida una distribucion personalizada (editor de kits): debe tener los mismos items que el kit,
     * solo cambiados de lugar. La unica excepcion es la pocion "de relleno" (la pocion mas numerosa
     * del kit, ej. Curacion II): se pueden llenar los slots vacios con mas de ellas.
     */
    public boolean layoutValid(ItemStack[] candidate) {
        Map<String, Integer> base = signature(contents);
        Map<String, Integer> cand = signature(candidate);
        String filler = fillerKey();
        for (Map.Entry<String, Integer> e : cand.entrySet()) {
            Integer b = base.get(e.getKey());
            if (b == null) return false; // item que no es del kit
            if (!e.getKey().equals(filler) && e.getValue() > b) return false;
        }
        for (Map.Entry<String, Integer> e : base.entrySet()) {
            Integer c = cand.get(e.getKey());
            if (c == null) return false;
            if (e.getKey().equals(filler)) {
                if (c < e.getValue()) return false;
            } else if (!c.equals(e.getValue())) {
                return false;
            }
        }
        return true;
    }

    /** Pocion "de relleno" del kit (1 unidad) o null si el kit no tiene pociones. */
    public ItemStack getFiller() {
        Map<String, Integer> amount = new TreeMap<String, Integer>();
        Map<String, ItemStack> sample = new TreeMap<String, ItemStack>();
        for (ItemStack it : contents) {
            if (it == null || it.getType() != Material.POTION) continue;
            String k = keyOf(it);
            Integer cur = amount.get(k);
            amount.put(k, (cur == null ? 0 : cur) + it.getAmount());
            if (!sample.containsKey(k)) sample.put(k, it);
        }
        String best = null;
        int bestAmt = 0;
        for (Map.Entry<String, Integer> e : amount.entrySet()) {
            if (e.getValue() > bestAmt) {
                best = e.getKey();
                bestAmt = e.getValue();
            }
        }
        if (best == null) return null;
        ItemStack f = sample.get(best).clone();
        f.setAmount(1);
        return f;
    }

    private String fillerKey() {
        ItemStack f = getFiller();
        return f == null ? null : keyOf(f);
    }

    private static String keyOf(ItemStack it) {
        List<String> en = new ArrayList<String>();
        for (Map.Entry<Enchantment, Integer> e : it.getEnchantments().entrySet()) {
            en.add(e.getKey().getName() + "=" + e.getValue());
        }
        Collections.sort(en);
        String name = (it.hasItemMeta() && it.getItemMeta().hasDisplayName()) ? it.getItemMeta().getDisplayName() : "";
        return it.getType().name() + ":" + it.getDurability() + ":" + en + ":" + name;
    }

    private static Map<String, Integer> signature(ItemStack[] arr) {
        Map<String, Integer> m = new TreeMap<String, Integer>();
        if (arr == null) return m;
        for (ItemStack it : arr) {
            if (it == null || it.getType() == Material.AIR) continue;
            String key = keyOf(it);
            Integer cur = m.get(key);
            m.put(key, (cur == null ? 0 : cur) + it.getAmount());
        }
        return m;
    }

    private static ItemStack[] cloneArray(ItemStack[] src) {
        ItemStack[] out = new ItemStack[src.length];
        for (int i = 0; i < src.length; i++) {
            out[i] = src[i] == null ? null : src[i].clone();
        }
        return out;
    }
}
