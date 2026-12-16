package com.practice.command;

import com.practice.PracticePlugin;
import com.practice.arena.ArenaType;
import com.practice.kit.Kit;
import com.practice.util.Util;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public class KitCommand implements CommandExecutor {

    private final PracticePlugin plugin;

    public KitCommand(PracticePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("Solo jugadores.");
            return true;
        }
        Player p = (Player) sender;
        if (!p.hasPermission("practice.admin")) {
            plugin.msg(p, "&cNo tenes permiso.");
            return true;
        }
        if (a.length == 0) {
            help(p);
            return true;
        }
        String sub = a[0].toLowerCase();

        if (sub.equals("list")) {
            p.sendMessage(Util.color("&6Kits:"));
            for (Kit k : plugin.getKits().all()) {
                p.sendMessage(Util.color(" &f" + k.getName() + " &7- " + k.getDisplay()
                        + " &8[colas: " + k.isQueueable() + ", ranked: " + k.isRanked() + ", teamfight: " + k.isTeamfight()
                        + ", arena: " + k.getArenaType().name() + ", regla: " + k.getRule().name()
                        + ", activo: " + k.isEnabled() + "]"));
            }
            return true;
        }
        if (a.length < 2) {
            help(p);
            return true;
        }
        String name = a[1];

        if (sub.equals("create")) {
            if (plugin.getKits().get(name) != null) {
                plugin.msg(p, "&cYa existe un kit con ese nombre. Usa &f/kit update " + name);
                return true;
            }
            plugin.getKits().create(name, p);
            plugin.msg(p, "&aKit &f" + name + " &acreado con tu inventario y armadura actuales (aparece en Unranked/Ranked/2v2).");
            return true;
        }

        Kit k = plugin.getKits().get(name);
        if (k == null) {
            plugin.msg(p, "&cKit no encontrado.");
            return true;
        }

        if (sub.equals("update") || sub.equals("setinv")) {
            k.loadFrom(p);
            plugin.getKits().save();
            plugin.msg(p, "&aKit &f" + k.getName() + " &aactualizado con tu inventario actual.");
        } else if (sub.equals("give") || sub.equals("load")) {
            k.apply(p);
            plugin.msg(p, "&aKit cargado. Editalo y usa &f/kit update " + k.getName() + "&a para guardarlo.");
        } else if (sub.equals("delete")) {
            plugin.getKits().delete(name);
            plugin.msg(p, "&cKit eliminado.");
        } else if (sub.equals("display") && a.length >= 3) {
            StringBuilder sb = new StringBuilder();
            for (int i = 2; i < a.length; i++) sb.append(i > 2 ? " " : "").append(a[i]);
            k.setDisplay(sb.toString());
            plugin.getKits().save();
            plugin.msg(p, "&aNombre visible: " + Util.color(k.getDisplay()));
        } else if (sub.equals("icon")) {
            ItemStack hand = p.getItemInHand();
            if (hand == null || hand.getType() == Material.AIR) {
                plugin.msg(p, "&cSostene un item en la mano.");
            } else {
                k.setIcon(new ItemStack(hand.getType(), 1, hand.getDurability()));
                plugin.getKits().save();
                plugin.msg(p, "&aIcono actualizado.");
            }
        } else if (sub.equals("ranked") && a.length >= 3) {
            k.setRanked(Boolean.parseBoolean(a[2]));
            plugin.getKits().save();
            plugin.msg(p, "&aRanked: &f" + k.isRanked());
        } else if (sub.equals("enabled") && a.length >= 3) {
            k.setEnabled(Boolean.parseBoolean(a[2]));
            plugin.getKits().save();
            plugin.msg(p, "&aActivo: &f" + k.isEnabled());
        } else if (sub.equals("queueable") && a.length >= 3) {
            k.setQueueable(Boolean.parseBoolean(a[2]));
            plugin.getKits().save();
            plugin.msg(p, "&aAparece en Unranked/Ranked/2v2: &f" + k.isQueueable());
        } else if (sub.equals("teamfight") && a.length >= 3) {
            k.setTeamfight(Boolean.parseBoolean(a[2]));
            plugin.getKits().save();
            plugin.msg(p, "&aKit de TeamFight (clase asignable en party): &f" + k.isTeamfight());
        } else if (sub.equals("arena") && a.length >= 3) {
            ArenaType t = ArenaType.parse(a[2]);
            if (t == null) {
                plugin.msg(p, "&cTipo invalido. Tipos: &fNORMAL, UHC, CITADEL, SUMO, TEAMFIGHT");
            } else {
                k.setArenaType(t);
                plugin.getKits().save();
                plugin.msg(p, "&aEste kit usara arenas de tipo &b" + t.name() + "&a.");
            }
        } else if (sub.equals("rule") && a.length >= 3) {
            Kit.Rule r = Kit.Rule.parse(a[2]);
            if (r == null) {
                plugin.msg(p, "&cRegla invalida. Reglas: &fNORMAL, SUMO, BOXING");
            } else {
                k.setRule(r);
                plugin.getKits().save();
                plugin.msg(p, "&aRegla: &f" + r.name());
            }
        } else {
            help(p);
        }
        return true;
    }

    private void help(Player p) {
        String[] l = {
                "&8&m------------------------",
                "&6/kit list",
                "&6/kit create <nombre> &7- Crea un kit con tu inventario y armadura actuales",
                "&6/kit give <nombre> &7- Te carga el kit para editarlo",
                "&6/kit update <nombre> &7- Guarda tu inventario actual en el kit",
                "&6/kit display <nombre> <texto con &colores>",
                "&6/kit icon <nombre> &7- Usa el item en tu mano como icono",
                "&6/kit ranked <nombre> <true|false>",
                "&6/kit queueable <nombre> <true|false> &7- Aparece en Unranked/Ranked/2v2",
                "&6/kit teamfight <nombre> <true|false> &7- Clase asignable en TeamFights",
                "&6/kit arena <nombre> <NORMAL|UHC|CITADEL|SUMO|TEAMFIGHT> &7- Tipo de arena que usa",
                "&6/kit rule <nombre> <NORMAL|SUMO|BOXING>",
                "&6/kit enabled <nombre> <true|false> | /kit delete <nombre>",
                "&8&m------------------------"};
        for (String s : l) p.sendMessage(Util.color(s));
    }
}
