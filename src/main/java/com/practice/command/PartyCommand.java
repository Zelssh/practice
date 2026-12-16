package com.practice.command;

import com.practice.PracticePlugin;
import com.practice.arena.Arena;
import com.practice.kit.Kit;
import com.practice.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class PartyCommand implements CommandExecutor {

    private final PracticePlugin plugin;

    public PartyCommand(PracticePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("Solo jugadores.");
            return true;
        }
        Player p = (Player) sender;
        if (a.length == 0) {
            help(p);
            return true;
        }
        String sub = a[0].toLowerCase();
        if (sub.equals("create")) {
            plugin.getParties().create(p);
        } else if (sub.equals("invite") && a.length >= 2) {
            Player t = Bukkit.getPlayerExact(a[1]);
            if (t == null) plugin.msg(p, "&cJugador no encontrado.");
            else plugin.getParties().invite(p, t);
        } else if (sub.equals("accept") && a.length >= 2) {
            plugin.getParties().accept(p, a[1]);
        } else if (sub.equals("leave")) {
            plugin.getParties().leave(p);
        } else if (sub.equals("kick") && a.length >= 2) {
            plugin.getParties().kick(p, a[1]);
        } else if (sub.equals("disband")) {
            plugin.getParties().disband(p);
        } else if (sub.equals("info") || sub.equals("list")) {
            plugin.getParties().info(p);
        } else if (sub.equals("fight") && a.length >= 2) {
            Arena arena = plugin.getArenas().get(a[1]);
            if (arena == null) plugin.msg(p, "&cArena no encontrada.");
            else plugin.getParties().startTeamFight(p, arena);
        } else if (sub.equals("duel") && a.length >= 3) {
            Player t = Bukkit.getPlayerExact(a[1]);
            Kit k = plugin.getKits().get(a[2]);
            if (t == null) plugin.msg(p, "&cJugador no encontrado.");
            else if (k == null) plugin.msg(p, "&cKit no encontrado.");
            else plugin.getParties().duel(p, t, k);
        } else {
            help(p);
        }
        return true;
    }

    private void help(Player p) {
        String[] l = {
                "&8&m------------------------",
                "&d/party create &7- Crear party (la hotbar cambia a las opciones de party)",
                "&d/party invite <jugador> &7- Invitar",
                "&d/party accept <jugador> &7- Aceptar invitacion o reto",
                "&d/party leave &7- Salir (si sos lider, pasa a otro al azar)",
                "&d/party kick <jugador> &7- Echar (lider)",
                "&d/party disband &7- Disolver (lider)",
                "&d/party info &7- Ver miembros",
                "&d/party fight <arena> &7- TeamFight en esa arena (mitad contra mitad)",
                "&d/party duel <jugador> <kit> &7- Retar a otra party",
                "&7Con los items de la hotbar: 2v2, TeamFight, TeamFight Kits y Salir.",
                "&8&m------------------------"};
        for (String s : l) p.sendMessage(Util.color(s));
    }
}
