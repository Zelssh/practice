package com.practice.party;

import com.practice.PracticePlugin;
import com.practice.arena.Arena;
import com.practice.arena.ArenaType;
import com.practice.kit.Kit;
import com.practice.profile.PlayerState;
import com.practice.profile.Profile;
import com.practice.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public class PartyManager {

    private static class Challenge {
        final UUID fromLeader;
        final Kit kit;
        final long expires;

        Challenge(UUID fromLeader, Kit kit, long expires) {
            this.fromLeader = fromLeader;
            this.kit = kit;
            this.expires = expires;
        }
    }

    private final PracticePlugin plugin;
    private final Map<UUID, Party> byMember = new HashMap<UUID, Party>();
    /** clave: lider de la party retada */
    private final Map<UUID, Challenge> challenges = new HashMap<UUID, Challenge>();
    private final Random random = new Random();

    public PartyManager(PracticePlugin plugin) {
        this.plugin = plugin;
    }

    public Party get(Player p) { return byMember.get(p.getUniqueId()); }
    public Party get(UUID u) { return byMember.get(u); }

    // ------------------------------------------------------------------ Gestion

    public void create(Player p) {
        if (get(p) != null) {
            plugin.msg(p, "&cYa estas en una party.");
            return;
        }
        Profile pr = plugin.getProfiles().get(p);
        if (pr.getState() != PlayerState.LOBBY || pr.isStaffMode()) {
            plugin.msg(p, "&cSolo podes crear una party desde el lobby (y fuera del modo staff).");
            return;
        }
        Party party = new Party(p.getUniqueId());
        byMember.put(p.getUniqueId(), party);
        plugin.getLobby().refreshItems(p); // cambia la hotbar a las opciones de party
        plugin.msg(p, "&aParty creada. Invita jugadores con &f/party invite <jugador>&a.");
    }

    public void invite(Player leader, Player target) {
        Party party = get(leader);
        if (party == null) {
            create(leader);
            party = get(leader);
            if (party == null) return;
        }
        if (!party.isLeader(leader.getUniqueId())) {
            plugin.msg(leader, "&cSolo el lider puede invitar.");
            return;
        }
        if (target.equals(leader)) return;
        if (get(target) != null) {
            plugin.msg(leader, "&c" + target.getName() + " ya esta en una party.");
            return;
        }
        if (party.size() >= plugin.getConfig().getInt("party.max-size", 50)) {
            plugin.msg(leader, "&cLa party esta llena.");
            return;
        }
        long exp = System.currentTimeMillis() + plugin.getConfig().getInt("party.invite-expire-seconds", 60) * 1000L;
        party.getInvites().put(target.getUniqueId(), exp);
        plugin.msg(leader, "&aInvitaste a &f" + target.getName() + "&a a tu party.");
        plugin.msg(target, "&f" + leader.getName() + " &7te invito a su party. Acepta con &a/party accept " + leader.getName());
    }

    public void accept(Player p, String leaderName) {
        Player leader = Bukkit.getPlayerExact(leaderName);
        if (leader == null) {
            plugin.msg(p, "&cJugador no encontrado.");
            return;
        }
        // 1) invitacion a party
        Party party = get(leader);
        if (party != null && party.isLeader(leader.getUniqueId()) && party.getInvites().containsKey(p.getUniqueId())) {
            long exp = party.getInvites().remove(p.getUniqueId());
            if (exp < System.currentTimeMillis()) {
                plugin.msg(p, "&cLa invitacion expiro.");
                return;
            }
            if (get(p) != null) {
                plugin.msg(p, "&cYa estas en una party.");
                return;
            }
            if (plugin.getProfiles().get(p).getState() != PlayerState.LOBBY) {
                plugin.msg(p, "&cSolo podes unirte desde el lobby.");
                return;
            }
            if (party.size() >= plugin.getConfig().getInt("party.max-size", 50)) {
                plugin.msg(p, "&cLa party esta llena.");
                return;
            }
            plugin.getQueues().cancelParty(party, true); // si estaban en cola 2v2, se cancela
            party.getMembers().add(p.getUniqueId());
            byMember.put(p.getUniqueId(), party);
            plugin.getLobby().refreshItems(p);
            broadcast(party, "&a" + p.getName() + " &7se unio a la party. &8(" + party.size() + ")");
            return;
        }
        // 2) reto party vs party
        Party mine = get(p);
        Challenge ch = mine != null ? challenges.get(mine.getLeader()) : null;
        if (ch != null && ch.fromLeader.equals(leader.getUniqueId())) {
            if (!mine.isLeader(p.getUniqueId())) {
                plugin.msg(p, "&cSolo el lider puede aceptar el reto.");
                return;
            }
            challenges.remove(mine.getLeader());
            if (ch.expires < System.currentTimeMillis()) {
                plugin.msg(p, "&cEl reto expiro.");
                return;
            }
            Party other = get(leader);
            if (other == null) {
                plugin.msg(p, "&cLa party rival ya no existe.");
                return;
            }
            startPartyMatch(other, mine, ch.kit, p);
            return;
        }
        plugin.msg(p, "&cNo tenes ninguna invitacion ni reto de ese jugador.");
    }

    public void leave(Player p) {
        Party party = get(p);
        if (party == null) {
            plugin.msg(p, "&cNo estas en una party.");
            return;
        }
        Profile pr = plugin.getProfiles().get(p);
        if (pr.getState() == PlayerState.MATCH && !pr.isGhost()) {
            plugin.msg(p, "&cNo podes salir de la party en medio de un match.");
            return;
        }
        // Si estaba en cola 2v2 se cancela la cola para toda la party
        plugin.getQueues().cancelParty(party, true);
        removeMember(party, p.getUniqueId(), p.getName() + " salio de la party.");
        plugin.msg(p, "&cSaliste de la party.");
        // el que sale vuelve a las opciones normales (Unranked, Ranked, Party)
        plugin.getLobby().refreshItems(p);
    }

    /**
     * Quita a un miembro. Si era el lider y quedan jugadores, el liderazgo pasa a uno al azar.
     * Si era el ultimo, la party se elimina. Tambien se usa al desconectarse.
     */
    public void removeMember(Party party, UUID u, String message) {
        plugin.getQueues().cancelParty(party, true);
        party.getMembers().remove(u);
        party.getClasses().remove(u);
        byMember.remove(u);
        if (party.getMembers().isEmpty()) {
            challenges.remove(party.getLeader());
            return;
        }
        if (party.isLeader(u)) {
            challenges.remove(u);
            List<UUID> list = new ArrayList<UUID>(party.getMembers());
            UUID next = list.get(random.nextInt(list.size()));
            party.setLeader(next);
            Player np = Bukkit.getPlayer(next);
            broadcast(party, "&e" + (np != null ? np.getName() : "?") + " &7es el nuevo lider de la party.");
            if (np != null) plugin.getLobby().refreshItems(np); // recibe la hotbar de lider
        }
        if (message != null) broadcast(party, "&c" + message);
    }

    public void kick(Player leader, String name) {
        Party party = get(leader);
        if (party == null || !party.isLeader(leader.getUniqueId())) {
            plugin.msg(leader, "&cNo sos lider de una party.");
            return;
        }
        Player t = Bukkit.getPlayerExact(name);
        if (t == null || get(t) != party || t.equals(leader)) {
            plugin.msg(leader, "&cEse jugador no esta en tu party.");
            return;
        }
        Profile pt = plugin.getProfiles().get(t);
        if (pt.getState() == PlayerState.MATCH && !pt.isGhost()) {
            plugin.msg(leader, "&cNo podes echarlo en medio de un match.");
            return;
        }
        removeMember(party, t.getUniqueId(), t.getName() + " fue expulsado de la party.");
        plugin.msg(t, "&cFuiste expulsado de la party.");
        plugin.getLobby().refreshItems(t);
    }

    public void disband(Player leader) {
        Party party = get(leader);
        if (party == null || !party.isLeader(leader.getUniqueId())) {
            plugin.msg(leader, "&cNo sos lider de una party.");
            return;
        }
        plugin.getQueues().cancelParty(party, true);
        for (UUID u : new ArrayList<UUID>(party.getMembers())) {
            byMember.remove(u);
            Player p = Bukkit.getPlayer(u);
            if (p != null) {
                plugin.msg(p, "&cLa party fue disuelta.");
                plugin.getLobby().refreshItems(p);
            }
        }
        party.getMembers().clear();
        challenges.remove(party.getLeader());
    }

    public void info(Player p) {
        Party party = get(p);
        if (party == null) {
            plugin.msg(p, "&cNo estas en una party.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (UUID u : party.getMembers()) {
            Player m = Bukkit.getPlayer(u);
            String n = m != null ? m.getName() : "?";
            if (sb.length() > 0) sb.append("&7, ");
            sb.append(party.isLeader(u) ? "&6" : "&f").append(n);
        }
        p.sendMessage(Util.color("&8&m------------------------"));
        p.sendMessage(Util.color("&dParty &7(" + party.size() + ")"));
        p.sendMessage(Util.color(sb.toString()));
        p.sendMessage(Util.color("&8&m------------------------"));
    }

    public void broadcast(Party party, String msg) {
        for (UUID u : party.getMembers()) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) plugin.msg(p, msg);
        }
    }

    // ------------------------------------------------------------------ Clases de TeamFight

    /** Kit (clase) asignado a un miembro; por defecto Diamond. */
    public Kit classKit(Party party, UUID u) {
        String name = party.getClasses().get(u);
        Kit k = name == null ? null : plugin.getKits().get(name);
        if (k == null || !k.isTeamfight() || !k.isEnabled()) k = plugin.getKits().get("diamond");
        if (k == null || !k.isTeamfight() || !k.isEnabled()) {
            List<Kit> all = plugin.getKits().teamfightKits();
            k = all.isEmpty() ? null : all.get(0);
        }
        return k;
    }

    /** Cambia la clase de un miembro a la siguiente (o anterior) de la lista de kits de TeamFight. */
    public Kit cycleClass(Party party, UUID member, boolean forward) {
        List<Kit> list = plugin.getKits().teamfightKits();
        if (list.isEmpty()) return null;
        Kit cur = classKit(party, member);
        int idx = Math.max(0, list.indexOf(cur));
        idx = forward ? (idx + 1) % list.size() : (idx - 1 + list.size()) % list.size();
        Kit next = list.get(idx);
        party.getClasses().put(member, next.getName());
        return next;
    }

    // ------------------------------------------------------------------ TeamFight

    /**
     * Divide la party en dos equipos iguales (la mitad cada uno). Si es impar,
     * un jugador al azar queda como espectador.
     */
    public void startTeamFight(Player leader, Arena arena) {
        Party party = get(leader);
        if (party == null || !party.isLeader(leader.getUniqueId())) {
            plugin.msg(leader, "&cSolo el lider de una party puede iniciar un TeamFight.");
            return;
        }
        if (party.size() < 2) {
            plugin.msg(leader, "&cNecesitas al menos 2 jugadores en la party.");
            return;
        }
        if (arena == null || !arena.isReady()) {
            plugin.msg(leader, "&cEsa arena no existe o no esta completa.");
            return;
        }
        if (!arena.getType().isTeamFightMap()) {
            plugin.msg(leader, "&cEsa arena no es de TeamFight. Debe crearse con &f/arena create <nombre> set TEAMFIGHT&c.");
            return;
        }
        if (arena.isInUse()) {
            plugin.msg(leader, "&cEsa arena esta en uso ahora mismo. Elegi otra.");
            return;
        }
        if (plugin.getKits().teamfightKits().isEmpty()) {
            plugin.msg(leader, "&cNo hay kits de TeamFight. Marca alguno con &f/kit teamfight <kit> true&c.");
            return;
        }
        if (!allInLobby(party, leader)) return;

        List<UUID> all = new ArrayList<UUID>(party.getMembers());
        Collections.shuffle(all);
        int half = all.size() / 2;
        List<UUID> a = new ArrayList<UUID>(all.subList(0, half));
        List<UUID> b = new ArrayList<UUID>(all.subList(half, half * 2));
        List<UUID> extra = new ArrayList<UUID>(all.subList(half * 2, all.size()));

        Map<UUID, Kit> kits = new HashMap<UUID, Kit>();
        for (UUID u : a) kits.put(u, classKit(party, u));
        for (UUID u : b) kits.put(u, classKit(party, u));

        com.practice.match.Match m = plugin.getMatches().createTeamFight(a, b, kits, arena);
        for (UUID u : extra) {
            Player sp = Bukkit.getPlayer(u);
            if (sp == null) continue;
            m.addSpectator(sp, null);
            plugin.msg(sp, "&eLa party es impar: quedaste de espectador en este TeamFight.");
        }
    }

    // ------------------------------------------------------------------ Party vs Party

    /** Reta a otra party (party vs party) con un kit. */
    public void duel(Player leader, Player targetPlayer, Kit kit) {
        Party mine = get(leader);
        if (mine == null || !mine.isLeader(leader.getUniqueId())) {
            plugin.msg(leader, "&cSolo el lider de una party puede retar.");
            return;
        }
        Party other = get(targetPlayer);
        if (other == null) {
            plugin.msg(leader, "&c" + targetPlayer.getName() + " no esta en una party.");
            return;
        }
        if (other == mine) {
            plugin.msg(leader, "&cEs tu propia party.");
            return;
        }
        if (!allInLobby(mine, leader)) return;
        Player otherLeader = Bukkit.getPlayer(other.getLeader());
        if (otherLeader == null) return;
        long exp = System.currentTimeMillis() + plugin.getConfig().getInt("party.challenge-expire-seconds", 60) * 1000L;
        challenges.put(other.getLeader(), new Challenge(leader.getUniqueId(), kit, exp));
        plugin.msg(leader, "&aReto enviado a la party de &f" + otherLeader.getName() + " &7(" + mine.size() + "v" + other.size() + ").");
        plugin.msg(otherLeader, "&dLa party de &f" + leader.getName() + " &7(" + mine.size() + " jugadores) los reta con el kit "
                + kit.getDisplay() + "&7. Acepta con &a/party accept " + leader.getName());
    }

    private void startPartyMatch(Party a, Party b, Kit kit, Player acceptor) {
        Player la = Bukkit.getPlayer(a.getLeader());
        if (la == null || !allInLobby(a, la) || !allInLobby(b, acceptor)) return;
        // Kits de TeamFight (HCF) se juegan en mapas TEAMFIGHT (o Citadel); el resto segun el tipo del kit
        ArenaType type = kit.isTeamfight() ? ArenaType.TEAMFIGHT : kit.getArenaType();
        Arena arena = plugin.getArenas().getFree(type);
        if (arena == null && kit.isTeamfight()) arena = plugin.getArenas().getFree(ArenaType.CITADEL);
        if (arena == null) {
            plugin.msg(acceptor, "&cNo hay arenas libres de tipo " + type.getDisplay() + ".");
            plugin.msg(la, "&cNo hay arenas libres de tipo " + type.getDisplay() + ".");
            return;
        }
        plugin.getMatches().create(new ArrayList<UUID>(a.getMembers()), new ArrayList<UUID>(b.getMembers()), kit, false, arena);
    }

    private boolean allInLobby(Party party, Player notify) {
        for (UUID u : party.getMembers()) {
            Player m = Bukkit.getPlayer(u);
            if (m == null) {
                plugin.msg(notify, "&cUn miembro de la party esta desconectado.");
                return false;
            }
            if (plugin.getProfiles().get(m).getState() != PlayerState.LOBBY) {
                plugin.msg(notify, "&c" + m.getName() + " no esta en el lobby (esta en cola o en un match).");
                return false;
            }
        }
        return true;
    }
}
