package com.practice.command;

import com.practice.PracticePlugin;
import com.practice.arena.Arena;
import com.practice.arena.ArenaType;
import com.practice.util.Util;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class ArenaCommand implements CommandExecutor {

    private final PracticePlugin plugin;

    public ArenaCommand(PracticePlugin plugin) {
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
            for (Arena ar : plugin.getArenas().all()) {
                p.sendMessage(Util.color(" &f" + ar.getName() + " &8[&b" + ar.getType().name() + "&8] "
                        + (ar.isReady() ? "&alista" : "&cincompleta") + (ar.isInUse() ? " &e(en uso)" : "")));
            }
            return true;
        }
        if (a.length < 2) {
            help(p);
            return true;
        }
        String name = a[1];

        // /arena create <nombre> [set <NORMAL|UHC|CITADEL|SUMO|TEAMFIGHT>]
        if (sub.equals("create")) {
            ArenaType type = ArenaType.NORMAL;
            if (a.length >= 3) {
                if (!a[2].equalsIgnoreCase("set") || a.length < 4) {
                    plugin.msg(p, "&cUso: &f/arena create <nombre> set <NORMAL|UHC|CITADEL|SUMO|TEAMFIGHT>");
                    return true;
                }
                type = ArenaType.parse(a[3]);
                if (type == null) {
                    plugin.msg(p, "&cTipo invalido. Tipos: &fNORMAL, UHC, CITADEL, SUMO, TEAMFIGHT");
                    return true;
                }
            }
            if (plugin.getArenas().get(name) != null) {
                plugin.msg(p, "&cYa existe. Para cambiar el tipo usa &f/arena settype " + name + " <tipo>");
                return true;
            }
            plugin.getArenas().create(name, type);
            plugin.msg(p, "&aArena &f" + name + " &acreada como &b" + type.name() + "&a. " + describe(type));
            plugin.msg(p, "&7Ahora usa &f/arena setspawn1 " + name + " &7y &f/arena setspawn2 " + name);
            return true;
        }

        Arena ar = plugin.getArenas().get(name);
        if (ar == null) {
            plugin.msg(p, "&cArena no encontrada.");
            return true;
        }
        if (sub.equals("settype") && a.length >= 3) {
            ArenaType type = ArenaType.parse(a[2]);
            if (type == null) {
                plugin.msg(p, "&cTipo invalido. Tipos: &fNORMAL, UHC, CITADEL, SUMO, TEAMFIGHT");
            } else if (ar.isInUse()) {
                plugin.msg(p, "&cLa arena esta en uso ahora mismo.");
            } else {
                ar.setType(type);
                plugin.getArenas().save();
                plugin.msg(p, "&aTipo cambiado a &b" + type.name() + "&a. " + describe(type));
            }
        } else if (sub.equals("setspawn1")) {
            ar.setSpawn1(p.getLocation());
            plugin.getArenas().save();
            plugin.msg(p, "&aSpawn 1 guardado.");
        } else if (sub.equals("setspawn2")) {
            ar.setSpawn2(p.getLocation());
            plugin.getArenas().save();
            plugin.msg(p, "&aSpawn 2 guardado.");
        } else if (sub.equals("tp")) {
            if (ar.getSpawn1() != null) p.teleport(ar.getSpawn1());
        } else if (sub.equals("delete")) {
            plugin.getArenas().delete(name);
            plugin.msg(p, "&cArena eliminada.");
        } else {
            help(p);
        }
        return true;
    }

    private String describe(ArenaType t) {
        switch (t) {
            case UHC: return "Se puede construir y el mapa se reinicia al terminar cada match.";
            case CITADEL: return "Sin ender pearls (se quitan de los inventarios).";
            case SUMO: return "Plataforma de sumo (se pierde al caer al agua/vacio).";
            case TEAMFIGHT: return "Mapa para TeamFights de party (HCF).";
            default: return "Arena normal.";
        }
    }

    private void help(Player p) {
        String[] l = {
                "&8&m------------------------",
                "&6/arena create <nombre> &7- Arena NORMAL",
                "&6/arena create <nombre> set NORMAL &7- Arena normal",
                "&6/arena create <nombre> set UHC &7- Se construye y se reinicia al terminar",
                "&6/arena create <nombre> set CITADEL &7- HCF Citadel, sin perlas",
                "&6/arena create <nombre> set SUMO &7- Plataforma de Sumo",
                "&6/arena create <nombre> set TEAMFIGHT &7- Mapa para TeamFights HCF de party",
                "&6/arena settype <nombre> <tipo> &7- Cambia el tipo",
                "&6/arena setspawn1 <nombre> &7- Spawn del equipo 1 (donde estas parado)",
                "&6/arena setspawn2 <nombre> &7- Spawn del equipo 2",
                "&6/arena tp <nombre> | /arena delete <nombre> | /arena list",
                "&7Cada arena aloja un match a la vez: crea varias de cada tipo.",
                "&8&m------------------------"};
        for (String s : l) p.sendMessage(Util.color(s));
    }
}
