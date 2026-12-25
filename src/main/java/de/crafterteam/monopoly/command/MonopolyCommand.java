package de.crafterteam.monopoly.command;

import de.crafterteam.monopoly.Monopoly;
import de.crafterteam.monopoly.game.Arena;
import de.crafterteam.monopoly.game.Mode;
import de.crafterteam.monopoly.stats.Stats;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.command.CommandExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /monopoly – Beitreten, Statistiken und Admin-Befehle. */
public final class MonopolyCommand implements CommandExecutor, TabCompleter {

    private final Monopoly plugin;

    public MonopolyCommand(Monopoly plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender s, @NotNull Command cmd, @NotNull String label, String @NotNull [] args) {
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        Player p = s instanceof Player pl ? pl : null;
        boolean admin = s.hasPermission("monopoly.admin");
        switch (sub) {
            case "join" -> {
                if (p == null) return true;
                if (args.length > 1 && !args[1].matches("\\d+")) {
                    Arena a = plugin.arenas().byCode(args[1]);
                    if (a == null) {
                        Msg.send(s, "<bad>Keine private Runde mit dem Code <txt>" + Msg.esc(args[1]) + "<bad>.");
                        return true;
                    }
                    Arena cur = plugin.arenas().arena(p);
                    if (cur != null && cur != a) cur.leave(p, false);
                    if (!a.join(p, true)) Msg.send(s, "<bad>Die Runde ist voll oder läuft schon.");
                    return true;
                }
                Arena a = args.length > 1 ? arena(s, args[1]) : null;
                if (args.length > 1 && a == null) return true;
                plugin.arenas().join(p, a);
            }
            case "private", "privat" -> {
                if (p == null) return true;
                if (!p.hasPermission("monopoly.private")) return noPerm(s);
                Arena a = plugin.arenas().makePrivate(p);
                if (a == null) Msg.send(s, "<bad>Gerade ist kein Brett frei.");
                else Msg.send(s, "<ok>Private Runde auf Brett " + a.id() + "! Code: <acc><bold>" + a.privateCode()
                        + "</bold> <mut>– Freunde treten mit <txt>/mono join " + a.privateCode() + " <mut>bei. Du startest mit dem grünen Item.");
            }
            case "pause" -> {
                if (args.length > 1 && admin) {
                    Arena a = arena(s, args[1]);
                    if (a == null) return true;
                    if (a.game() == null) Msg.send(s, "<bad>Dort läuft keine Partie.");
                    else {
                        a.pause("Admin");
                        Msg.send(s, "<ok>Brett " + a.id() + " pausiert und gespeichert.");
                    }
                    return true;
                }
                if (p == null) return true;
                Arena a = plugin.arenas().arena(p);
                if (a == null || a.game() == null) Msg.send(s, "<mut>Du bist in keiner laufenden Partie.");
                else a.togglePause(p);
            }
            case "resume", "fortsetzen" -> {
                if (!admin) return noPerm(s);
                if (args.length < 2) return usage(s, "resume <Brett>");
                Arena a = arena(s, args[1]);
                if (a == null) return true;
                Msg.send(s, a.resumeNow(true) ? "<ok>Fortsetzung startet." : "<bad>Kein Spielstand oder niemand im Wartebereich.");
            }
            case "discard" -> {
                if (!admin) return noPerm(s);
                if (args.length < 2) return usage(s, "discard <Brett>");
                Arena a = arena(s, args[1]);
                if (a == null) return true;
                a.discardSave();
                Msg.send(s, "<ok>Spielstand von Brett " + a.id() + " gelöscht.");
            }
            case "spectate", "zuschauen" -> {
                if (p == null || args.length < 2) return true;
                Arena a = arena(s, args[1]);
                if (a == null) return true;
                Arena cur = plugin.arenas().arena(p);
                if (cur != null) cur.leave(p, false);
                a.spectate(p);
            }
            case "leave" -> {
                if (p == null) return true;
                Arena a = plugin.arenas().arena(p);
                if (a == null) {
                    Msg.send(s, "<mut>Du bist in keinem Spiel.");
                    return true;
                }
                a.leave(p, false);
                if (!plugin.bungee().toLobby(p)) plugin.arenas().afterRound(p);
            }
            case "profil", "profile" -> {
                if (p != null) de.crafterteam.monopoly.gui.ProfileMenus.profile(p);
            }
            case "shop" -> {
                if (p != null) de.crafterteam.monopoly.gui.ProfileMenus.shop(p, 0);
            }
            case "aufgaben", "quests" -> {
                if (p != null) de.crafterteam.monopoly.gui.ProfileMenus.quests(p);
            }
            case "erfolge", "titel" -> {
                if (p != null) {
                    if (sub.equals("titel")) de.crafterteam.monopoly.gui.ProfileMenus.titles(p);
                    else de.crafterteam.monopoly.gui.ProfileMenus.achievements(p);
                }
            }
            case "list" -> {
                Msg.send(s, "<acc><bold>Bretter");
                for (Arena a : plugin.arenas().all())
                    s.sendMessage(Msg.mm("<dim> • <txt>Brett " + a.id() + " <dim>| " + a.state().label + " <dim>| <txt>" + a.playerCount() + "<dim>/" + a.maxPlayers()
                            + (a.game() != null ? " <dim>| " + a.game().mode().display() + " <mut>Runde " + a.game().round() : "")));
            }
            case "stats" -> {
                String name = args.length > 1 ? args[1] : p != null ? p.getName() : null;
                if (name == null) return true;
                plugin.stats().get(name, e -> {
                    if (e == null) {
                        Msg.send(s, "<mut>Keine Statistiken für <txt>" + Msg.esc(name) + "<mut>.");
                        return;
                    }
                    Msg.send(s, "<acc><bold>Statistiken von " + Msg.esc(e.name()));
                    for (Stats.Stat st : Stats.Stat.values()) {
                        long v = e.get(st);
                        boolean money = st == Stats.Stat.RENT_PAID || st == Stats.Stat.RENT_EARNED || st == Stats.Stat.BEST_WORTH;
                        s.sendMessage(Msg.mm("<dim> • <mut>" + st.label + ": <txt>" + (money ? Msg.money(v) : v)));
                    }
                });
            }
            case "top" -> {
                Stats.Stat st = args.length > 1 ? Stats.Stat.parse(args[1]) : Stats.Stat.WINS;
                if (st == null) {
                    Msg.send(s, "<bad>Unbekannte Statistik.");
                    return true;
                }
                plugin.stats().top(st, 10, list -> {
                    Msg.send(s, "<acc><bold>Top 10 – " + st.label);
                    int i = 1;
                    for (Map.Entry<String, Long> e : list)
                        s.sendMessage(Msg.mm("<acc>#" + i++ + " <txt>" + Msg.esc(e.getKey()) + " <dim>– <mut>" + e.getValue()));
                    if (list.isEmpty()) s.sendMessage(Msg.mm("<dim>  noch leer"));
                });
            }
            case "rang", "rank", "elo" -> {
                if (p == null) return true;
                String season = de.crafterteam.monopoly.util.Season.ranked(plugin);
                plugin.ranked().get(p.getUniqueId(), r -> {
                    int elo = r == null ? de.crafterteam.monopoly.stats.Ranked.START : r.elo();
                    var t = de.crafterteam.monopoly.stats.Ranked.tier(elo);
                    Msg.send(s, "<acc><bold>Ranked " + season + "</bold> <mut>· " + t.display() + " <txt>" + elo
                            + (r == null ? " <dim>(noch keine Partie)" : " <mut>· " + r.games() + " Partien, " + r.wins() + " Siege"));
                    var tiers = de.crafterteam.monopoly.stats.Ranked.TIERS;
                    int i = tiers.indexOf(t);
                    if (i + 1 < tiers.size()) Msg.send(s, "<mut>Nächste Stufe: " + tiers.get(i + 1).display() + " <mut>ab <txt>" + tiers.get(i + 1).min());
                    Msg.send(s, "<dim>Zählt: öffentliche Partien ohne Bots. Saisonende = Coins je nach Stufe.");
                });
            }
            case "rangliste", "ranked" -> plugin.ranked().top(10, list -> {
                Msg.send(s, "<acc><bold>Ranked " + de.crafterteam.monopoly.util.Season.ranked(plugin) + " – Top 10");
                int i = 1;
                for (var r : list)
                    s.sendMessage(Msg.mm("<acc>#" + i++ + " <txt>" + Msg.esc(r.name()) + " <dim>– " + de.crafterteam.monopoly.stats.Ranked.tier(r.elo()).display() + " <txt>" + r.elo()));
                if (list.isEmpty()) s.sendMessage(Msg.mm("<dim>  noch leer"));
            });
            case "start" -> {
                if (!admin && !s.hasPermission("monopoly.vipstart")) return noPerm(s);
                Arena a = args.length > 1 ? arena(s, args[1]) : p != null ? plugin.arenas().arena(p) : null;
                if (a == null) {
                    Msg.send(s, "<bad>Kein Brett gefunden.");
                    return true;
                }
                if (a.quickStart()) Msg.send(s, "<ok>Brett " + a.id() + " startet in 10 Sekunden.");
                else Msg.send(s, "<bad>Zu wenige Spieler oder schon gestartet.");
            }
            case "stop" -> {
                if (!admin) return noPerm(s);
                if (args.length < 2) return usage(s, "stop <Brett>");
                Arena a = arena(s, args[1]);
                if (a == null) return true;
                a.stop();
                Msg.send(s, "<ok>Brett " + a.id() + " zurückgesetzt.");
            }
            case "mode" -> {
                if (!admin) return noPerm(s);
                if (args.length < 3) return usage(s, "mode <Brett> <KLASSISCH|SPEED|TEAMS|CHAOS|VOTE>");
                Arena a = arena(s, args[1]);
                if (a == null) return true;
                Mode m = Mode.parse(args[2]);
                plugin.getConfig().set("fixed-modes." + a.id(), m == null ? null : m.name());
                plugin.saveConfig();
                Msg.send(s, "<ok>Brett " + a.id() + ": " + (m == null ? "<txt>Abstimmung" : m.display()));
                for (Player op : a.online()) if (a.game() == null) de.crafterteam.monopoly.gui.Hotbar.waiting(op, a);
            }
            case "bots" -> {
                if (!admin) return noPerm(s);
                if (args.length < 3) return usage(s, "bots <Brett> <an [Teilnehmer]|aus|auto>");
                Arena a = arena(s, args[1]);
                if (a == null) return true;
                switch (args[2].toLowerCase(Locale.ROOT)) {
                    case "an", "on" -> {
                        int n = plugin.getConfig().getInt("bots.fill-to", 4);
                        if (args.length > 3) try {
                            n = Integer.parseInt(args[3]);
                        } catch (NumberFormatException ignored) {
                        }
                        n = Math.max(2, Math.min(a.maxPlayers(), n));
                        a.adminBots(n);
                        Msg.send(s, "<ok>Brett " + a.id() + ": Bots an – wird auf " + n + " Teilnehmer aufgefüllt (ab 1 Spieler).");
                    }
                    case "aus", "off" -> {
                        a.adminBots(0);
                        Msg.send(s, "<ok>Brett " + a.id() + ": Bots aus (auch kein Solo/Abstimmung).");
                    }
                    default -> {
                        a.adminBots(null);
                        Msg.send(s, "<ok>Brett " + a.id() + ": Bots automatisch (Solo oder Abstimmung).");
                    }
                }
            }
            case "rebuild" -> {
                if (!admin) return noPerm(s);
                plugin.arenas().rebuild();
                Msg.send(s, "<ok>Alle Bretter neu gebaut.");
            }
            case "reload" -> {
                if (!admin) return noPerm(s);
                plugin.reload();
                Msg.send(s, "<ok>Config neu geladen. <mut>(Anzahl Bretter/Welt erst nach Neustart)");
            }
            case "tp" -> {
                if (!admin || p == null) return noPerm(s);
                Arena a = args.length > 1 ? arena(s, args[1]) : plugin.arenas().get(1);
                if (a != null) p.teleport(a.view().spawn());
            }
            case "info" -> {
                if (!admin) return noPerm(s);
                Msg.send(s, "<acc><bold>Monopoly " + plugin.getPluginMeta().getVersion());
                s.sendMessage(Msg.mm("<dim> • <mut>BungeeSystem: " + (plugin.bungee().proxyDetected() ? "<ok>verbunden" : "<dim>nicht erkannt")));
                s.sendMessage(Msg.mm("<dim> • <mut>LobbySystem: " + (plugin.lobby().active() ? "<ok>aktiv" : "<dim>aus")));
                s.sendMessage(Msg.mm("<dim> • <mut>MySQL: " + (plugin.db().enabled() ? "<ok>an" : "<dim>aus (stats.yml)")));
                s.sendMessage(Msg.mm("<dim> • <mut>Coins: <txt>" + plugin.coins().mode()));
                s.sendMessage(Msg.mm("<dim> • <mut>Servername: <txt>" + plugin.db().serverName()));
            }
            default -> {
                Msg.send(s, "<acc><bold>Monopoly</bold> <mut>– Befehle");
                help(s, "join [Brett|Code]", "Einem Brett / einer privaten Runde beitreten");
                help(s, "private", "Private Runde mit Code erstellen");
                help(s, "pause", "Pause abstimmen (Spielstand wird gespeichert)");
                help(s, "leave", "Spiel verlassen");
                help(s, "spectate <Brett>", "Zuschauen");
                help(s, "list", "Alle Bretter");
                help(s, "stats [Spieler]", "Statistiken");
                help(s, "top [Statistik]", "Bestenliste");
                help(s, "rang", "Deine Ranked-Stufe dieser Saison");
                help(s, "rangliste", "Ranked-Top-10 der Saison");
                help(s, "profil", "Erfolge, Titel, Aufgaben, Shop");
                help(s, "shop", "Coin-Shop");
                help(s, "aufgaben", "Wochenaufgaben");
                if (s.hasPermission("monopoly.vipstart")) help(s, "start [Brett]", "Countdown auf 10 s");
                if (admin) {
                    help(s, "stop <Brett>", "Partie abbrechen");
                    help(s, "mode <Brett> <Modus|VOTE>", "Festen Modus setzen");
                    help(s, "bots <Brett> <an [n]|aus|auto>", "Bots für ein Brett steuern");
                    help(s, "pause <Brett>", "Partie sofort pausieren & speichern");
                    help(s, "resume <Brett>", "Pausierte Partie sofort fortsetzen");
                    help(s, "discard <Brett>", "Gespeicherten Spielstand löschen");
                    help(s, "rebuild", "Bretter neu bauen");
                    help(s, "reload", "Config neu laden");
                    help(s, "tp [Brett]", "Zum Brett teleportieren");
                    help(s, "info", "Status der Anbindungen");
                }
            }
        }
        return true;
    }

    private void help(CommandSender s, String c, String d) {
        s.sendMessage(Msg.mm("<dim> • <acc>/mono " + c + " <dim>– <mut>" + d));
    }

    private boolean noPerm(CommandSender s) {
        Msg.send(s, "<bad>Dazu fehlt dir die Berechtigung.");
        return true;
    }

    private boolean usage(CommandSender s, String u) {
        Msg.send(s, "<mut>Benutzung: <txt>/mono " + u);
        return true;
    }

    private Arena arena(CommandSender s, String id) {
        try {
            Arena a = plugin.arenas().get(Integer.parseInt(id));
            if (a == null) Msg.send(s, "<bad>Brett " + Msg.esc(id) + " gibt es nicht.");
            return a;
        } catch (NumberFormatException e) {
            Msg.send(s, "<bad>Brett-Nummer erwartet.");
            return null;
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender s, @NotNull Command cmd, @NotNull String label, String @NotNull [] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("join", "leave", "spectate", "list", "stats", "top", "profil", "shop", "aufgaben", "erfolge", "titel", "private", "pause", "rang", "rangliste"));
            if (s.hasPermission("monopoly.vipstart")) subs.add("start");
            if (s.hasPermission("monopoly.admin")) subs.addAll(List.of("stop", "mode", "bots", "resume", "discard", "rebuild", "reload", "tp", "info"));
            for (String x : subs) if (x.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(x);
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("top")) for (Stats.Stat st : Stats.Stat.values()) out.add(st.column);
            else if (List.of("join", "spectate", "start", "stop", "mode", "bots", "tp", "pause", "resume", "discard").contains(sub))
                for (Arena a : plugin.arenas().all()) out.add(String.valueOf(a.id()));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("bots")) {
            out.addAll(List.of("an", "aus", "auto"));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("mode")) {
            for (Mode m : Mode.values()) out.add(m.name());
            out.add("VOTE");
        }
        return out;
    }
}
