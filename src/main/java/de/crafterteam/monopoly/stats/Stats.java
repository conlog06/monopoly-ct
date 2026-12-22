package de.crafterteam.monopoly.stats;

import de.crafterteam.monopoly.Monopoly;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Statistiken: MySQL-Tabelle mono_stats (gleiche Datenbank wie das LobbySystem), sonst lokal in stats.yml.
 * Geschrieben werden nur Differenzen (atomar, auch bei mehreren Monopoly-Servern).
 */
public final class Stats {

    public enum Stat {
        GAMES("games", "Partien"), WINS("wins", "Siege"), BANKRUPT("bankrupt", "Bankrotte"), BOUGHT("bought", "Gekaufte Felder"),
        HOUSES("houses", "Gebaute Häuser"), RENT_PAID("rent_paid", "Gezahlte Miete"), RENT_EARNED("rent_earned", "Kassierte Miete"),
        BEST_WORTH("best_worth", "Höchstes Vermögen"), MINIGAMES("minigames", "Minigame-Siege"), COINS("coins", "Verdiente Coins");

        public final String column;
        public final String label;

        Stat(String column, String label) {
            this.column = column;
            this.label = label;
        }

        public static Stat parse(String s) {
            if (s == null) return null;
            for (Stat st : values()) if (st.name().equalsIgnoreCase(s) || st.column.equalsIgnoreCase(s) || st.label.equalsIgnoreCase(s)) return st;
            return null;
        }
    }

    public record Entry(String name, Map<Stat, Long> values) {
        public long get(Stat s) {
            return values.getOrDefault(s, 0L);
        }
    }

    private final Monopoly plugin;
    private final File file;
    private YamlConfiguration local;
    private boolean dirty;

    public Stats(Monopoly plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stats.yml");
    }

    public void start() {
        local = YamlConfiguration.loadConfiguration(file);
        Bukkit.getScheduler().runTaskTimer(plugin, this::flush, 200L, 200L);
        plugin.db().run(con -> {
            try (Statement st = con.createStatement()) {
                StringBuilder sql = new StringBuilder("create table if not exists mono_stats (uuid varchar(36) not null primary key, name varchar(16) not null");
                for (Stat s : Stat.values()) sql.append(", ").append(s.column).append(" bigint not null default 0");
                sql.append(")");
                st.executeUpdate(sql.toString());
                st.executeUpdate("create table if not exists mono_weekly (uuid varchar(36) not null, week int not null, name varchar(16) not null, "
                        + "wins int not null default 0, games int not null default 0, primary key (uuid, week))");
            }
        });
    }

    public void flush() {
        if (!dirty) return;
        dirty = false;
        try {
            local.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("stats.yml konnte nicht gespeichert werden: " + e.getMessage());
        }
    }

    /** Differenzen speichern; BEST_WORTH wird als Maximum behandelt */
    public void add(UUID id, String name, Map<Stat, Long> delta) {
        if (plugin.db().enabled()) {
            plugin.db().run(con -> {
                StringBuilder cols = new StringBuilder("uuid, name"), vals = new StringBuilder("?, ?"), upd = new StringBuilder("name = values(name)");
                List<Long> args = new ArrayList<>();
                for (Stat s : Stat.values()) {
                    cols.append(", ").append(s.column);
                    vals.append(", ?");
                    args.add(delta.getOrDefault(s, 0L));
                    upd.append(", ").append(s.column).append(s == Stat.BEST_WORTH
                            ? " = greatest(" + s.column + ", values(" + s.column + "))"
                            : " = " + s.column + " + values(" + s.column + ")");
                }
                try (PreparedStatement ps = con.prepareStatement("insert into mono_stats (" + cols + ") values (" + vals + ") on duplicate key update " + upd)) {
                    ps.setString(1, id.toString());
                    ps.setString(2, name);
                    for (int i = 0; i < args.size(); i++) ps.setLong(i + 3, args.get(i));
                    ps.executeUpdate();
                }
            });
            return;
        }
        String base = "players." + id + ".";
        local.set(base + "name", name);
        for (Map.Entry<Stat, Long> e : delta.entrySet()) {
            String key = base + e.getKey().column;
            long old = local.getLong(key, 0);
            local.set(key, e.getKey() == Stat.BEST_WORTH ? Math.max(old, e.getValue()) : old + e.getValue());
        }
        dirty = true;
    }

    /** Wochen-Wertung (Siege/Partien pro Kalenderwoche) */
    public void addWeekly(UUID id, String name, boolean won) {
        int week = de.crafterteam.monopoly.profile.Quest.week();
        if (plugin.db().enabled()) {
            plugin.db().run(con -> {
                try (PreparedStatement ps = con.prepareStatement("insert into mono_weekly (uuid, week, name, wins, games) values (?, ?, ?, ?, 1) "
                        + "on duplicate key update name = values(name), wins = wins + values(wins), games = games + 1")) {
                    ps.setString(1, id.toString());
                    ps.setInt(2, week);
                    ps.setString(3, name);
                    ps.setInt(4, won ? 1 : 0);
                    ps.executeUpdate();
                }
            });
            return;
        }
        String base = "weekly." + week + "." + id + ".";
        local.set(base + "name", name);
        local.set(base + "wins", local.getLong(base + "wins", 0) + (won ? 1 : 0));
        local.set(base + "games", local.getLong(base + "games", 0) + 1);
        dirty = true;
    }

    public void topWeek(int limit, Consumer<List<Map.Entry<String, Long>>> done) {
        int week = de.crafterteam.monopoly.profile.Quest.week();
        if (plugin.db().enabled()) {
            plugin.db().run(con -> {
                List<Map.Entry<String, Long>> l = new ArrayList<>();
                try (PreparedStatement ps = con.prepareStatement("select name, wins from mono_weekly where week = ? and wins > 0 order by wins desc, games asc limit ?")) {
                    ps.setInt(1, week);
                    ps.setInt(2, limit);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) l.add(Map.entry(rs.getString(1), rs.getLong(2)));
                    }
                }
                Bukkit.getScheduler().runTask(plugin, () -> done.accept(l));
            }, () -> Bukkit.getScheduler().runTask(plugin, () -> done.accept(List.of())));
            return;
        }
        List<Map.Entry<String, Long>> l = new ArrayList<>();
        ConfigurationSection w = local.getConfigurationSection("weekly." + week);
        if (w != null) for (String k : w.getKeys(false)) {
            long wins = w.getLong(k + ".wins");
            if (wins > 0) l.add(Map.entry(w.getString(k + ".name", "?"), wins));
        }
        l.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        done.accept(l.subList(0, Math.min(limit, l.size())));
    }

    /** Coins ohne Netzwerk (lokales Guthaben) */
    public void addLocalWallet(UUID id, long amount) {
        String key = "players." + id + ".wallet";
        local.set(key, local.getLong(key, 0) + amount);
        dirty = true;
    }

    public long localWallet(UUID id) {
        return local.getLong("players." + id + ".wallet", 0);
    }

    public boolean spendLocalWallet(UUID id, long amount) {
        String key = "players." + id + ".wallet";
        long have = local.getLong(key, 0);
        if (have < amount) return false;
        local.set(key, have - amount);
        dirty = true;
        return true;
    }

    /** Stats eines Spielers per Name (Callback im Hauptthread, null = keine) */
    public void get(String name, Consumer<Entry> done) {
        if (plugin.db().enabled()) {
            plugin.db().run(con -> {
                Entry e = null;
                try (PreparedStatement ps = con.prepareStatement("select * from mono_stats where lower(name) = ? limit 1")) {
                    ps.setString(1, name.toLowerCase(Locale.ROOT));
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            Map<Stat, Long> m = new EnumMap<>(Stat.class);
                            for (Stat s : Stat.values()) m.put(s, rs.getLong(s.column));
                            e = new Entry(rs.getString("name"), m);
                        }
                    }
                }
                Entry r = e;
                Bukkit.getScheduler().runTask(plugin, () -> done.accept(r));
            }, () -> Bukkit.getScheduler().runTask(plugin, () -> done.accept(null)));
            return;
        }
        ConfigurationSection ps = local.getConfigurationSection("players");
        if (ps != null)
            for (String k : ps.getKeys(false)) {
                ConfigurationSection c = ps.getConfigurationSection(k);
                if (c == null || !name.equalsIgnoreCase(c.getString("name", ""))) continue;
                Map<Stat, Long> m = new EnumMap<>(Stat.class);
                for (Stat s : Stat.values()) m.put(s, c.getLong(s.column, 0));
                done.accept(new Entry(c.getString("name"), m));
                return;
            }
        done.accept(null);
    }

    public void top(Stat stat, int limit, Consumer<List<Map.Entry<String, Long>>> done) {
        if (plugin.db().enabled()) {
            plugin.db().top(stat.column, limit, done);
            return;
        }
        List<Map.Entry<String, Long>> l = new ArrayList<>();
        ConfigurationSection ps = local.getConfigurationSection("players");
        if (ps != null)
            for (String k : ps.getKeys(false)) {
                ConfigurationSection c = ps.getConfigurationSection(k);
                if (c != null) l.add(Map.entry(c.getString("name", "?"), c.getLong(stat.column, 0)));
            }
        l.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        done.accept(l.subList(0, Math.min(limit, l.size())));
    }
}
