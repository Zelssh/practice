package com.practice.match;

import com.practice.PracticePlugin;
import com.practice.arena.Arena;
import com.practice.arena.ArenaType;
import com.practice.kit.Kit;
import org.bukkit.Location;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MatchManager {

    private final PracticePlugin plugin;
    private final List<Match> matches = new ArrayList<Match>();
    private int nextId = 1;

    public MatchManager(PracticePlugin plugin) {
        this.plugin = plugin;
    }

    public Match create(List<UUID> team1, List<UUID> team2, Kit kit, boolean ranked, Arena arena) {
        Match m = new Match(plugin, nextId++, arena, kit, ranked, team1, team2);
        arena.setInUse(true);
        matches.add(m);
        m.start();
        return m;
    }

    /** TeamFight: cada jugador recibe su propio kit (clase HCF). */
    public Match createTeamFight(List<UUID> team1, List<UUID> team2, Map<UUID, Kit> kits, Arena arena) {
        Match m = new Match(plugin, nextId++, arena, null, false, team1, team2);
        m.setPlayerKits(kits);
        arena.setInUse(true);
        matches.add(m);
        m.start();
        return m;
    }

    public void remove(Match m) { matches.remove(m); }

    public List<Match> all() { return new ArrayList<Match>(matches); }

    /** Match UHC en curso cuya arena contiene esta ubicacion (para liquidos/fuego). */
    public Match findUhcMatchAt(Location l) {
        for (Match m : matches) {
            if (m.getArena().getType() != ArenaType.UHC || m.getState() == Match.State.ENDED) continue;
            if (m.isNear(l)) return m;
        }
        return null;
    }

    public int countPlayers() {
        int n = 0;
        for (Match m : matches) n += m.getParticipants().size();
        return n;
    }

    public int countPlayers(Kit kit) {
        int n = 0;
        for (Match m : matches) if (m.getKit() == kit) n += m.getParticipants().size();
        return n;
    }

    public void endAll() {
        for (Match m : new ArrayList<Match>(matches)) m.forceStop();
    }
}
