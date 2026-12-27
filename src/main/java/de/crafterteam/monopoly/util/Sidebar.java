package de.crafterteam.monopoly.util;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Seitenleiste pro Spieler (MiniMessage-Zeilen, ohne Zahlen rechts). */
public final class Sidebar {

    private static final Map<UUID, Scoreboard> boards = new HashMap<>();
    private static final Map<UUID, String[]> last = new HashMap<>();
    private static final int MAX = 15;

    private Sidebar() {
    }

    private static Scoreboard of(Player p) {
        Scoreboard sb = boards.get(p.getUniqueId());
        if (sb == null) {
            sb = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective o = sb.registerNewObjective("mono", Criteria.DUMMY, Msg.mm(Msg.LOGO));
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            o.numberFormat(NumberFormat.blank());
            boards.put(p.getUniqueId(), sb);
            last.remove(p.getUniqueId());
        }
        if (p.getScoreboard() != sb) p.setScoreboard(sb);
        return sb;
    }

    public static void show(Player p, List<String> lines) {
        Scoreboard sb = of(p);
        Objective o = sb.getObjective("mono");
        if (o == null) return;
        int n = Math.min(MAX, lines.size());
        String[] prev = last.get(p.getUniqueId());
        boolean sameSize = prev != null && prev.length == n;
        String[] now = new String[n];
        for (int i = 0; i < MAX; i++) {
            String key = "§" + Integer.toHexString(i % 16) + "§r";
            if (i < n) {
                now[i] = lines.get(i);
                if (sameSize && now[i].equals(prev[i])) continue;
                Score s = o.getScore(key);
                s.setScore(n - i);
                s.customName(Msg.mm(now[i]));
            } else if (!sameSize && sb.getEntries().contains(key)) sb.resetScores(key);
        }
        last.put(p.getUniqueId(), now);
    }

    public static void remove(Player p) {
        boards.remove(p.getUniqueId());
        last.remove(p.getUniqueId());
        p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }
}
