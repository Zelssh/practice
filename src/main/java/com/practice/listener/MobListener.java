package com.practice.listener;

import com.practice.PracticePlugin;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;

/** /quitmobs on = sin mobs en el servidor | /quitmobs off = mobs normales. */
public class MobListener implements Listener {

    private final PracticePlugin plugin;
    private final File file;
    private boolean noMobs;

    public MobListener(PracticePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "state.yml");
        this.noMobs = YamlConfiguration.loadConfiguration(file).getBoolean("no-mobs", false);
        if (noMobs) {
            new BukkitRunnable() {
                @Override
                public void run() {
                    removeAll();
                }
            }.runTaskLater(plugin, 20L);
        }
    }

    public boolean isNoMobs() { return noMobs; }

    /** @return cantidad de mobs eliminados (solo al activar). */
    public int setNoMobs(boolean value) {
        this.noMobs = value;
        YamlConfiguration y = new YamlConfiguration();
        y.set("no-mobs", value);
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo guardar state.yml: " + e.getMessage());
        }
        return value ? removeAll() : 0;
    }

    private boolean isRemovable(Entity e) {
        if (!(e instanceof LivingEntity) || e instanceof Player) return false;
        if (e.hasMetadata("NPC")) return false;                       // NPCs de Citizens
        if (e.getType().name().equals("ARMOR_STAND")) return false;   // hologramas (solo existe en 1.8)
        return true;
    }

    public int removeAll() {
        int n = 0;
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : new ArrayList<Entity>(w.getEntities())) {
                if (isRemovable(e)) {
                    e.remove();
                    n++;
                }
            }
        }
        return n;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpawn(CreatureSpawnEvent e) {
        if (!noMobs) return;
        // CUSTOM = lo spawnea otro plugin a proposito (NPCs, hologramas); se respeta
        if (e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CUSTOM) return;
        if (isRemovable(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        if (!noMobs) return;
        final Chunk chunk = e.getChunk();
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!chunk.isLoaded()) return;
                for (Entity en : chunk.getEntities()) {
                    if (isRemovable(en)) en.remove();
                }
            }
        }.runTaskLater(plugin, 1L);
    }
}
