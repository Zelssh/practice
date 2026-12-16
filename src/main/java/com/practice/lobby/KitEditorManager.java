package com.practice.lobby;

import com.practice.PracticePlugin;
import com.practice.kit.Kit;
import com.practice.profile.PlayerState;
import com.practice.profile.Profile;
import com.practice.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * Editor de kits estilo Minemen: arriba un menu con botones (Guardar / Reiniciar / Cancelar /
 * Rellenar slots vacios) y abajo tu inventario, donde mueves los items a tu gusto.
 * No se pueden agregar ni quitar items (salvo rellenar con la pocion principal del kit).
 */
public class KitEditorManager {

    public static final int SLOT_SAVE = 11;
    public static final int SLOT_RESET = 13;
    public static final int SLOT_CANCEL = 15;
    public static final int SLOT_FILL = 43;
    private static final int MENU_SIZE = 45;

    private final PracticePlugin plugin;

    public KitEditorManager(PracticePlugin plugin) {
        this.plugin = plugin;
    }

    public void open(final Player p, final Kit kit) {
        Profile pr = plugin.getProfiles().get(p);
        if (pr.getState() != PlayerState.LOBBY || plugin.getParties().get(p) != null || pr.isStaffMode()) {
            plugin.msg(p, "&cSolo podes editar kits desde el lobby y sin party.");
            return;
        }
        if (!kit.hasItems()) {
            plugin.msg(p, "&cEse kit no tiene items para editar.");
            return;
        }
        pr.setState(PlayerState.EDITOR);
        pr.setEditingKit(kit.getName());
        Util.resetPlayer(p);
        load(p, pr, kit);

        EditorMenu holder = new EditorMenu(kit.getName());
        String name = ChatColor.stripColor(Util.color(kit.getDisplay()));
        String title = Util.color("&eEditando: &f" + name);
        if (title.length() > 32) title = title.substring(0, 32);
        Inventory inv = Bukkit.createInventory(holder, MENU_SIZE, title);
        holder.setInventory(inv);

        inv.setItem(SLOT_SAVE, button(5, "&a&lGuardar", "&7Guarda los cambios y vuelve", "&7al lobby.", "&eClick para guardar!"));
        inv.setItem(SLOT_RESET, button(4, "&e&lReiniciar", "&7Revierte todos los cambios", "&7a la distribucion original.", "&eClick para reiniciar!"));
        inv.setItem(SLOT_CANCEL, button(14, "&c&lCancelar", "&7No guarda y vuelve", "&7al lobby.", "&eClick para cancelar!"));
        ItemStack filler = kit.getFiller();
        if (filler != null) {
            ItemMeta meta = filler.getItemMeta();
            List<String> lore = new ArrayList<String>();
            lore.add(Util.color("&7Llena los slots vacios de tu"));
            lore.add(Util.color("&7inventario con esta pocion."));
            lore.add("");
            lore.add(Util.color("&eClick para rellenar!"));
            meta.setDisplayName(Util.color("&a&lRellenar slots vacios"));
            meta.setLore(lore);
            filler.setItemMeta(meta);
            inv.setItem(SLOT_FILL, filler);
        }

        p.sendMessage(Util.color("&6Editando " + kit.getDisplay() + "&6: mueve los items de tu inventario (abajo) y usa los botones de arriba."));
        // se abre en el tick siguiente para no pisar el menu anterior que se esta cerrando
        final Inventory menu = inv;
        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                Profile cur = plugin.getProfiles().get(p);
                if (p.isOnline() && cur.getState() == PlayerState.EDITOR) p.openInventory(menu);
            }
        });
    }

    private ItemStack button(int woolData, String name, String... lore) {
        List<String> l = new ArrayList<String>();
        for (String s : lore) l.add(s);
        return Util.item(Material.WOOL, 1, woolData, name, l);
    }

    private void load(Player p, Profile pr, Kit kit) {
        kit.apply(p);
        ItemStack[] layout = pr.getLayout(kit.getName());
        if (layout != null && kit.layoutValid(layout)) {
            p.getInventory().setContents(layout);
            p.updateInventory();
        }
    }

    private Kit current(Player p, Profile pr) {
        Kit kit = pr.getEditingKit() == null ? null : plugin.getKits().get(pr.getEditingKit());
        if (kit == null) {
            plugin.msg(p, "&cEse kit ya no existe.");
            exit(p);
        }
        return kit;
    }

    /** Click en un boton del menu superior. */
    public void handleClick(Player p, int slot) {
        if (slot == SLOT_SAVE) save(p);
        else if (slot == SLOT_RESET) reset(p);
        else if (slot == SLOT_CANCEL) {
            plugin.msg(p, "&eEdicion cancelada (no se guardo nada).");
            exit(p);
        } else if (slot == SLOT_FILL) fill(p);
    }

    public void fill(Player p) {
        Profile pr = plugin.getProfiles().get(p);
        if (pr.getState() != PlayerState.EDITOR) return;
        Kit kit = pr.getEditingKit() == null ? null : plugin.getKits().get(pr.getEditingKit());
        if (kit == null) return;
        ItemStack filler = kit.getFiller();
        if (filler == null) return;
        for (int i = 0; i < 36; i++) {
            ItemStack cur = p.getInventory().getItem(i);
            if (cur == null || cur.getType() == Material.AIR) p.getInventory().setItem(i, filler.clone());
        }
        p.updateInventory();
    }

    public void save(Player p) {
        Profile pr = plugin.getProfiles().get(p);
        if (pr.getState() != PlayerState.EDITOR) {
            plugin.msg(p, "&cNo estas editando ningun kit.");
            return;
        }
        Kit kit = current(p, pr);
        if (kit == null) return;
        ItemStack[] contents = p.getInventory().getContents();
        if (!kit.layoutValid(contents)) {
            plugin.msg(p, "&cTu inventario no coincide con el kit: faltan items. Pone todos los items en tu inventario o usa &fReiniciar&c.");
            return;
        }
        pr.setLayout(kit.getName(), contents);
        plugin.getProfiles().save(pr);
        plugin.msg(p, "&aDistribucion de " + kit.getDisplay() + " &aguardada.");
        exit(p);
    }

    public void reset(Player p) {
        Profile pr = plugin.getProfiles().get(p);
        if (pr.getState() != PlayerState.EDITOR) {
            plugin.msg(p, "&cNo estas editando ningun kit.");
            return;
        }
        Kit kit = current(p, pr);
        if (kit == null) return;
        pr.removeLayout(kit.getName());
        plugin.getProfiles().save(pr);
        kit.apply(p);
        plugin.msg(p, "&eDistribucion original restaurada.");
    }

    /** Sale del editor (sin guardar) y vuelve al lobby. */
    public void exit(Player p) {
        Profile pr = plugin.getProfiles().get(p);
        pr.setEditingKit(null);
        Object holder = p.getOpenInventory() == null ? null : p.getOpenInventory().getTopInventory().getHolder();
        if (holder instanceof EditorMenu && !((EditorMenu) holder).isDone()) {
            ((EditorMenu) holder).setDone(true);
            p.closeInventory();
        }
        plugin.getLobby().sendToLobby(p);
    }
}
