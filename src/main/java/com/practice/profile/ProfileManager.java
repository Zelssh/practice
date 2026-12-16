package com.practice.profile;

import com.practice.PracticePlugin;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ProfileManager {

    private final PracticePlugin plugin;
    private final Map<UUID, Profile> profiles = new HashMap<UUID, Profile>();
    private final File dir;

    public ProfileManager(PracticePlugin plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "profiles");
        if (!dir.exists()) dir.mkdirs();
    }

    public Profile get(Player p) {
        Profile pr = profiles.get(p.getUniqueId());
        if (pr == null) {
            pr = load(p.getUniqueId(), p.getName());
            profiles.put(p.getUniqueId(), pr);
        }
        pr.setName(p.getName());
        return pr;
    }

    /** Devuelve el perfil cargado o lo lee de disco (para jugadores offline). */
    public Profile getOrLoad(UUID id) {
        Profile pr = profiles.get(id);
        if (pr == null) {
            Player p = Bukkit.getPlayer(id);
            pr = load(id, p != null ? p.getName() : "?");
            profiles.put(id, pr);
        }
        return pr;
    }

    /** Devuelve el perfil solo si ya esta cargado (no crea nada). */
    public Profile peek(UUID id) {
        return profiles.get(id);
    }

    private Profile load(UUID id, String name) {
        Profile pr = new Profile(id, name);
        File f = new File(dir, id.toString() + ".yml");
        if (f.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            if (y.getString("name") != null && "?".equals(name)) pr.setName(y.getString("name"));
            pr.setWins(y.getInt("wins"));
            pr.setLosses(y.getInt("losses"));
            ConfigurationSection s = y.getConfigurationSection("elo");
            if (s != null) {
                for (String k : s.getKeys(false)) pr.setElo(k, s.getInt(k));
            }
            ConfigurationSection ls = y.getConfigurationSection("layouts");
            if (ls != null) {
                for (String k : ls.getKeys(false)) {
                    List<?> l = ls.getList(k);
                    if (l == null) continue;
                    ItemStack[] arr = new ItemStack[36];
                    for (int i = 0; i < 36 && i < l.size(); i++) {
                        Object o = l.get(i);
                        if (o instanceof ItemStack) arr[i] = (ItemStack) o;
                    }
                    pr.setLayout(k, arr);
                }
            }
        }
        return pr;
    }

    public void save(Profile pr) {
        File f = new File(dir, pr.getId().toString() + ".yml");
        YamlConfiguration y = new YamlConfiguration();
        y.set("name", pr.getName());
        y.set("wins", pr.getWins());
        y.set("losses", pr.getLosses());
        for (Map.Entry<String, Integer> e : pr.getEloMap().entrySet()) {
            y.set("elo." + e.getKey(), e.getValue());
        }
        for (Map.Entry<String, ItemStack[]> e : pr.getLayouts().entrySet()) {
            y.set("layouts." + e.getKey(), Arrays.asList(e.getValue()));
        }
        try {
            y.save(f);
        } catch (IOException ex) {
            plugin.getLogger().warning("No se pudo guardar el perfil de " + pr.getName() + ": " + ex.getMessage());
        }
    }

    public void unload(UUID id) {
        Profile pr = profiles.remove(id);
        if (pr != null) save(pr);
    }

    public void saveAll() {
        for (Profile pr : new ArrayList<Profile>(profiles.values())) save(pr);
    }
}
