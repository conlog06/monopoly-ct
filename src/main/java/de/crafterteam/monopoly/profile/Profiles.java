package de.crafterteam.monopoly.profile;

import de.crafterteam.monopoly.Monopoly;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Lädt/speichert Profile: MySQL-Tabelle mono_profiles, sonst plugins/Monopoly/profiles/&lt;uuid&gt;.yml */
public final class Profiles {

    private final Monopoly plugin;
    private final Map<UUID, Profile> cache = new ConcurrentHashMap<>();
    private final File dir;

    public Profiles(Monopoly plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "profiles");
    }

    public void start() {
        dir.mkdirs();
        plugin.db().run(con -> {
            try (Statement st = con.createStatement()) {
                st.executeUpdate("create table if not exists mono_profiles (uuid varchar(36) not null primary key, name varchar(16) not null, data mediumtext not null)");
            }
        });
    }

    /** Profil (aus dem Cache; wird beim Join geladen) */
    public Profile get(UUID id, String name) {
        return cache.computeIfAbsent(id, k -> new Profile(id, name));
    }

    public Profile get(Player p) {
        return get(p.getUniqueId(), p.getName());
    }

    public void load(Player p) {
        UUID id = p.getUniqueId();
        String name = p.getName();
        if (plugin.db().enabled()) {
            plugin.db().run(con -> {
                String data = null;
                try (PreparedStatement ps = con.prepareStatement("select data from mono_profiles where uuid = ?")) {
                    ps.setString(1, id.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) data = rs.getString(1);
                    }
                }
                Profile prof = Profile.parse(id, name, data);
                Bukkit.getScheduler().runTask(plugin, () -> merge(prof));
            }, () -> plugin.getLogger().warning("Profil " + name + " nicht ladbar – wird in dieser Sitzung nicht gespeichert."));   // nie ein leeres Profil über das echte schreiben
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            File f = new File(dir, id + ".yml");
            String data = null;
            try {
                if (f.isFile()) data = Files.readString(f.toPath(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                plugin.getLogger().warning("Profil " + name + " nicht lesbar: " + e.getMessage());
                return;
            }
            Profile prof = Profile.parse(id, name, data);
            Bukkit.getScheduler().runTask(plugin, () -> merge(prof));
        });
    }

    /** Geladenes Profil übernehmen – was in der Zwischenzeit schon passiert ist, bleibt erhalten */
    private void merge(Profile loaded) {
        Profile cur = cache.get(loaded.id);
        if (cur != null && !cur.loaded) {
            loaded.achievements.addAll(cur.achievements);
            loaded.owned.addAll(cur.owned);
            cur.counters.forEach((k, v) -> loaded.counters.merge(k, v, Long::sum));
        }
        cache.put(loaded.id, loaded);
    }

    public void save(Profile p) {
        String data = p.serialize();
        if (plugin.db().enabled()) {
            plugin.db().run(con -> {
                try (PreparedStatement ps = con.prepareStatement("insert into mono_profiles (uuid, name, data) values (?, ?, ?) on duplicate key update name = values(name), data = values(data)")) {
                    ps.setString(1, p.id.toString());
                    ps.setString(2, p.name == null ? "?" : p.name);
                    ps.setString(3, data);
                    ps.executeUpdate();
                }
            });
            return;
        }
        long ticket = de.crafterteam.monopoly.util.SafeFile.ticket();
        Runnable write = () -> {
            try {
                de.crafterteam.monopoly.util.SafeFile.write(new File(dir, p.id + ".yml").toPath(), data, ticket);
            } catch (IOException e) {
                plugin.getLogger().warning("Profil " + p.id + " nicht gespeichert: " + e.getMessage());
            }
        };
        if (plugin.isEnabled()) Bukkit.getScheduler().runTaskAsynchronously(plugin, write);
        else write.run();
    }

    public void unload(Player p) {
        Profile prof = cache.remove(p.getUniqueId());
        if (prof != null && prof.loaded) save(prof);
    }

    public void saveAll() {
        for (Profile p : cache.values()) if (p.loaded) save(p);
    }
}
