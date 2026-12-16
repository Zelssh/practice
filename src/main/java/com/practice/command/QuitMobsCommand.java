package com.practice.command;

import com.practice.PracticePlugin;
import com.practice.util.Util;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

public class QuitMobsCommand implements CommandExecutor {

    private final PracticePlugin plugin;

    public QuitMobsCommand(PracticePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!sender.hasPermission("practice.admin")) {
            sender.sendMessage(Util.color("&cNo tenes permiso."));
            return true;
        }
        if (a.length < 1 || (!a[0].equalsIgnoreCase("on") && !a[0].equalsIgnoreCase("off"))) {
            sender.sendMessage(Util.color("&6/quitmobs on &7- Elimina todos los mobs y evita que aparezcan"));
            sender.sendMessage(Util.color("&6/quitmobs off &7- Los mobs vuelven a aparecer normalmente"));
            sender.sendMessage(Util.color("&7Estado actual: " + (plugin.getMobs().isNoMobs() ? "&csin mobs" : "&acon mobs")));
            return true;
        }
        if (a[0].equalsIgnoreCase("on")) {
            int n = plugin.getMobs().setNoMobs(true);
            sender.sendMessage(Util.color("&aSin mobs. Se eliminaron &f" + n + " &amobs y no apareceran mas."));
        } else {
            plugin.getMobs().setNoMobs(false);
            sender.sendMessage(Util.color("&aLos mobs vuelven a aparecer normalmente."));
        }
        return true;
    }
}
