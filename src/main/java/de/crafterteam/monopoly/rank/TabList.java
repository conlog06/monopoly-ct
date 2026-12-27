package de.crafterteam.monopoly.rank;

import de.crafterteam.monopoly.Monopoly;
import de.crafterteam.monopoly.game.Account;
import de.crafterteam.monopoly.game.Arena;
import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Tab-Liste & Nametags im Netzwerk-Look:
 * <ul>
 *   <li>Header/Footer je Situation (Wartebereich, Partie, Zuschauer) mit Platzhaltern</li>
 *   <li>Tab-Name: Spielerfarbe ● + Rang-Prefix + Name in Rangfarbe + Clantag + Geld; Bankrotte grau durchgestrichen</li>
 *   <li>Sortierung: in der Partie nach Vermögen (Zuschauer unten), sonst nach Rang</li>
 *   <li>Nametags über dem Kopf mit Rang-Prefix und Clantag</li>
 * </ul>
 */
public final class TabList implements Listener {

    private final Monopoly plugin;
    private final Map<Scoreboard, Map<String, String>> assigned = new WeakHashMap<>();
    private final Map<UUID, String> lastHeader = new HashMap<>();
    private final Map<UUID, Integer> lastOrder = new HashMap<>();

    public TabList(Monopoly plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 40L, 20L);
    }

    private boolean enabled() {
        // auf einem gemeinsamen Server mit dem Turnier-Plugin gehört die Tab-Liste nicht Monopoly
        return plugin.getConfig().getBoolean("tablist.enabled", true) && !de.crafterteam.monopoly.util.TurnierHook.shared();
    }

    /** Platzierung nach Vermögen je Partie – einmal pro Durchlauf statt pro Spieler */
    private final Map<Game, List<Account>> ranking = new HashMap<>();

    public void updateAll() {
        if (!enabled()) return;
        ranking.clear();
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        for (Player p : online) tabName(p);
        for (Player viewer : online) {
            teams(viewer, online);
            header(viewer, online.size());
        }
    }

    /** Einzelnen Spieler sofort neu (Join, Clantag) */
    public void update(Player p) {
        if (!enabled()) return;
        plugin.ranks().refresh(p);
        updateAll();
    }

    // ── Tab-Name & Sortierung ────────────────────────────────────

    private void tabName(Player p) {
        Rank rank = plugin.ranks().rank(p);
        Arena a = plugin.arenas().arena(p);
        Game g = a == null ? null : a.game();
        GamePlayer gp = g == null ? null : g.player(p.getUniqueId());
        Component marker = Component.empty(), money = Component.empty();
        NamedTextColor nameColor = rank.color();
        boolean strike = false;
        int group = 0;
        if (g != null) {
            if (gp == null) {
                marker = Msg.mm("<dim>👁 ");
                nameColor = NamedTextColor.DARK_GRAY;
            } else if (gp.account.bankrupt) {
                marker = Msg.mm("<bad>✖ ");
                nameColor = NamedTextColor.DARK_GRAY;
                strike = true;
                group = 1000;
            } else {
                marker = Msg.mm(gp.account.color.tag() + "● ");
                money = Msg.mm(" <dim>| <acc>" + Msg.money(gp.account.money));
                if (g.current() != null && g.current().account == gp.account) money = money.append(Msg.mm(" <ok>◀"));
                // Platz nach Vermögen → oben
                List<Account> sorted = ranking.computeIfAbsent(g, gg -> {
                    List<Account> l = new ArrayList<>();
                    for (Account acc : gg.accounts()) if (!acc.bankrupt) l.add(acc);
                    l.sort(Comparator.comparingLong(gg::worth).reversed());
                    return l;
                });
                group = 9000 - sorted.indexOf(gp.account) * 1000;
            }
        }
        Component name = Component.text(p.getName(), nameColor);
        if (strike) name = name.decorate(TextDecoration.STRIKETHROUGH);
        Component full = marker.append(rank.prefixComponent()).append(name).append(plugin.ranks().suffix(p)).append(plugin.progress().title(p)).append(money);
        if (!full.equals(p.playerListName())) p.playerListName(full);
        int order = group + (999 - Math.max(0, Math.min(999, rank.priority())));
        Integer before = lastOrder.put(p.getUniqueId(), order);
        if (before == null || before != order) p.setPlayerListOrder(order);
    }

    // ── Nametags (Teams) ─────────────────────────────────────────

    private void teams(Player viewer, List<Player> online) {
        Scoreboard sb = viewer.getScoreboard();
        Map<String, String> done = assigned.computeIfAbsent(sb, k -> new HashMap<>());
        for (Player target : online) {
            Rank rank = plugin.ranks().rank(target);
            Component prefix = rank.prefixComponent(), suffix = plugin.ranks().suffix(target);
            String key = Objects.hash(rank.prefix(), rank.color(), suffix) + "";
            String teamName = "mp" + String.format("%03d", Math.max(0, Math.min(999, rank.priority()))) + Integer.toHexString(key.hashCode());
            if (teamName.equals(done.get(target.getName())) && sb.getTeam(teamName) != null) continue;
            Team team = sb.getTeam(teamName);
            if (team == null) {
                team = sb.registerNewTeam(teamName);
                team.prefix(prefix);
                team.suffix(suffix);
                team.color(rank.color());
                team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
                team.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
            }
            Team current = sb.getEntryTeam(target.getName());
            if (current != null && !current.equals(team)) {
                if (!current.getName().startsWith("mp")) continue;
                current.removeEntry(target.getName());
                if (current.getEntries().isEmpty()) current.unregister();
            }
            team.addEntry(target.getName());
            done.put(target.getName(), teamName);
        }
    }

    // ── Header / Footer ──────────────────────────────────────────

    private void header(Player p, int online) {
        Arena a = plugin.arenas().arena(p);
        Game g = a == null ? null : a.game();
        String situation = a == null ? "lobby" : g == null ? "waiting" : g.player(p.getUniqueId()) == null ? "spectator" : "ingame";
        String header = plugin.getConfig().getString("tablist.header", "\n<logo>\n<dim>CrafterTeam-Netzwerk\n");
        String footer = plugin.getConfig().getString("tablist.footer-" + situation, "");
        Map<String, String> ph = placeholders(p, a, g, online);
        header = apply(header, ph);
        footer = apply(footer, ph);
        String both = header + "\u0000" + footer;
        if (both.equals(lastHeader.get(p.getUniqueId()))) return;
        lastHeader.put(p.getUniqueId(), both);
        p.sendPlayerListHeaderAndFooter(Msg.mm(header), Msg.mm(footer));
    }

    private Map<String, String> placeholders(Player p, Arena a, Game g, int online) {
        Map<String, String> m = new HashMap<>();
        m.put("online", String.valueOf(online));
        m.put("max", String.valueOf(Bukkit.getMaxPlayers()));
        m.put("server", Msg.esc(plugin.db().serverName()));
        m.put("rank", Msg.esc(plugin.ranks().rank(p).name()));
        m.put("ping", String.valueOf(p.getPing()));
        m.put("arena", a == null ? "–" : String.valueOf(a.id()));
        m.put("state", a == null ? "–" : a.state().label);
        m.put("players", a == null ? "0" : String.valueOf(a.playerCount()));
        m.put("max_arena", a == null ? "0" : String.valueOf(a.maxPlayers()));
        m.put("mode", g != null ? g.mode().display() : a != null && a.fixedMode() != null ? a.fixedMode().display() : "<mut>Abstimmung");
        m.put("round", g == null ? "–" : String.valueOf(g.round()));
        GamePlayer cur = g == null ? null : g.current();
        m.put("turn", cur == null ? "<dim>–" : cur.display());
        GamePlayer gp = g == null ? null : g.player(p.getUniqueId());
        m.put("money", gp == null ? "–" : Msg.money(gp.account.money));
        m.put("worth", gp == null ? "–" : Msg.money(g.worth(gp.account)));
        return m;
    }

    private static String apply(String s, Map<String, String> ph) {
        if (s == null) return "";
        for (var e : ph.entrySet()) s = s.replace("{" + e.getKey() + "}", e.getValue());
        return s.replace("\\n", "\n");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        lastHeader.remove(p.getUniqueId());
        lastOrder.remove(p.getUniqueId());
        plugin.ranks().forget(p.getUniqueId());
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Team t = main.getEntryTeam(p.getName());
        if (t != null && t.getName().startsWith("mp")) {
            t.removeEntry(p.getName());
            if (t.getEntries().isEmpty()) t.unregister();
        }
        for (Map<String, String> m : assigned.values()) m.remove(p.getName());
    }
}
