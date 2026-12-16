package com.practice.scoreboard;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Scoreboard lateral por jugador. Usa team prefix/suffix para permitir hasta 32
 * caracteres por linea.
 *
 * IMPORTANTE (rendimiento): se usa la API basada en String (addEntry/getScore(String)),
 * que NO hace consultas de perfil. Solo si el servidor no la tiene (algunas builds 1.7.10)
 * se cae a la API con OfflinePlayer, y en ese caso los objetos se cachean para no
 * llamar a Bukkit.getOfflinePlayer() constantemente (puede bloquear el hilo principal).
 */
public class Board {

    private static final int MAX_LINES = 15;

    private static boolean useStrings = true;
    private static final Map<String, OfflinePlayer> OFFLINE_CACHE = new HashMap<String, OfflinePlayer>();

    private final Player player;
    private final Scoreboard scoreboard;
    private final Objective objective;
    private final Team[] teams = new Team[MAX_LINES];
    private final String[] lastPrefix = new String[MAX_LINES];
    private final String[] lastSuffix = new String[MAX_LINES];
    private final int[] lastScore = new int[MAX_LINES];
    private int shown = 0;
    private String lastTitle = "";

    public Board(Player player) {
        this.player = player;
        this.scoreboard = Bukkit.getScoreboardManager().getNewScoreboard();
        this.objective = scoreboard.registerNewObjective("practice", "dummy");
        this.objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        for (int i = 0; i < MAX_LINES; i++) lastScore[i] = Integer.MIN_VALUE;
        player.setScoreboard(scoreboard);
    }

    private static String entry(int i) {
        return ChatColor.values()[i].toString() + ChatColor.RESET;
    }

    private static OfflinePlayer offline(String e) {
        OfflinePlayer op = OFFLINE_CACHE.get(e);
        if (op == null) {
            op = Bukkit.getOfflinePlayer(e);
            OFFLINE_CACHE.put(e, op);
        }
        return op;
    }

    @SuppressWarnings("deprecation")
    private void addEntry(Team t, String e) {
        if (useStrings) {
            try {
                t.addEntry(e);
                return;
            } catch (NoSuchMethodError ex) {
                useStrings = false;
            }
        }
        t.addPlayer(offline(e));
    }

    @SuppressWarnings("deprecation")
    private void setScore(String e, int value) {
        if (useStrings) {
            try {
                objective.getScore(e).setScore(value);
                return;
            } catch (NoSuchMethodError ex) {
                useStrings = false;
            }
        }
        objective.getScore(offline(e)).setScore(value);
    }

    @SuppressWarnings("deprecation")
    private void resetScore(String e) {
        if (useStrings) {
            try {
                scoreboard.resetScores(e);
                return;
            } catch (NoSuchMethodError ex) {
                useStrings = false;
            }
        }
        scoreboard.resetScores(offline(e));
    }

    public void update(String title, List<String> lines) {
        if (title.length() > 32) title = title.substring(0, 32);
        if (!title.equals(lastTitle)) {
            objective.setDisplayName(title);
            lastTitle = title;
        }
        int n = Math.min(lines.size(), MAX_LINES);

        // quitar lineas que sobran
        for (int i = n; i < shown; i++) {
            resetScore(entry(i));
            lastPrefix[i] = null;
            lastSuffix[i] = null;
            lastScore[i] = Integer.MIN_VALUE;
        }
        shown = n;

        for (int i = 0; i < n; i++) {
            String[] parts = split(lines.get(i));
            String e = entry(i);
            if (teams[i] == null) {
                teams[i] = scoreboard.registerNewTeam("line" + i);
                addEntry(teams[i], e);
            }
            if (!parts[0].equals(lastPrefix[i])) {
                teams[i].setPrefix(parts[0]);
                lastPrefix[i] = parts[0];
            }
            if (!parts[1].equals(lastSuffix[i])) {
                teams[i].setSuffix(parts[1]);
                lastSuffix[i] = parts[1];
            }
            int score = n - i;
            if (lastScore[i] != score) {
                setScore(e, score);
                lastScore[i] = score;
            }
        }
    }

    /** Divide el texto en prefix (16) + suffix (16) conservando el color. */
    static String[] split(String s) {
        if (s.length() <= 16) return new String[]{s, ""};
        int cut = 16;
        if (s.charAt(cut - 1) == ChatColor.COLOR_CHAR) cut--;
        String prefix = s.substring(0, cut);
        String suffix = ChatColor.getLastColors(prefix) + s.substring(cut);
        if (suffix.length() > 16) suffix = suffix.substring(0, 16);
        if (suffix.endsWith(String.valueOf(ChatColor.COLOR_CHAR))) suffix = suffix.substring(0, suffix.length() - 1);
        return new String[]{prefix, suffix};
    }

    public void destroy() {
        try {
            player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        } catch (Exception ignored) {
        }
    }
}
