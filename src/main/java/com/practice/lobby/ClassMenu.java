package com.practice.lobby;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Menu para elegir la clase (Diamond, Bard, Rogue, Archer...) de cada miembro de la party. */
public class ClassMenu implements InventoryHolder {

    private Inventory inventory;
    private final Map<Integer, UUID> slots = new HashMap<Integer, UUID>();

    public void setInventory(Inventory inventory) { this.inventory = inventory; }

    @Override
    public Inventory getInventory() { return inventory; }

    public Map<Integer, UUID> getSlots() { return slots; }
}
