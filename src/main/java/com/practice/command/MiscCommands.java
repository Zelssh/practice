package com.practice.command;

import com.practice.PracticePlugin;
import com.practice.kit.Kit;
import com.practice.match.Match;
import com.practice.profile.PlayerState;
import com.practice.profile.Profile;
import com.practice.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Map;

/** /practice, /queue, /leave, /spectate, /elo */
public class MiscCommands implements CommandExecutor {

    private final PracticePlugin plugin;

    public MiscCommands(PracticePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        String name = cmd.getName().toLowerCase();

        if (name.equals("practice")) {
            return practice(sender, a);
        }
        if (!(sender instanceof Player)) {
            sender.sendMessage("Solo jugadores.");
            return true;
        }
        Player p = (Player) sender;
        Profile pr = plugin.getProfiles().get(p);

        if (name.equals("queue")) {
            if (a.length < 2) {
                plugin.msg(p, "&cUso: /queue <unranked|ranked> <kit>");
                return true;
            }
            Kit k = plugin.getKits().get(a[1]);
            if (k == null) {
                plugin.msg(p, "&cKit no encontrado.");
                return true;
            }
            if (!k.isQueueable()) {
                plugin.msg(p, "&cEse kit es solo para TeamFights de party.");
                return true;
            }
            plugin.getQueues().join(p, k, a[0].equalsIgnoreCase("ranked"));
        } else if (name.equals("kiteditor")) {
            if (pr.getState() != PlayerState.EDITOR) {
                plugin.msg(p, "&cNo estas editando ningun kit. Usa el item &eEditar Kits &cdel lobby.");
                return true;
            }
            String sub = a.length > 0 ? a[0].toLowerCase() : "";
            if (sub.equals("save")) plugin.getKitEditor().save(p);
            else if (sub.equals("reset")) plugin.getKitEditor().reset(p);
            else if (sub.equals("exit")) plugin.getKitEditor().exit(p);
            else plugin.msg(p, "&cUso: &f/kiteditor <save|reset|exit>");
        } else if (name.equals("leave")) {
            if (pr.getState() == PlayerState.EDITOR) {
                plugin.getKitEditor().exit(p);
            } else if (pr.getState() == PlayerState.QUEUE) {
                plugin.getQueues().leave(p, true);
            } else if (pr.isGhost()) {
                plugin.getLobby().sendToLobby(p);
            } else if (pr.getState() == PlayerState.MATCH) {
                plugin.msg(p, "&cNo podes irte en medio de un match.");
            } else {
                plugin.msg(p, "&cNo estas en una cola ni espectando.");
            }
        } else if (name.equals("spectate")) {
            if (a.length < 1) {
                plugin.msg(p, "&cUso: /spectate <jugador>");
                return true;
            }
            if (pr.getState() != PlayerState.LOBBY || plugin.getParties().get(p) != null) {
                plugin.msg(p, "&cSolo podes espectar desde el lobby y sin party.");
                return true;
            }
            Player t = Bukkit.getPlayerExact(a[0]);
            Match m = t == null ? null : plugin.getProfiles().get(t).getMatch();
            if (m == null) {
                plugin.msg(p, "&cEse jugador no esta en un match.");
                return true;
            }
            m.addSpectator(p, t.getLocation());
            plugin.msg(p, "&aEspectando a &f" + t.getName() + "&a.");
        } else if (name.equals("elo")) {
            Profile target = pr;
            if (a.length >= 1) {
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null) {
                    plugin.msg(p, "&cJugador no encontrado.");
                    return true;
                }
                target = plugin.getProfiles().get(t);
            }
            p.sendMessage(Util.color("&8&m------------------------"));
            p.sendMessage(Util.color("&6ELO de &f" + target.getName() + " &7(W: " + target.getWins() + " / L: " + target.getLosses() + ")"));
            for (Kit k : plugin.getKits().all()) {
                if (!k.isRanked() || !k.isQueueable()) continue;
                p.sendMessage(Util.color(" " + k.getDisplay() + "&7: &f" + target.getElo(k.getName())));
            }
            p.sendMessage(Util.color("&8&m------------------------"));
        }
        return true;
    }

    private boolean practice(CommandSender sender, String[] a) {
        if (!sender.hasPermission("practice.admin")) {
            sender.sendMessage(Util.color("&cNo tenes permiso."));
            return true;
        }
        if (a.length == 0) {
            sender.sendMessage(Util.color("&6/practice reload &7| &6/practice setlobby"));
            return true;
        }
        if (a[0].equalsIgnoreCase("reload")) {
            plugin.reload();
            sender.sendMessage(Util.color("&aConfiguracion, kits, arenas y scoreboard recargados."));
        } else if (a[0].equalsIgnoreCase("setlobby")) {
            if (!(sender instanceof Player)) return true;
            Player p = (Player) sender;
            plugin.getConfig().set("lobby", Util.serialize(p.getLocation()));
            plugin.saveConfig();
            plugin.msg(p, "&aLobby guardado.");
        }
        return true;
    }
}
