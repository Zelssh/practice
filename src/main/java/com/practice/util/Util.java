package com.practice.util;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

public final class Util {

    private Util() {}

    private static Method ONLINE_METHOD;
    private static Method GET_HANDLE;
    private static Field PING_FIELD;
    private static boolean pingFailed = false;

    static {
        try {
            ONLINE_METHOD = Bukkit.class.getMethod("getOnlinePlayers");
        } catch (Exception ignored) {
        }
    }

    /**
     * Bukkit.getOnlinePlayers() devuelve Player[] en 1.7.10 y Collection en 1.8.
     * Usamos reflexion para que el mismo .jar funcione en ambas versiones.
     */
    @SuppressWarnings("unchecked")
    public static List<Player> online() {
        try {
            Object o = ONLINE_METHOD.invoke(null);
            if (o instanceof Player[]) {
                return new ArrayList<Player>(Arrays.asList((Player[]) o));
            }
            return new ArrayList<Player>((Collection<Player>) o);
        } catch (Exception e) {
            return new ArrayList<Player>();
        }
    }

    public static int onlineCount() {
        return online().size();
    }

    public static int ping(Player p) {
        if (pingFailed) return 0;
        try {
            if (GET_HANDLE == null) {
                GET_HANDLE = p.getClass().getMethod("getHandle");
                Object handle = GET_HANDLE.invoke(p);
                PING_FIELD = handle.getClass().getField("ping");
            }
            Object handle = GET_HANDLE.invoke(p);
            return PING_FIELD.getInt(handle);
        } catch (Exception e) {
            pingFailed = true;
            return 0;
        }
    }

    public static String color(String s) {
        return s == null ? "" : ChatColor.translateAlternateColorCodes('&', s);
    }

    public static List<String> color(List<String> in) {
        List<String> out = new ArrayList<String>();
        if (in == null) return out;
        for (String s : in) out.add(color(s));
        return out;
    }

    public static String time(long seconds) {
        if (seconds < 0) seconds = 0;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    // ------------------------------------------------------------------ Locations

    public static String serialize(Location l) {
        if (l == null || l.getWorld() == null) return null;
        return l.getWorld().getName() + ";" + l.getX() + ";" + l.getY() + ";" + l.getZ() + ";" + l.getYaw() + ";" + l.getPitch();
    }

    public static Location deserialize(String s) {
        if (s == null || s.isEmpty()) return null;
        try {
            String[] p = s.split(";");
            World w = Bukkit.getWorld(p[0]);
            if (w == null) return null;
            return new Location(w, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                    Float.parseFloat(p[4]), Float.parseFloat(p[5]));
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ Items

    public static ItemStack item(Material m, int amount, int data, String name, List<String> lore) {
        ItemStack it = new ItemStack(m, amount, (short) data);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            if (name != null) meta.setDisplayName(color(name));
            if (lore != null && !lore.isEmpty()) meta.setLore(color(lore));
            it.setItemMeta(meta);
        }
        return it;
    }

    public static ItemStack itemFromConfig(ConfigurationSection s) {
        Material m = Material.matchMaterial(s.getString("material", "STONE"));
        if (m == null) m = Material.STONE;
        return item(m, s.getInt("amount", 1), s.getInt("data", 0), s.getString("name", null), s.getStringList("lore"));
    }

    // ------------------------------------------------------------------ Player

    public static void resetPlayer(Player p) {
        p.setFlying(false);
        p.setAllowFlight(false);
        p.getInventory().clear();
        p.getInventory().setArmorContents(new ItemStack[4]);
        for (PotionEffect e : new ArrayList<PotionEffect>(p.getActivePotionEffects())) {
            p.removePotionEffect(e.getType());
        }
        p.setGameMode(GameMode.SURVIVAL);
        p.setHealth(p.getMaxHealth());
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.setExhaustion(0f);
        p.setFireTicks(0);
        p.setFallDistance(0f);
        p.setLevel(0);
        p.setExp(0f);
        p.updateInventory();
    }
}
