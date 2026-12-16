package com.practice;

import com.practice.arena.ArenaManager;
import com.practice.command.ArenaCommand;
import com.practice.command.KitCommand;
import com.practice.command.MiscCommands;
import com.practice.command.PartyCommand;
import com.practice.hcf.HcfClassManager;
import com.practice.kit.KitManager;
import com.practice.command.QuitMobsCommand;
import com.practice.command.StaffCommands;
import com.practice.staff.StaffListener;
import com.practice.staff.StaffManager;
import com.practice.listener.MobListener;
import com.practice.listener.PracticeListener;
import com.practice.lobby.KitEditorManager;
import com.practice.lobby.LobbyManager;
import com.practice.match.MatchManager;
import com.practice.party.PartyManager;
import com.practice.profile.ProfileManager;
import com.practice.queue.QueueManager;
import com.practice.scoreboard.ScoreboardManager;
import com.practice.util.Util;
import org.bukkit.command.CommandExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

public class PracticePlugin extends JavaPlugin {

    private static PracticePlugin instance;

    private ProfileManager profiles;
    private KitManager kits;
    private ArenaManager arenas;
    private MatchManager matches;
    private QueueManager queues;
    private PartyManager parties;
    private HcfClassManager classes;
    private ScoreboardManager scoreboards;
    private LobbyManager lobby;
    private KitEditorManager kitEditor;
    private MobListener mobs;
    private StaffManager staff;

    public static PracticePlugin get() { return instance; }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        migrateConfig();
        if (!new File(getDataFolder(), "scoreboard.yml").exists()) saveResource("scoreboard.yml", false);

        profiles = new ProfileManager(this);
        kits = new KitManager(this);
        arenas = new ArenaManager(this);
        lobby = new LobbyManager(this);
        kitEditor = new KitEditorManager(this);
        staff = new StaffManager(this);
        matches = new MatchManager(this);
        classes = new HcfClassManager(this);
        parties = new PartyManager(this);
        queues = new QueueManager(this);
        scoreboards = new ScoreboardManager(this);

        getServer().getPluginManager().registerEvents(new PracticeListener(this), this);
        getServer().getPluginManager().registerEvents(new StaffListener(this), this);
        mobs = new MobListener(this);
        getServer().getPluginManager().registerEvents(mobs, this);

        CommandExecutor misc = new MiscCommands(this);
        getCommand("practice").setExecutor(misc);
        getCommand("queue").setExecutor(misc);
        getCommand("leave").setExecutor(misc);
        getCommand("spectate").setExecutor(misc);
        getCommand("elo").setExecutor(misc);
        getCommand("kiteditor").setExecutor(misc);
        getCommand("quitmobs").setExecutor(new QuitMobsCommand(this));
        CommandExecutor staffCmds = new StaffCommands(this);
        getCommand("staff").setExecutor(staffCmds);
        getCommand("vanish").setExecutor(staffCmds);
        getCommand("freeze").setExecutor(staffCmds);
        getCommand("schat").setExecutor(staffCmds);
        getCommand("party").setExecutor(new PartyCommand(this));
        getCommand("kit").setExecutor(new KitCommand(this));
        getCommand("arena").setExecutor(new ArenaCommand(this));

        // /reload con jugadores conectados
        for (Player p : Util.online()) {
            profiles.get(p);
            lobby.sendToLobby(p);
        }
        getLogger().info("Practice habilitado. Kits: " + kits.all().size() + " | Arenas: " + arenas.all().size());
    }

    @Override
    public void onDisable() {
        if (matches != null) matches.endAll();
        if (scoreboards != null) scoreboards.removeAll();
        if (profiles != null) profiles.saveAll();
        if (kits != null) kits.save();
        if (arenas != null) arenas.save();
    }

    /** Agrega al config.yml existente las claves nuevas de esta version (sin tocar las tuyas). */
    @SuppressWarnings("deprecation")
    private void migrateConfig() {
        try {
            InputStream in = getResource("config.yml");
            if (in == null) return;
            YamlConfiguration def = YamlConfiguration.loadConfiguration(in);
            FileConfiguration cfg = getConfig();
            boolean changed = false;
            int ver = cfg.isSet("config-version") ? cfg.getInt("config-version") : 0;
            for (String key : def.getKeys(true)) {
                if (def.isConfigurationSection(key)) continue;
                if (!cfg.isSet(key)) {
                    cfg.set(key, def.get(key));
                    changed = true;
                }
            }
            if (ver < 3) {
                // Bard: cada efecto pasa a tener su propio cooldown (para mostrarlo en el scoreboard)
                if (cfg.getInt("classes.bard.shared-cooldown", 0) == 10) cfg.set("classes.bard.shared-cooldown", 0);
                cfg.set("config-version", 3);
                changed = true;
            }
            if (ver < 4) {
                // El item "Editar Kits" pasa al ultimo slot de la hotbar
                if (cfg.getInt("items.lobby.editor.slot", 8) == 2) cfg.set("items.lobby.editor.slot", 8);
                cfg.set("config-version", 4);
                changed = true;
            }
            if (changed) {
                saveConfig();
                getLogger().info("config.yml actualizado con las opciones nuevas.");
            }
        } catch (Exception ex) {
            getLogger().warning("No se pudo actualizar config.yml: " + ex.getMessage());
        }
    }

    public void reload() {
        reloadConfig();
        kits.load();
        arenas.load();
        classes.load();
        scoreboards.reload();
    }

    public void msg(Player p, String text) {
        p.sendMessage(Util.color(getConfig().getString("prefix", "&8[&6Practice&8] &7") + text));
    }

    public ProfileManager getProfiles() { return profiles; }
    public KitManager getKits() { return kits; }
    public ArenaManager getArenas() { return arenas; }
    public MatchManager getMatches() { return matches; }
    public QueueManager getQueues() { return queues; }
    public PartyManager getParties() { return parties; }
    public HcfClassManager getClasses() { return classes; }
    public ScoreboardManager getScoreboards() { return scoreboards; }
    public LobbyManager getLobby() { return lobby; }
    public KitEditorManager getKitEditor() { return kitEditor; }
    public MobListener getMobs() { return mobs; }
    public StaffManager getStaff() { return staff; }
}
