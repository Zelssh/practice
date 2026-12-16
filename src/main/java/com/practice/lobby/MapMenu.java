package com.practice.lobby;

import com.practice.arena.Arena;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

/** Menu para elegir el mapa de un TeamFight. */
public class MapMenu implements InventoryHolder {

    private Inventory inventory;
    private final Map<Integer, Arena> slots = new HashMap<Integer, Arena>();

    public void setInventory(Inventory inventory) { this.inventory = inventory; }

    @Override
    public Inventory getInventory() { return inventory; }

    public Map<Integer, Arena> getSlots() { return slots; }
}
