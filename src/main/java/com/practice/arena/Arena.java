package com.practice.arena;

import org.bukkit.Location;

public class Arena {

    private final String name;
    private Location spawn1;
    private Location spawn2;
    private ArenaType type = ArenaType.NORMAL;
    private boolean inUse;

    public Arena(String name) { this.name = name; }

    public String getName() { return name; }
    public Location getSpawn1() { return spawn1; }
    public Location getSpawn2() { return spawn2; }
    public void setSpawn1(Location l) { this.spawn1 = l; }
    public void setSpawn2(Location l) { this.spawn2 = l; }
    public ArenaType getType() { return type; }
    public void setType(ArenaType type) { this.type = type; }
    public boolean isInUse() { return inUse; }
    public void setInUse(boolean inUse) { this.inUse = inUse; }

    public boolean isReady() {
        return spawn1 != null && spawn2 != null && spawn1.getWorld() != null
                && spawn1.getWorld().equals(spawn2.getWorld());
    }
}
