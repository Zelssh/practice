package com.practice.kit;

import com.practice.PracticePlugin;
import com.practice.arena.ArenaType;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.Potion;
import org.bukkit.potion.PotionType;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class KitManager {

    private static final int DEFAULTS_VERSION = 4;

    private final PracticePlugin plugin;
    private final Map<String, Kit> kits = new LinkedHashMap<String, Kit>();
    private final File file;

    public KitManager(PracticePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "kits.yml");
        load();
    }

    public Kit get(String name) { return name == null ? null : kits.get(name.toLowerCase()); }
    public Collection<Kit> all() { return kits.values(); }

    /** Kits asignables en TeamFights (Diamond, Bard, Rogue, Archer...). */
    public List<Kit> teamfightKits() {
        List<Kit> out = new ArrayList<Kit>();
        for (Kit k : kits.values()) if (k.isTeamfight() && k.isEnabled()) out.add(k);
        return out;
    }

    public Kit create(String name, org.bukkit.entity.Player from) {
        Kit k = new Kit(name);
        k.loadFrom(from);
        ItemStack hand = from.getItemInHand();
        k.setIcon(hand != null && hand.getType() != Material.AIR ? new ItemStack(hand.getType()) : new ItemStack(Material.DIAMOND_SWORD));
        kits.put(k.getName(), k);
        save();
        return k;
    }

    public boolean delete(String name) {
        boolean r = kits.remove(name.toLowerCase()) != null;
        if (r) save();
        return r;
    }

    // ------------------------------------------------------------------ IO

    public void load() {
        kits.clear();
        if (!file.exists()) {
            addQueueDefaults();
            addTeamfightDefaults();
            save();
            return;
        }
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("kits");
        if (s != null) {
            for (String key : s.getKeys(false)) {
                Kit k = new Kit(key);
                k.setDisplay(s.getString(key + ".display", key));
                Object icon = s.get(key + ".icon");
                k.setIcon(icon instanceof ItemStack ? (ItemStack) icon : new ItemStack(Material.DIAMOND_SWORD));
                k.setRanked(s.getBoolean(key + ".ranked", true));
                k.setEnabled(s.getBoolean(key + ".enabled", true));
                k.setQueueable(s.getBoolean(key + ".queueable", true));
                k.setTeamfight(s.getBoolean(key + ".teamfight", false));
                ArenaType at = ArenaType.parse(s.getString(key + ".arena-type", "NORMAL"));
                k.setArenaType(at == null ? ArenaType.NORMAL : at);
                Kit.Rule r = Kit.Rule.parse(s.getString(key + ".rule", "NORMAL"));
                k.setRule(r == null ? Kit.Rule.NORMAL : r);
                k.setContents(toArray(s.getList(key + ".contents"), 36));
                k.setArmor(toArray(s.getList(key + ".armor"), 4));
                kits.put(k.getName(), k);
            }
        }
        int ver = y.getInt("defaults-version", 1);
        if (ver < DEFAULTS_VERSION) {
            migrate(ver);
            save();
        }
    }

    /** Actualiza un kits.yml de una version anterior. */
    private void migrate(int ver) {
        if (ver < 2) {
            // Diamond/Bard/Rogue/Archer pasan a ser solo de TeamFight y se agregan los kits clasicos
            String[] old = {"diamond", "bard", "rogue", "archer"};
            for (String n : old) {
                Kit k = kits.get(n);
                if (k != null) {
                    k.setTeamfight(true);
                    k.setQueueable(false);
                    k.setRanked(false);
                }
            }
            addQueueDefaults();
            addTeamfightDefaults();
            plugin.getLogger().info("kits.yml actualizado: kits clasicos agregados, HCF solo para TeamFights.");
        }
        if (ver < 3) {
            // Los kits de TeamFight ya no llevan manzanas doradas: se reemplazan por pociones de vida
            for (Kit k : kits.values()) {
                if (!k.isTeamfight()) continue;
                ItemStack[] c = k.getContents();
                for (int i = 0; i < c.length; i++) {
                    if (c[i] != null && c[i].getType() == Material.GOLDEN_APPLE) {
                        c[i] = new Potion(PotionType.INSTANT_HEAL, 2).splash().toItemStack(1);
                    }
                }
                k.setContents(c);
            }
            plugin.getLogger().info("kits.yml actualizado: manzanas doradas quitadas de los kits de TeamFight.");
        }
        if (ver < 4) {
            // NoDebuff: 3 pociones de Speed extra donde antes habia pociones de vida (ultima columna)
            Kit nd = kits.get("nodebuff");
            if (nd != null) {
                ItemStack[] c = nd.getContents();
                int[] slots = {17, 26, 35};
                for (int s : slots) {
                    if (c[s] != null && c[s].getType() == Material.POTION && c[s].getDurability() == 16421) {
                        c[s] = new Potion(PotionType.SPEED, 2).toItemStack(1);
                    }
                }
                nd.setContents(c);
                plugin.getLogger().info("kits.yml actualizado: NoDebuff con 3 pociones de Speed extra.");
            }
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("defaults-version", DEFAULTS_VERSION);
        for (Kit k : kits.values()) {
            String p = "kits." + k.getName() + ".";
            y.set(p + "display", k.getDisplay());
            y.set(p + "icon", k.getIcon());
            y.set(p + "ranked", k.isRanked());
            y.set(p + "enabled", k.isEnabled());
            y.set(p + "queueable", k.isQueueable());
            y.set(p + "teamfight", k.isTeamfight());
            y.set(p + "arena-type", k.getArenaType().name());
            y.set(p + "rule", k.getRule().name());
            y.set(p + "contents", Arrays.asList(k.getContents()));
            y.set(p + "armor", Arrays.asList(k.getArmor()));
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo guardar kits.yml: " + e.getMessage());
        }
    }

    private ItemStack[] toArray(List<?> list, int size) {
        ItemStack[] out = new ItemStack[size];
        if (list == null) return out;
        for (int i = 0; i < size && i < list.size(); i++) {
            Object o = list.get(i);
            if (o instanceof ItemStack) out[i] = (ItemStack) o;
        }
        return out;
    }

    // ------------------------------------------------------------------ Kits por defecto: Unranked / Ranked / 2v2

    private void addQueueDefaults() {
        ItemStack[] c;

        // ---------- NODEBUFF ----------
        if (!kits.containsKey("nodebuff")) {
            c = new ItemStack[36];
            c[0] = ench(new ItemStack(Material.DIAMOND_SWORD), "DAMAGE_ALL", 3, "DURABILITY", 3);
            c[1] = new ItemStack(Material.ENDER_PEARL, 16);
            c[2] = new Potion(PotionType.SPEED, 2).toItemStack(1);
            c[3] = fireRes();
            c[8] = new ItemStack(Material.COOKED_BEEF, 64);
            // 3 pociones de Speed extra en la ultima columna del inventario
            c[17] = new Potion(PotionType.SPEED, 2).toItemStack(1);
            c[26] = new Potion(PotionType.SPEED, 2).toItemStack(1);
            c[35] = new Potion(PotionType.SPEED, 2).toItemStack(1);
            fillHealth(c);
            add("nodebuff", "&cNoDebuff", new ItemStack(Material.POTION, 1, (short) 16421), c,
                    armor(Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, 4, 3),
                    true, true, false, ArenaType.NORMAL, Kit.Rule.NORMAL);
        }

        // ---------- SUMO ----------
        if (!kits.containsKey("sumo")) {
            add("sumo", "&eSumo", new ItemStack(Material.LEASH), new ItemStack[36], new ItemStack[4],
                    true, true, false, ArenaType.SUMO, Kit.Rule.SUMO);
        }

        // ---------- FINAL UHC ----------
        if (!kits.containsKey("finaluhc")) {
            c = new ItemStack[36];
            c[0] = ench(new ItemStack(Material.DIAMOND_SWORD), "DAMAGE_ALL", 3);
            c[1] = ench(new ItemStack(Material.BOW), "ARROW_DAMAGE", 3);
            c[2] = new ItemStack(Material.FISHING_ROD);
            c[3] = new ItemStack(Material.LAVA_BUCKET);
            c[4] = new ItemStack(Material.WATER_BUCKET);
            c[5] = new ItemStack(Material.COBBLESTONE, 64);
            c[6] = new ItemStack(Material.GOLDEN_APPLE, 6);
            c[7] = new ItemStack(Material.DIAMOND_PICKAXE);
            c[8] = new ItemStack(Material.DIAMOND_AXE);
            c[9] = new ItemStack(Material.ARROW, 32);
            c[10] = new ItemStack(Material.COBBLESTONE, 64);
            c[11] = new ItemStack(Material.LAVA_BUCKET);
            c[12] = new ItemStack(Material.WATER_BUCKET);
            add("finaluhc", "&6Final UHC", new ItemStack(Material.LAVA_BUCKET), c,
                    armor(Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, 2, 3),
                    true, true, false, ArenaType.UHC, Kit.Rule.NORMAL);
        }

        // ---------- BOXING ----------
        if (!kits.containsKey("boxing")) {
            add("boxing", "&9Boxing", new ItemStack(Material.IRON_CHESTPLATE), new ItemStack[36], new ItemStack[4],
                    true, true, false, ArenaType.NORMAL, Kit.Rule.BOXING);
        }

        // ---------- CLASSIC ----------
        if (!kits.containsKey("classic")) {
            c = new ItemStack[36];
            c[0] = new ItemStack(Material.IRON_SWORD);
            c[1] = new ItemStack(Material.FISHING_ROD);
            c[2] = new ItemStack(Material.BOW);
            c[3] = new ItemStack(Material.GOLDEN_APPLE, 3);
            c[9] = new ItemStack(Material.ARROW, 16);
            add("classic", "&aClassic", new ItemStack(Material.IRON_SWORD), c,
                    new ItemStack[]{new ItemStack(Material.IRON_BOOTS), new ItemStack(Material.IRON_LEGGINGS),
                            new ItemStack(Material.IRON_CHESTPLATE), new ItemStack(Material.IRON_HELMET)},
                    true, true, false, ArenaType.NORMAL, Kit.Rule.NORMAL);
        }

        // ---------- GAPPLE ----------
        if (!kits.containsKey("gapple")) {
            c = new ItemStack[36];
            c[0] = ench(new ItemStack(Material.DIAMOND_SWORD), "DAMAGE_ALL", 3, "DURABILITY", 3);
            c[1] = new ItemStack(Material.GOLDEN_APPLE, 64);
            add("gapple", "&6Gapple", new ItemStack(Material.GOLDEN_APPLE), c,
                    armor(Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, 3, 3),
                    true, true, false, ArenaType.NORMAL, Kit.Rule.NORMAL);
        }
    }

    // ------------------------------------------------------------------ Kits por defecto: solo TeamFights (HCF)

    private void addTeamfightDefaults() {
        ItemStack[] c;

        if (!kits.containsKey("diamond")) {
            c = new ItemStack[36];
            c[0] = ench(new ItemStack(Material.DIAMOND_SWORD), "DAMAGE_ALL", 2, "DURABILITY", 3);
            c[1] = new ItemStack(Material.ENDER_PEARL, 16);
            c[2] = new Potion(PotionType.SPEED, 2).toItemStack(1);
            c[3] = fireRes();
            c[8] = new ItemStack(Material.COOKED_BEEF, 64);
            fillHealth(c);
            add("diamond", "&bDiamond", new ItemStack(Material.DIAMOND_CHESTPLATE), c,
                    armor(Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS, 2, 3),
                    false, false, true, ArenaType.NORMAL, Kit.Rule.NORMAL);
        }

        if (!kits.containsKey("bard")) {
            c = new ItemStack[36];
            c[0] = ench(new ItemStack(Material.IRON_SWORD), "DAMAGE_ALL", 1, "DURABILITY", 3);
            c[1] = new ItemStack(Material.ENDER_PEARL, 16);
            c[2] = new ItemStack(Material.SUGAR, 64);
            c[3] = new ItemStack(Material.IRON_INGOT, 64);
            c[4] = new ItemStack(Material.BLAZE_POWDER, 32);
            c[5] = new ItemStack(Material.GHAST_TEAR, 32);
            c[6] = new ItemStack(Material.FEATHER, 32);
            c[7] = new ItemStack(Material.MAGMA_CREAM, 16);
            c[8] = new ItemStack(Material.COOKED_BEEF, 64);
            c[9] = new ItemStack(Material.SPIDER_EYE, 16);
            fillHealth(c);
            add("bard", "&6Bard", new ItemStack(Material.GOLD_CHESTPLATE), c,
                    armor(Material.GOLD_HELMET, Material.GOLD_CHESTPLATE, Material.GOLD_LEGGINGS, Material.GOLD_BOOTS, 2, 3),
                    false, false, true, ArenaType.NORMAL, Kit.Rule.NORMAL);
        }

        if (!kits.containsKey("rogue")) {
            c = new ItemStack[36];
            c[0] = ench(new ItemStack(Material.IRON_SWORD), "DAMAGE_ALL", 1, "DURABILITY", 3);
            c[1] = new ItemStack(Material.GOLD_SWORD);   // espada de backstab
            c[2] = new ItemStack(Material.ENDER_PEARL, 16);
            c[3] = new ItemStack(Material.SUGAR, 16);
            c[4] = new ItemStack(Material.FEATHER, 16);
            c[8] = new ItemStack(Material.COOKED_BEEF, 64);
            fillHealth(c);
            add("rogue", "&8Rogue", new ItemStack(Material.CHAINMAIL_CHESTPLATE), c,
                    armor(Material.CHAINMAIL_HELMET, Material.CHAINMAIL_CHESTPLATE, Material.CHAINMAIL_LEGGINGS, Material.CHAINMAIL_BOOTS, 2, 3),
                    false, false, true, ArenaType.NORMAL, Kit.Rule.NORMAL);
        }

        if (!kits.containsKey("archer")) {
            c = new ItemStack[36];
            c[0] = ench(new ItemStack(Material.BOW), "ARROW_DAMAGE", 2, "DURABILITY", 3);
            c[1] = ench(new ItemStack(Material.IRON_SWORD), "DURABILITY", 3);
            c[2] = new ItemStack(Material.ENDER_PEARL, 16);
            c[3] = new ItemStack(Material.SUGAR, 16);
            c[4] = new ItemStack(Material.FEATHER, 16);
            c[8] = new ItemStack(Material.COOKED_BEEF, 64);
            c[9] = new ItemStack(Material.ARROW, 64);
            c[10] = new ItemStack(Material.ARROW, 64);
            fillHealth(c);
            add("archer", "&eArcher", new ItemStack(Material.BOW), c,
                    leatherArmor(Color.fromRGB(0xE6, 0xC8, 0x00), 2, 3),
                    false, false, true, ArenaType.NORMAL, Kit.Rule.NORMAL);
        }
    }

    // ------------------------------------------------------------------ Helpers

    private void add(String name, String display, ItemStack icon, ItemStack[] contents, ItemStack[] armor,
                     boolean ranked, boolean queueable, boolean teamfight, ArenaType arena, Kit.Rule rule) {
        Kit k = new Kit(name);
        k.setDisplay(display);
        k.setIcon(icon);
        k.setContents(contents);
        k.setArmor(armor);
        k.setRanked(ranked);
        k.setQueueable(queueable);
        k.setTeamfight(teamfight);
        k.setArenaType(arena);
        k.setRule(rule);
        kits.put(k.getName(), k);
    }

    private static ItemStack ench(ItemStack it, Object... pairs) {
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            Enchantment e = Enchantment.getByName((String) pairs[i]);
            if (e != null) it.addUnsafeEnchantment(e, (Integer) pairs[i + 1]);
        }
        return it;
    }

    private static ItemStack[] armor(Material h, Material c, Material l, Material b, int prot, int unb) {
        // El orden de setArmorContents es: botas, pantalones, peto, casco
        ItemStack[] a = new ItemStack[]{new ItemStack(b), new ItemStack(l), new ItemStack(c), new ItemStack(h)};
        for (ItemStack it : a) ench(it, "PROTECTION_ENVIRONMENTAL", prot, "DURABILITY", unb);
        return a;
    }

    private static ItemStack[] leatherArmor(Color color, int prot, int unb) {
        ItemStack[] a = new ItemStack[]{
                new ItemStack(Material.LEATHER_BOOTS), new ItemStack(Material.LEATHER_LEGGINGS),
                new ItemStack(Material.LEATHER_CHESTPLATE), new ItemStack(Material.LEATHER_HELMET)};
        for (ItemStack it : a) {
            LeatherArmorMeta m = (LeatherArmorMeta) it.getItemMeta();
            m.setColor(color);
            it.setItemMeta(m);
            ench(it, "PROTECTION_ENVIRONMENTAL", prot, "DURABILITY", unb);
        }
        return a;
    }

    private static ItemStack fireRes() {
        Potion p = new Potion(PotionType.FIRE_RESISTANCE, 1);
        p.setHasExtendedDuration(true);
        return p.toItemStack(1);
    }

    private static void fillHealth(ItemStack[] c) {
        for (int i = 0; i < c.length; i++) {
            if (c[i] == null) c[i] = new Potion(PotionType.INSTANT_HEAL, 2).splash().toItemStack(1);
        }
    }
}
