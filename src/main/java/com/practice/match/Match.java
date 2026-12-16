package com.practice.match;

import com.practice.PracticePlugin;
import com.practice.arena.Arena;
import com.practice.arena.ArenaType;
import com.practice.kit.Kit;
import com.practice.profile.PlayerState;
import com.practice.profile.Profile;
import com.practice.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class Match {

    public enum State { COUNTDOWN, ACTIVE, ENDED }

    private final PracticePlugin plugin;
    private final int id;
    private final Arena arena;
    /** Kit del match. Es null en los TeamFights (cada jugador tiene su propio kit). */
    private final Kit kit;
    private final boolean ranked;

    private final List<List<UUID>> teams = new ArrayList<List<UUID>>();
    private final Set<UUID> alive = new HashSet<UUID>();
    private final Set<UUID> participants = new LinkedHashSet<UUID>();
    private final Set<UUID> spectators = new HashSet<UUID>();
    private final Map<UUID, Integer> teamOf = new HashMap<UUID, Integer>();
    private final Map<UUID, UUID> lastDamager = new HashMap<UUID, UUID>();
    private final Map<UUID, Long> lastDamageTime = new HashMap<UUID, Long>();
    private final Map<UUID, Kit> playerKits = new HashMap<UUID, Kit>();
    private final Map<UUID, Integer> hits = new HashMap<UUID, Integer>();
    /** Estado original de los bloques modificados (arenas UHC) para reiniciar el mapa. */
    private final Map<String, BlockState> changedBlocks = new HashMap<String, BlockState>();
    private final Random random = new Random();

    private State state = State.COUNTDOWN;
    private long startTime = 0L;

    public Match(PracticePlugin plugin, int id, Arena arena, Kit kit, boolean ranked,
                 List<UUID> team1, List<UUID> team2) {
        this.plugin = plugin;
        this.id = id;
        this.arena = arena;
        this.kit = kit;
        this.ranked = ranked;
        teams.add(new ArrayList<UUID>(team1));
        teams.add(new ArrayList<UUID>(team2));
        for (int t = 0; t < 2; t++) {
            for (UUID u : teams.get(t)) {
                teamOf.put(u, t);
                participants.add(u);
            }
        }
    }

    public void setPlayerKits(Map<UUID, Kit> kits) {
        playerKits.putAll(kits);
    }

    // ------------------------------------------------------------------ Inicio

    public void start() {
        boolean citadel = arena.getType() == ArenaType.CITADEL;
        for (int t = 0; t < 2; t++) {
            for (UUID u : teams.get(t)) {
                Player p = Bukkit.getPlayer(u);
                if (p == null) continue;
                Profile pr = plugin.getProfiles().get(p);
                pr.setState(PlayerState.MATCH);
                pr.setMatch(this);
                pr.clearQueue();
                Util.resetPlayer(p);
                Kit k = getKitFor(u);
                if (k != null) {
                    k.apply(p);
                    // distribucion personal del editor de kits (si es valida)
                    ItemStack[] layout = pr.getLayout(k.getName());
                    if (layout != null && k.layoutValid(layout)) {
                        p.getInventory().setContents(layout);
                        p.updateInventory();
                    }
                }
                if (citadel) {
                    // En Citadel no hay perlas: se quitan de todos los inventarios
                    p.getInventory().remove(Material.ENDER_PEARL);
                    p.updateInventory();
                }
                p.teleport(spawnFor(t));
                alive.add(u);
            }
        }
        for (UUID u : participants) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) plugin.getLobby().refreshVisibility(p);
        }

        String vs;
        if (teams.get(0).size() == 1 && teams.get(1).size() == 1) {
            vs = nameOf(teams.get(0).get(0)) + " &7vs &c" + nameOf(teams.get(1).get(0));
        } else {
            vs = "&a" + teams.get(0).size() + " &7vs &c" + teams.get(1).size();
        }
        String mode = kit == null ? "TeamFight" : (ranked ? "Ranked" : "Unranked");
        String kitLabel = kit == null ? "&dClases HCF" : kit.getDisplay();
        broadcast("&8&m-----------------------------");
        broadcast("&6" + mode + " &7| Kit: " + kitLabel);
        broadcast("&a" + vs);
        broadcast("&7Arena: &f" + arena.getName() + " &8(" + arena.getType().getDisplay() + ")");
        if (arena.getType() == ArenaType.CITADEL) broadcast("&cEnder pearls deshabilitadas en esta arena.");
        if (arena.getType() == ArenaType.UHC) broadcast("&eSe puede construir. El mapa se reinicia al terminar.");
        broadcast("&8&m-----------------------------");

        final int[] count = {Math.max(1, plugin.getConfig().getInt("match.countdown", 5))};
        new BukkitRunnable() {
            @Override
            public void run() {
                if (state != State.COUNTDOWN) {
                    cancel();
                    return;
                }
                if (count[0] > 0) {
                    broadcast("&eEl match comienza en &6" + count[0] + "&e...");
                    count[0]--;
                } else {
                    state = State.ACTIVE;
                    startTime = System.currentTimeMillis();
                    broadcast("&a&l¡PELEEN!");
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }

    private Location spawnFor(int team) {
        Location base = (team == 0 ? arena.getSpawn1() : arena.getSpawn2()).clone();
        if (teams.get(team).size() > 1) {
            base.add((random.nextDouble() - 0.5) * 3, 0, (random.nextDouble() - 0.5) * 3);
        }
        return base;
    }

    // ------------------------------------------------------------------ Danos / muertes

    public void recordDamage(UUID victim, UUID attacker) {
        lastDamager.put(victim, attacker);
        lastDamageTime.put(victim, System.currentTimeMillis());
    }

    private Player killerOf(UUID victim) {
        UUID k = lastDamager.get(victim);
        Long t = lastDamageTime.get(victim);
        if (k == null || t == null || System.currentTimeMillis() - t > 15000L) return null;
        return Bukkit.getPlayer(k);
    }

    /** Boxing: suma un golpe; al llegar a boxing.hits gana su equipo. */
    public void registerHit(Player attacker) {
        if (state != State.ACTIVE) return;
        UUID u = attacker.getUniqueId();
        Integer h = hits.get(u);
        h = (h == null) ? 1 : h + 1;
        hits.put(u, h);
        int need = plugin.getConfig().getInt("boxing.hits", 100);
        if (h >= need) {
            broadcast("&a" + attacker.getName() + " &7llego a &f" + need + " &7golpes.");
            end(getTeamIndex(u));
        }
    }

    /** Llamado cuando un jugador vivo recibe dano letal / muere. */
    public void handleDeath(Player dead, Player killer) {
        if (state != State.ACTIVE) return;
        if (!alive.remove(dead.getUniqueId())) return;
        if (killer == null) killer = killerOf(dead.getUniqueId());

        Location where = dead.getLocation();
        if (killer != null && !killer.equals(dead)) {
            broadcast("&c" + dead.getName() + " &7fue eliminado por &a" + killer.getName() + "&7.");
        } else {
            broadcast("&c" + dead.getName() + " &7murio.");
        }
        makeGhost(dead, where);
        checkEnd();
    }

    /** Deja al jugador como espectador (volando, oculto para los vivos). */
    public void makeGhost(Player p, Location where) {
        Util.resetPlayer(p);
        p.setAllowFlight(true);
        p.setFlying(true);
        if (where == null || where.getY() < 1 || where.getWorld() == null) where = arena.getSpawn1();
        Location tp = where.clone().add(0, 1, 0);
        p.teleport(tp);
        plugin.getLobby().giveItems(p, "spectate");
        plugin.getLobby().refreshVisibility(p);
        plugin.getClasses().clear(p.getUniqueId());
        p.sendMessage(Util.color("&7Estas espectando. Usa el item para volver al lobby."));
    }

    public void handleQuit(Player p) {
        UUID u = p.getUniqueId();
        if (spectators.remove(u)) return;
        if (!participants.contains(u)) return;
        plugin.getClasses().clear(u);
        if (state != State.ENDED && alive.remove(u)) {
            broadcast("&c" + p.getName() + " &7se desconecto.");
            checkEnd();
        }
    }

    private void checkEnd() {
        if (state == State.ENDED) return;
        int aliveTeams = 0;
        int winner = -1;
        for (int t = 0; t < 2; t++) {
            if (aliveInTeam(t) > 0) {
                aliveTeams++;
                winner = t;
            }
        }
        if (aliveTeams <= 1) end(aliveTeams == 1 ? winner : -1);
    }

    // ------------------------------------------------------------------ Fin

    private void end(int winner) {
        if (state == State.ENDED) return;
        state = State.ENDED;

        broadcast("&8&m-----------------------------");
        if (winner < 0) {
            broadcast("&eEmpate.");
        } else {
            broadcast("&6Ganador: &a" + teamNames(winner));
        }

        if (winner >= 0) {
            int loser = 1 - winner;
            for (UUID u : teams.get(winner)) plugin.getProfiles().getOrLoad(u).addWin();
            for (UUID u : teams.get(loser)) plugin.getProfiles().getOrLoad(u).addLoss();

            if (ranked && kit != null && teams.get(0).size() == 1 && teams.get(1).size() == 1) {
                UUID w = teams.get(winner).get(0);
                UUID l = teams.get(loser).get(0);
                Profile pw = plugin.getProfiles().getOrLoad(w);
                Profile pl = plugin.getProfiles().getOrLoad(l);
                int rw = pw.getElo(kit.getName());
                int rl = pl.getElo(kit.getName());
                double k = plugin.getConfig().getInt("elo.k-factor", 32);
                double expW = 1.0 / (1.0 + Math.pow(10.0, (rl - rw) / 400.0));
                int gain = (int) Math.max(1, Math.round(k * (1.0 - expW)));
                int loss = (int) Math.max(1, Math.round(k * expW));
                pw.setElo(kit.getName(), rw + gain);
                pl.setElo(kit.getName(), rl - loss);
                broadcast("&a" + pw.getName() + " &7+" + gain + " ELO &8(&f" + pw.getElo(kit.getName()) + "&8)");
                broadcast("&c" + pl.getName() + " &7-" + loss + " ELO &8(&f" + pl.getElo(kit.getName()) + "&8)");
            }
        }
        broadcast("&8&m-----------------------------");

        long delay = plugin.getConfig().getInt("match.end-delay-ticks", 80);
        new BukkitRunnable() {
            @Override
            public void run() {
                finish();
            }
        }.runTaskLater(plugin, delay);
    }

    /** Devuelve a todos al lobby, reinicia el mapa (UHC) y libera la arena. */
    public void finish() {
        Set<UUID> all = new HashSet<UUID>(participants);
        all.addAll(spectators);
        for (UUID u : all) {
            // try/catch: si falla con un jugador, los demas igual vuelven al lobby
            try {
                plugin.getClasses().clear(u);
                Player p = Bukkit.getPlayer(u);
                if (p == null) continue;
                Profile pr = plugin.getProfiles().get(p);
                if (pr.getMatch() == this) plugin.getLobby().sendToLobby(p);
            } catch (Exception ex) {
                plugin.getLogger().warning("Error al devolver un jugador al lobby: " + ex);
            }
        }
        clearDrops();
        restoreBlocks();
        arena.setInUse(false);
        plugin.getMatches().remove(this);
    }

    /** Termina el match ya (apagado del plugin / reload). */
    public void forceStop() {
        state = State.ENDED;
        finish();
    }

    private void clearDrops() {
        try {
            Location c = arena.getSpawn1();
            double r = plugin.getConfig().getDouble("match.clear-radius", 120);
            for (Entity e : c.getWorld().getEntities()) {
                if ((e instanceof Item || e instanceof Arrow) && e.getLocation().distanceSquared(c) <= r * r) {
                    e.remove();
                }
            }
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ Bloques (arenas UHC)

    private static String key(Location l) {
        return l.getWorld().getName() + ":" + l.getBlockX() + ":" + l.getBlockY() + ":" + l.getBlockZ();
    }

    /** Guarda el estado ORIGINAL de un bloque antes de que cambie (solo la primera vez). */
    public void recordBlock(BlockState original) {
        String k = key(original.getLocation());
        if (!changedBlocks.containsKey(k)) changedBlocks.put(k, original);
    }

    /** true si el bloque fue colocado/modificado durante este match. */
    public boolean isTracked(Block b) {
        return changedBlocks.containsKey(key(b.getLocation()));
    }

    private void restoreBlocks() {
        for (BlockState s : changedBlocks.values()) {
            try {
                s.update(true, false);
            } catch (Exception ignored) {
            }
        }
        changedBlocks.clear();
    }

    /** true si la ubicacion esta dentro del radio de esta arena. */
    public boolean isNear(Location l) {
        Location c = arena.getSpawn1();
        if (c == null || l.getWorld() == null || !l.getWorld().equals(c.getWorld())) return false;
        double r = plugin.getConfig().getDouble("match.clear-radius", 120);
        return l.distanceSquared(c) <= r * r;
    }

    // ------------------------------------------------------------------ Espectadores

    public void addSpectator(Player p, Location target) {
        spectators.add(p.getUniqueId());
        Profile pr = plugin.getProfiles().get(p);
        pr.setState(PlayerState.SPECTATING);
        pr.setMatch(this);
        Util.resetPlayer(p);
        p.setAllowFlight(true);
        p.setFlying(true);
        p.teleport(target != null ? target : arena.getSpawn1());
        plugin.getLobby().giveItems(p, "spectate");
        plugin.getLobby().refreshVisibility(p);
    }

    // ------------------------------------------------------------------ Utilidades

    public void broadcast(String msg) {
        String m = Util.color(msg);
        Set<UUID> all = new HashSet<UUID>(participants);
        all.addAll(spectators);
        for (UUID u : all) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) p.sendMessage(m);
        }
    }

    private String nameOf(UUID u) {
        Player p = Bukkit.getPlayer(u);
        if (p != null) return p.getName();
        return plugin.getProfiles().getOrLoad(u).getName();
    }

    private String teamNames(int team) {
        StringBuilder sb = new StringBuilder();
        List<UUID> l = teams.get(team);
        for (int i = 0; i < l.size(); i++) {
            if (i > 0) sb.append("&7, &a");
            if (i >= 5) {
                sb.append("+").append(l.size() - 5).append(" mas");
                break;
            }
            sb.append(nameOf(l.get(i)));
        }
        return sb.toString();
    }

    public int aliveInTeam(int t) {
        int n = 0;
        for (UUID u : teams.get(t)) if (alive.contains(u)) n++;
        return n;
    }

    public int getId() { return id; }
    public Arena getArena() { return arena; }
    public Kit getKit() { return kit; }
    public boolean isRanked() { return ranked; }
    public State getState() { return state; }
    public boolean isAlive(UUID u) { return alive.contains(u); }
    public boolean isParticipant(UUID u) { return participants.contains(u); }
    public Set<UUID> getAlive() { return alive; }
    public Set<UUID> getParticipants() { return participants; }
    public List<UUID> getTeam(int t) { return teams.get(t); }
    public int getTeamIndex(UUID u) { Integer t = teamOf.get(u); return t == null ? -1 : t; }
    public boolean isSolo() { return teams.get(0).size() == 1 && teams.get(1).size() == 1; }
    public boolean isTeamFight() { return kit == null; }
    public long getDurationSeconds() { return startTime == 0 ? 0 : (System.currentTimeMillis() - startTime) / 1000; }
    public int getHits(UUID u) { Integer h = hits.get(u); return h == null ? 0 : h; }

    public Kit.Rule getRule() { return kit == null ? Kit.Rule.NORMAL : kit.getRule(); }

    public Kit getKitFor(UUID u) {
        Kit k = playerKits.get(u);
        return k != null ? k : kit;
    }

    public String getKitDisplay(UUID u) {
        Kit k = getKitFor(u);
        return k == null ? "TeamFight" : k.getDisplay();
    }

    public UUID getOpponentId(UUID u) {
        int t = getTeamIndex(u);
        if (t < 0 || !isSolo()) return null;
        return teams.get(1 - t).get(0);
    }

    public String getOpponentName(UUID u) {
        UUID o = getOpponentId(u);
        return o == null ? "-" : nameOf(o);
    }

    /** Si "viewer" puede ver a "other" (jugadores en el mismo match). */
    public boolean canSee(UUID viewer, UUID other) {
        if (alive.contains(other)) return true;
        return !alive.contains(viewer);
    }
}
