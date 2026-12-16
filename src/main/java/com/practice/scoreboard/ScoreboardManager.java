package com.practice.scoreboard;

import com.practice.PracticePlugin;
import com.practice.kit.Kit;
import com.practice.match.Match;
import com.practice.party.Party;
import com.practice.profile.PlayerState;
import com.practice.profile.Profile;
import com.practice.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ScoreboardManager {

    private static final Pattern CD = Pattern.compile("%cd_([a-z_]+)%");

    private final PracticePlugin plugin;
    private final Map<UUID, Board> boards = new HashMap<UUID, Board>();
    private YamlConfiguration cfg;
    private BukkitRunnable task;
    private int ticks = 0;
    private int onlineCache = 0;

    public ScoreboardManager(PracticePlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    @SuppressWarnings("deprecation")
    public void reload() {
        if (task != null) task.cancel();
        cfg = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "scoreboard.yml"));
        // Valores por defecto del jar (para secciones nuevas que falten en tu scoreboard.yml viejo)
        InputStream in = plugin.getResource("scoreboard.yml");
        if (in != null) cfg.setDefaults(YamlConfiguration.loadConfiguration(in));

        if (!cfg.getBoolean("enabled", true)) {
            removeAll();
            return;
        }
        final int period = Math.max(2, cfg.getInt("update-ticks", 20));
        task = new BukkitRunnable() {
            @Override
            public void run() {
                ticks += period;
                onlineCache = Util.onlineCount();
                for (Player p : Util.online()) {
                    update(p);
                }
            }
        };
        task.runTaskTimer(plugin, 20L, period);
    }

    public void create(Player p) {
        if (!cfg.getBoolean("enabled", true)) return;
        if (!boards.containsKey(p.getUniqueId())) boards.put(p.getUniqueId(), new Board(p));
        update(p);
    }

    public void remove(Player p) {
        Board b = boards.remove(p.getUniqueId());
        if (b != null) b.destroy();
    }

    public void removeAll() {
        for (UUID u : new ArrayList<UUID>(boards.keySet())) {
            Player p = Bukkit.getPlayer(u);
            Board b = boards.remove(u);
            if (b != null && p != null) b.destroy();
        }
    }

    private String title() {
        List<String> titles = cfg.getStringList("title");
        if (titles.isEmpty()) {
            String single = cfg.getString("title", "&6&lPractice");
            return Util.color(single);
        }
        int interval = Math.max(1, cfg.getInt("title-interval", 20));
        int idx = (ticks / interval) % titles.size();
        return Util.color(titles.get(idx));
    }

    private void update(Player p) {
        Board b = boards.get(p.getUniqueId());
        if (b == null) {
            if (!cfg.getBoolean("enabled", true)) return;
            b = new Board(p);
            boards.put(p.getUniqueId(), b);
        }
        Profile pr = plugin.getProfiles().get(p);
        String section;
        Match m = pr.getMatch();
        if (pr.isGhost()) {
            section = "spectator";
        } else if (pr.getState() == PlayerState.MATCH && m != null) {
            if ("bard".equals(plugin.getClasses().getClassId(p.getUniqueId()))) section = "match-bard";
            else if (m.isSolo()) section = m.getRule() == Kit.Rule.BOXING ? "match-boxing" : "match-solo";
            else section = "match-team";
        } else if (pr.getState() == PlayerState.QUEUE) {
            section = "queue";
        } else if (plugin.getParties().get(p) != null) {
            section = "party";
        } else {
            section = "lobby";
        }
        List<String> raw = cfg.getStringList(section);
        List<String> out = new ArrayList<String>();
        for (String line : raw) out.add(Util.color(replace(line, p, pr, m)));
        b.update(title(), out);
    }

    private String replace(String s, Player p, Profile pr, Match m) {
        if (s.indexOf('%') < 0) return s;
        s = s.replace("%server%", plugin.getConfig().getString("server-name", "Server"));
        s = s.replace("%ip%", plugin.getConfig().getString("server-ip", ""));
        s = s.replace("%online%", String.valueOf(onlineCache));
        s = s.replace("%queued%", String.valueOf(plugin.getQueues().countAll()));
        s = s.replace("%playing%", String.valueOf(plugin.getMatches().countPlayers()));
        s = s.replace("%player%", p.getName());
        s = s.replace("%ping%", String.valueOf(Util.ping(p)));
        s = s.replace("%wins%", String.valueOf(pr.getWins()));
        s = s.replace("%losses%", String.valueOf(pr.getLosses()));

        Party party = plugin.getParties().get(p);
        if (party != null) {
            Player leader = Bukkit.getPlayer(party.getLeader());
            s = s.replace("%party_size%", String.valueOf(party.size()));
            s = s.replace("%party_leader%", leader != null ? leader.getName() : "?");
        }

        if (pr.getState() == PlayerState.QUEUE && pr.getQueueKit() != null) {
            Kit k = plugin.getKits().get(pr.getQueueKit());
            s = s.replace("%kit%", k != null ? Util.color(k.getDisplay()) : pr.getQueueKit());
            String type = pr.isQueueTeam() ? "2v2" : (pr.isQueueRanked() ? "Ranked" : "Unranked");
            s = s.replace("%queue_type%", type);
            s = s.replace("%queue_time%", Util.time((System.currentTimeMillis() - pr.getQueueSince()) / 1000));
            s = s.replace("%elo%", String.valueOf(pr.getElo(pr.getQueueKit())));
            if (pr.isQueueRanked() && !pr.isQueueTeam()) {
                int elo = pr.getElo(pr.getQueueKit());
                int r = plugin.getQueues().currentRange(pr.getQueueSince());
                s = s.replace("%elo_range%", (elo - r) + " - " + (elo + r));
            } else {
                s = s.replace("%elo_range%", "-");
            }
        }

        if (m != null) {
            UUID u = p.getUniqueId();
            int team = m.getTeamIndex(u);
            s = s.replace("%kit%", Util.color(m.getKitDisplay(u)));
            s = s.replace("%duration%", Util.time(m.getDurationSeconds()));
            s = s.replace("%hits%", String.valueOf(m.getHits(u)));
            UUID opp = m.getOpponentId(u);
            s = s.replace("%opp_hits%", String.valueOf(opp == null ? 0 : m.getHits(opp)));
            if (team >= 0) {
                s = s.replace("%team_alive%", String.valueOf(m.aliveInTeam(team)));
                s = s.replace("%team_size%", String.valueOf(m.getTeam(team).size()));
                s = s.replace("%enemy_alive%", String.valueOf(m.aliveInTeam(1 - team)));
                if (m.isSolo()) s = s.replace("%opponent%", m.getOpponentName(u));
            }
            s = s.replace("%class%", plugin.getClasses().getClassName(u));
            s = s.replace("%energy%", String.valueOf(plugin.getClasses().getEnergy(u)));
            s = s.replace("%energy_max%", String.valueOf(plugin.getClasses().getMaxEnergy(u)));
            // %cd_sugar%, %cd_iron_ingot%... -> "Listo" o los segundos de cooldown de ese item
            Matcher mt = CD.matcher(s);
            StringBuffer sb = new StringBuffer();
            while (mt.find()) {
                Material mat = Material.matchMaterial(mt.group(1));
                String rep = "-";
                if (mat != null) {
                    int left = plugin.getClasses().getCooldownLeft(u, mat);
                    rep = left <= 0 ? "&aListo" : "&c" + left + "s";
                }
                mt.appendReplacement(sb, Matcher.quoteReplacement(rep));
            }
            mt.appendTail(sb);
            s = sb.toString();
        }
        // placeholders sin datos
        s = s.replace("%opponent%", "-").replace("%kit%", "-").replace("%class%", "-").replace("%energy%", "0")
                .replace("%hits%", "0").replace("%opp_hits%", "0").replace("%energy_max%", "0");
        s = s.replaceAll("%cd_[a-z_]+%", "-");
        return s;
    }
}
