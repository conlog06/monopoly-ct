package de.crafterteam.monopoly.profile;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Dauerhafte Spielerdaten: Erfolge, Titel, gekaufte Kosmetik, Auswahl, Wochenaufgaben, Zähler. */
public final class Profile {

    public final UUID id;
    public String name;
    public final Set<String> achievements = new LinkedHashSet<>();
    public final Set<String> owned = new LinkedHashSet<>();
    public final Map<Ev, Long> counters = new EnumMap<>(Ev.class);
    public final Map<String, Long> quests = new HashMap<>();
    public final Set<String> questsDone = new LinkedHashSet<>();
    public String title;
    public String dice = "WEISS";
    public String effect = "FEUERWERK";
    public String house = "HAUS_STANDARD";
    public String trail = "SPUR_KEINE";
    public boolean camera;
    public int questWeek;
    public boolean loaded;

    public Profile(UUID id, String name) {
        this.id = id;
        this.name = name;
    }

    public long count(Ev e) {
        return counters.getOrDefault(e, 0L);
    }

    public String serialize() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("name", name);
        y.set("achievements", achievements.stream().toList());
        y.set("owned", owned.stream().toList());
        y.set("title", title);
        y.set("dice", dice);
        y.set("effect", effect);
        y.set("house", house);
        y.set("trail", trail);
        y.set("camera", camera);
        y.set("quest-week", questWeek);
        for (Map.Entry<Ev, Long> e : counters.entrySet()) y.set("counters." + e.getKey().name(), e.getValue());
        for (Map.Entry<String, Long> e : quests.entrySet()) y.set("quests." + e.getKey(), e.getValue());
        y.set("quests-done", questsDone.stream().toList());
        return y.saveToString();
    }

    public static Profile parse(UUID id, String name, String data) {
        Profile p = new Profile(id, name);
        p.loaded = true;
        if (data == null || data.isBlank()) return p;
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.loadFromString(data);
        } catch (InvalidConfigurationException e) {
            return p;
        }
        p.achievements.addAll(y.getStringList("achievements"));
        p.owned.addAll(y.getStringList("owned"));
        p.title = y.getString("title");
        p.dice = y.getString("dice", "WEISS");
        p.effect = y.getString("effect", "FEUERWERK");
        p.house = y.getString("house", "HAUS_STANDARD");
        p.trail = y.getString("trail", "SPUR_KEINE");
        p.camera = y.getBoolean("camera", false);
        p.questWeek = y.getInt("quest-week", 0);
        ConfigurationSection c = y.getConfigurationSection("counters");
        if (c != null) for (String k : c.getKeys(false)) {
            try {
                p.counters.put(Ev.valueOf(k), c.getLong(k));
            } catch (IllegalArgumentException ignored) {
            }
        }
        ConfigurationSection q = y.getConfigurationSection("quests");
        if (q != null) for (String k : q.getKeys(false)) p.quests.put(k, q.getLong(k));
        p.questsDone.addAll(y.getStringList("quests-done"));
        return p;
    }
}
