package de.crafterteam.monopoly.profile;

import org.bukkit.Material;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Wochenaufgaben – jede Woche 3 neue (für alle gleich), Fortschritt pro Spieler. */
public enum Quest {
    KAUFEN(Ev.BUY, 15, "Kaufe %d Felder", Material.OAK_SIGN, 150),
    SPIELEN(Ev.GAME, 5, "Spiele %d Partien", Material.CLOCK, 150),
    GEWINNEN(Ev.WIN, 2, "Gewinne %d Partien", Material.GOLD_INGOT, 250),
    AUKTION(Ev.AUCTION_WIN, 3, "Gewinne %d Auktionen", Material.GOLDEN_HELMET, 150),
    BAUEN(Ev.HOUSE, 20, "Baue %d Häuser", Material.BRICKS, 175),
    HOTELS(Ev.HOTEL, 3, "Baue %d Hotels", Material.RED_CONCRETE, 200),
    MIETE(Ev.RENT_EARNED, 3000, "Kassiere %d Miete", Material.EMERALD, 200),
    HANDEL(Ev.TRADE, 3, "Schließe %d Handel ab", Material.VILLAGER_SPAWN_EGG, 150),
    LOS(Ev.PASS_GO, 15, "Zieh %d-mal über Los", Material.LIME_CONCRETE, 125),
    MINIGAMES(Ev.MINIGAME_WIN, 3, "Gewinne %d Minigames", Material.TOTEM_OF_UNDYING, 175),
    PASCH(Ev.DOUBLE, 10, "Würfle %d Pasche", Material.RABBIT_FOOT, 125);

    public final Ev ev;
    public final int target;
    public final String text;
    public final Material icon;
    public final int coins;

    Quest(Ev ev, int target, String text, Material icon, int coins) {
        this.ev = ev;
        this.target = target;
        this.text = text;
        this.icon = icon;
        this.coins = coins;
    }

    public String describe() {
        return String.format(java.util.Locale.GERMANY, text, target);
    }

    /** Kalenderwoche als Zahl (Jahr * 100 + Woche) */
    public static int week() {
        LocalDate d = LocalDate.now();
        return d.get(IsoFields.WEEK_BASED_YEAR) * 100 + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    /** Die 3 Aufgaben dieser Woche */
    public static List<Quest> current() {
        List<Quest> all = new ArrayList<>(List.of(values()));
        java.util.Collections.shuffle(all, new Random(week() * 31L + 7));
        return all.subList(0, 3);
    }
}
