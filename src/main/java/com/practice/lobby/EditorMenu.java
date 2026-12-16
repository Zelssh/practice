package com.practice.lobby;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Menu superior del editor de kits (botones). El inventario del jugador, abajo, es la distribucion. */
public class EditorMenu implements InventoryHolder {

    private Inventory inventory;
    private final String kitName;
    private boolean done;

    public EditorMenu(String kitName) { this.kitName = kitName; }

    public void setInventory(Inventory inventory) { this.inventory = inventory; }

    @Override
    public Inventory getInventory() { return inventory; }

    public String getKitName() { return kitName; }
    public boolean isDone() { return done; }
    public void setDone(boolean done) { this.done = done; }
}
