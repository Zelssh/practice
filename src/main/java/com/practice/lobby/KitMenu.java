package com.practice.lobby;

import com.practice.kit.Kit;
import com.practice.queue.QueueMode;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

public class KitMenu implements InventoryHolder {

    private Inventory inventory;
    private final QueueMode mode;
    private final Map<Integer, Kit> slots = new HashMap<Integer, Kit>();

    public KitMenu(QueueMode mode) { this.mode = mode; }

    public void setInventory(Inventory inventory) { this.inventory = inventory; }

    @Override
    public Inventory getInventory() { return inventory; }

    public QueueMode getMode() { return mode; }
    public Map<Integer, Kit> getSlots() { return slots; }
}
