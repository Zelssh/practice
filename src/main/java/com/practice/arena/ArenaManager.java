package com.practice.arena;

import com.practice.PracticePlugin;
import com.practice.util.Util;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class ArenaManager {

    private final PracticePlugin plugin;
    private final Map<String, Arena> arenas = new LinkedHashMap<String, Arena>();
    private final File file;
    private final Random random = new Random();

    public ArenaManager(PracticePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "arenas.yml");
        load();
    }

    public void load() {
        arenas.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("arenas");
        if (s == null) return;
        for (String name : s.getKeys(false)) {
            Arena a = new Arena(name);
            a.setSpawn1(Util.deserialize(s.getString(name + ".spawn1")));
            a.setSpawn2(Util.deserialize(s.getString(name + ".spawn2")));
            ArenaType t = ArenaType.parse(s.getString(name + ".type", "NORMAL"));
            a.setType(t == null ? ArenaType.NORMAL : t);
            arenas.put(name.toLowerCase(), a);
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Arena a : arenas.values()) {
            y.set("arenas." + a.getName() + ".type", a.getType().name());
            y.set("arenas." + a.getName() + ".spawn1", Util.serialize(a.getSpawn1()));
            y.set("arenas." + a.getName() + ".spawn2", Util.serialize(a.getSpawn2()));
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo guardar arenas.yml: " + e.getMessage());
        }
    }

    public Arena get(String name) { return name == null ? null : arenas.get(name.toLowerCase()); }

    public Arena create(String name, ArenaType type) {
        Arena a = new Arena(name);
        a.setType(type == null ? ArenaType.NORMAL : type);
        arenas.put(name.toLowerCase(), a);
        save();
        return a;
    }

    public boolean delete(String name) {
        boolean r = arenas.remove(name.toLowerCase()) != null;
        if (r) save();
        return r;
    }

    public Collection<Arena> all() { return arenas.values(); }

    /** Arena libre, lista y del tipo pedido, elegida al azar. */
    public Arena getFree(ArenaType type) {
        List<Arena> free = new ArrayList<Arena>();
        for (Arena a : arenas.values()) {
            if (a.isReady() && !a.isInUse() && a.getType() == type) free.add(a);
        }
        if (free.isEmpty()) return null;
        return free.get(random.nextInt(free.size()));
    }
}
