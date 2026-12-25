package de.crafterteam.monopoly.stats;

import de.crafterteam.monopoly.Monopoly;
import de.crafterteam.monopoly.util.Msg;
import de.crafterteam.monopoly.util.Season;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Ranked: ELO je Saison (Quartal) – öffentliche Partien ohne Bots. Tabelle mono_rating (MySQL) oder ranked.yml.
 * Am Anfang einer neuen Saison gibt es Coins je nach erreichter Stufe der letzten Saison.
 */
public final class Ranked {

    public record Tier(String name, String color, int min) {
        public String display() {
            return color + name;
        }
    }

    public record Rating(String name, int elo, int games, int wins) {
    }

    public static final int START = 1000;
    public static final List<Tier> TIERS = List.of(
            new Tier("Bronze", "<#CD7F32>", 0),
            new Tier("Silber", "<#CBD5E1>", 1100),
            new Tier("Gold", "<#FACC15>", 1200),
            new Tier("Platin", "<#5EEAD4>", 1300),
            new Tier("Diamant", "<#60A5FA>", 1400),
            new Tier("Monopol-König", "<#F472B6>", 1500));

    public static Tier tier(int elo) {
        Tier t = TIERS.get(0);
        for (Tier x : TIERS) if (elo >= x.min()) t = x;
        return t;
    }

    private final Monopoly plugin;
    private final File file;
    private YamlConfiguration local;

    public Ranked(Monopoly plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "ranked.yml");
    }

    public boolean enabled() {
        return plugin.getConfig().getBoolean("ranked.enabled", true);
    }

    public void start() {
        local = YamlConfiguration.loadConfiguration(file);
        plugin.db().run(con -> {
            try (var st = con.createStatement()) {
                st.executeUpdate("create table if not exists mono_rating (uuid varchar(36) not null, season varchar(16) not null, name varchar(16) not null, "
                        + "elo int not null default " + START + ", games int not null default 0, wins int not null default 0, "
                        + "claimed tinyint not null default 0, primary key (uuid, season))");
            }
        });
    }

    private void saveLocal() {
        try {
            local.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("ranked.yml konnte nicht gespeichert werden: " + e.getMessage());
        }
    }

    // ── Ergebnis einer Partie ────────────────────────────────────

    /** @param places Platzierung je Spieler (1 = Sieger, gleiche Zahl = gleicher Platz, z. B. Team) */
    public void gameOver(Map<UUID, String> names, Map<UUID, Integer> places) {
        if (!enabled() || places.size() < 2) return;
        String season = Season.ranked(plugin);
        if (plugin.db().enabled()) {
            plugin.db().run(con -> {
                Map<UUID, Integer> elo = new HashMap<>();
                for (UUID id : places.keySet()) {
                    try (PreparedStatement ps = con.prepareStatement("select elo from mono_rating where uuid = ? and season = ?")) {
                        ps.setString(1, id.toString());
                        ps.setString(2, season);
                        try (ResultSet rs = ps.executeQuery()) {
                            elo.put(id, rs.next() ? rs.getInt(1) : START);
                        }
                    }
                }
                Map<UUID, Integer> delta = compute(elo, places);
                for (UUID id : places.keySet()) {
                    try (PreparedStatement ps = con.prepareStatement("insert into mono_rating (uuid, season, name, elo, games, wins) values (?, ?, ?, ?, 1, ?) "
                            + "on duplicate key update name = values(name), elo = elo + ?, games = games + 1, wins = wins + values(wins)")) {
                        ps.setString(1, id.toString());
                        ps.setString(2, season);
                        ps.setString(3, names.getOrDefault(id, "?"));
                        ps.setInt(4, START + delta.get(id));
                        ps.setInt(5, places.get(id) == 1 ? 1 : 0);
                        ps.setInt(6, delta.get(id));
                        ps.executeUpdate();
                    }
                }
                Bukkit.getScheduler().runTask(plugin, () -> announce(elo, delta));
            });
            return;
        }
        Map<UUID, Integer> elo = new HashMap<>();
        for (UUID id : places.keySet()) elo.put(id, local.getInt(key(season, id) + "elo", START));
        Map<UUID, Integer> delta = compute(elo, places);
        for (UUID id : places.keySet()) {
            String k = key(season, id);
            local.set(k + "name", names.getOrDefault(id, "?"));
            local.set(k + "elo", elo.get(id) + delta.get(id));
            local.set(k + "games", local.getInt(k + "games", 0) + 1);
            local.set(k + "wins", local.getInt(k + "wins", 0) + (places.get(id) == 1 ? 1 : 0));
        }
        saveLocal();
        announce(elo, delta);
    }

    private static String key(String season, UUID id) {
        return "seasons." + season + "." + id + ".";
    }

    /** Mehrspieler-ELO: jeder gegen jeden, K = 32 / (Spieler − 1) */
    static Map<UUID, Integer> compute(Map<UUID, Integer> elo, Map<UUID, Integer> places) {
        List<UUID> ids = new ArrayList<>(places.keySet());
        double k = 32.0 / Math.max(1, ids.size() - 1);
        Map<UUID, Double> d = new HashMap<>();
        for (UUID id : ids) d.put(id, 0.0);
        for (int i = 0; i < ids.size(); i++)
            for (int j = i + 1; j < ids.size(); j++) {
                UUID a = ids.get(i), b = ids.get(j);
                double ea = 1 / (1 + Math.pow(10, (elo.get(b) - elo.get(a)) / 400.0));
                int pa = places.get(a), pb = places.get(b);
                double sa = pa < pb ? 1 : pa > pb ? 0 : 0.5;
                d.put(a, d.get(a) + k * (sa - ea));
                d.put(b, d.get(b) - k * (sa - ea));
            }
        Map<UUID, Integer> r = new HashMap<>();
        for (UUID id : ids) r.put(id, (int) Math.round(d.get(id)));
        return r;
    }

    private void announce(Map<UUID, Integer> before, Map<UUID, Integer> delta) {
        for (Map.Entry<UUID, Integer> e : delta.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) continue;
            int old = before.get(e.getKey()), now = old + e.getValue();
            Tier t = tier(now);
            String sign = e.getValue() >= 0 ? "<ok>+" : "<bad>";
            Msg.send(p, "<acc><bold>Ranked</bold> <mut>· " + t.display() + " <txt>" + now + " <mut>(" + sign + e.getValue() + "<mut>)");
            if (tier(old) != t) {
                boolean up = now > old;
                Msg.title(p, up ? "<ok><bold>Aufstieg!" : "<bad>Abstieg", t.display(), 60);
                p.playSound(p.getLocation(), up ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1f);
            }
        }
    }

    // ── Abfragen ─────────────────────────────────────────────────

    public void get(UUID id, Consumer<Rating> done) {
        String season = Season.ranked(plugin);
        if (plugin.db().enabled()) {
            plugin.db().run(con -> {
                Rating r = null;
                try (PreparedStatement ps = con.prepareStatement("select name, elo, games, wins from mono_rating where uuid = ? and season = ?")) {
                    ps.setString(1, id.toString());
                    ps.setString(2, season);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) r = new Rating(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4));
                    }
                }
                Rating res = r;
                Bukkit.getScheduler().runTask(plugin, () -> done.accept(res));
            }, () -> Bukkit.getScheduler().runTask(plugin, () -> done.accept(null)));
            return;
        }
        String k = key(season, id);
        done.accept(local.contains(k + "elo")
                ? new Rating(local.getString(k + "name", "?"), local.getInt(k + "elo"), local.getInt(k + "games"), local.getInt(k + "wins")) : null);
    }

    public void top(int limit, Consumer<List<Rating>> done) {
        String season = Season.ranked(plugin);
        if (plugin.db().enabled()) {
            plugin.db().run(con -> {
                List<Rating> l = new ArrayList<>();
                try (PreparedStatement ps = con.prepareStatement("select name, elo, games, wins from mono_rating where season = ? order by elo desc, wins desc limit ?")) {
                    ps.setString(1, season);
                    ps.setInt(2, limit);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) l.add(new Rating(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4)));
                    }
                }
                Bukkit.getScheduler().runTask(plugin, () -> done.accept(l));
            }, () -> Bukkit.getScheduler().runTask(plugin, () -> done.accept(List.of())));
            return;
        }
        List<Rating> l = new ArrayList<>();
        var sec = local.getConfigurationSection("seasons." + season);
        if (sec != null) for (String u : sec.getKeys(false)) {
            var c = sec.getConfigurationSection(u);
            if (c != null) l.add(new Rating(c.getString("name", "?"), c.getInt("elo"), c.getInt("games"), c.getInt("wins")));
        }
        l.sort((a, b) -> Integer.compare(b.elo(), a.elo()));
        done.accept(l.size() > limit ? l.subList(0, limit) : l);
    }

    // ── Saison-Belohnung ─────────────────────────────────────────

    /** Beim Join: Coins für die letzte Saison (einmalig, ab ranked.min-games Partien) */
    public void claim(Player p) {
        if (!enabled()) return;
        String prev = Season.previousRanked(plugin);
        if (prev == null) return;
        int minGames = plugin.getConfig().getInt("ranked.min-games", 3);
        UUID id = p.getUniqueId();
        if (plugin.db().enabled()) {
            plugin.db().run(con -> {
                int elo = -1;
                try (PreparedStatement ps = con.prepareStatement("select elo from mono_rating where uuid = ? and season = ? and claimed = 0 and games >= ?")) {
                    ps.setString(1, id.toString());
                    ps.setString(2, prev);
                    ps.setInt(3, minGames);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) elo = rs.getInt(1);
                    }
                }
                if (elo < 0) return;
                try (PreparedStatement ps = con.prepareStatement("update mono_rating set claimed = 1 where uuid = ? and season = ? and claimed = 0")) {
                    ps.setString(1, id.toString());
                    ps.setString(2, prev);
                    if (ps.executeUpdate() == 0) return;
                }
                int e = elo;
                Bukkit.getScheduler().runTask(plugin, () -> reward(p, prev, e));
            });
            return;
        }
        String k = key(prev, id);
        if (!local.contains(k + "elo") || local.getBoolean(k + "claimed") || local.getInt(k + "games") < minGames) return;
        local.set(k + "claimed", true);
        saveLocal();
        reward(p, prev, local.getInt(k + "elo"));
    }

    private void reward(Player p, String season, int elo) {
        Tier t = tier(elo);
        List<Integer> coins = plugin.getConfig().getIntegerList("ranked.season-rewards");
        int idx = TIERS.indexOf(t);
        int c = idx < coins.size() ? coins.get(idx) : 0;
        if (c > 0) plugin.coins().add(p.getUniqueId(), c, "Monopoly Ranked-Saison " + season);
        if (p.isOnline())
            Msg.send(p, "<acc><bold>Ranked-Saison " + season + " vorbei!</bold> <mut>Deine Stufe: " + t.display() + (c > 0 ? " <mut>→ <ok>+" + c + " Coins" : ""));
    }
}
