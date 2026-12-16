package com.practice.party;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class Party {

    private UUID leader;
    private final Set<UUID> members = new LinkedHashSet<UUID>();
    private final Map<UUID, Long> invites = new HashMap<UUID, Long>();
    /** Clase (kit de TeamFight) de cada miembro. Por defecto "diamond". */
    private final Map<UUID, String> classes = new HashMap<UUID, String>();

    public Party(UUID leader) {
        this.leader = leader;
        this.members.add(leader);
    }

    public UUID getLeader() { return leader; }
    public void setLeader(UUID leader) { this.leader = leader; }
    public Set<UUID> getMembers() { return members; }
    public Map<UUID, Long> getInvites() { return invites; }
    public Map<UUID, String> getClasses() { return classes; }
    public boolean isLeader(UUID u) { return leader.equals(u); }
    public int size() { return members.size(); }
}
