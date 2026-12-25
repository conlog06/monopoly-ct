package de.crafterteam.monopoly.util;

import org.bukkit.plugin.Plugin;

import java.time.LocalDate;
import java.time.Month;

/** Saison-Events (Winter) und Ranked-Saisons. */
public final class Season {

    private Season() {
    }

    /** Winter-Event: events.winter = auto (Dezember–Februar) | on | off */
    public static boolean winter(Plugin pl) {
        String m = pl.getConfig().getString("events.winter", "auto");
        if ("on".equalsIgnoreCase(m) || "true".equalsIgnoreCase(m)) return true;
        if ("off".equalsIgnoreCase(m) || "false".equalsIgnoreCase(m)) return false;
        Month mo = LocalDate.now().getMonth();
        return mo == Month.DECEMBER || mo == Month.JANUARY || mo == Month.FEBRUARY;
    }

    /** Aktuelle Ranked-Saison: ranked.season = auto (Quartal, z. B. 2026-Q4) oder ein fester Name */
    public static String ranked(Plugin pl) {
        String s = pl.getConfig().getString("ranked.season", "auto");
        if (s != null && !s.isBlank() && !"auto".equalsIgnoreCase(s)) return s;
        return quarter(LocalDate.now());
    }

    /** Vorherige Saison (nur bei auto, sonst ranked.previous-season oder null) */
    public static String previousRanked(Plugin pl) {
        String s = pl.getConfig().getString("ranked.season", "auto");
        if (s != null && !s.isBlank() && !"auto".equalsIgnoreCase(s)) {
            String prev = pl.getConfig().getString("ranked.previous-season", "");
            return prev == null || prev.isBlank() ? null : prev;
        }
        return quarter(LocalDate.now().minusMonths(3));
    }

    private static String quarter(LocalDate d) {
        return d.getYear() + "-Q" + ((d.getMonthValue() - 1) / 3 + 1);
    }
}
