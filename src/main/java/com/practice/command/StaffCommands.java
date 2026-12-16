package com.practice.command;

import com.practice.PracticePlugin;
import com.practice.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** /staff, /vanish, /freeze, /schat  (permiso staff.use; los OPs siempre pueden) */
public class StaffCommands implements CommandExecutor {

    private final PracticePlugin plugin;

    public StaffCommands(PracticePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!plugin.getStaff().isStaff(sender)) {
            sender.sendMessage(Util.color("&cNo tenes permiso (staff.use)."));
            return true;
        }
        String name = cmd.getName().toLowerCase();

        if (name.equals("freeze")) {
            if (a.length < 1) {
                sender.sendMessage(Util.color("&cUso: /freeze <jugador> &7(vuelve a usarlo para descongelar)"));
                return true;
            }
            Player t = Bukkit.getPlayerExact(a[0]);
            if (t == null) {
                sender.sendMessage(Util.color("&cJugador no encontrado."));
                return true;
            }
            plugin.getStaff().toggleFreeze(sender.getName(), t);
            return true;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage("Solo jugadores.");
            return true;
        }
        Player p = (Player) sender;

        if (name.equals("staff")) {
            plugin.getStaff().toggleStaffMode(p);
        } else if (name.equals("vanish")) {
            plugin.getStaff().toggleVanish(p);
        } else if (name.equals("schat")) {
            if (a.length == 0) {
                boolean on = plugin.getStaff().toggleStaffChat(p);
                p.sendMessage(Util.color(on
                        ? "&aStaff chat ACTIVADO: todo lo que escribas va solo al staff. Usa /schat para salir."
                        : "&cStaff chat DESACTIVADO."));
            } else {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < a.length; i++) sb.append(i > 0 ? " " : "").append(a[i]);
                plugin.getStaff().sendStaffChat(p.getName(), sb.toString());
            }
        }
        return true;
    }
}
