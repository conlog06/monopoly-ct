package de.crafterteam.monopoly.profile;

import org.bukkit.Material;

/** Erfolge – jeder schaltet einen Titel frei (Chat & Tab-Liste) und gibt Coins. */
public enum Achievement {
    ERSTER_SIEG("Gewinner", Material.GOLD_INGOT, "Gewinne deine erste Partie", 50),
    MONOPOLIST("Monopolist", Material.GOLD_BLOCK, "Gewinne 10 Partien", 250),
    LEGENDE("Legende", Material.NETHER_STAR, "Gewinne 50 Partien", 1000),
    SCHLOSSALLEE("Schlossallee-Baron", Material.BLUE_CONCRETE, "Besitze Parkstraße und Schlossallee", 100),
    HOTELKOENIG("Hotelkönig", Material.RED_CONCRETE, "Baue 3 Hotels in einer Partie", 150),
    SKYLINE("Skyline", Material.LIGHT_BLUE_STAINED_GLASS, "Baue einen Wolkenkratzer (Mega)", 150),
    BAHNMOGUL("Bahn-Mogul", Material.MINECART, "Besitze alle vier Bahnhöfe", 100),
    MIETHAI("Miethai", Material.EMERALD, "Kassiere 2.000 Miete in einer Partie", 150),
    KROESUS("Krösus", Material.DIAMOND_BLOCK, "Erreiche 6.000 Vermögen", 200),
    AUKTIONSHAI("Auktions-Hai", Material.GOLDEN_HELMET, "Gewinne 10 Auktionen", 150),
    DEALMAKER("Dealmaker", Material.VILLAGER_SPAWN_EGG, "Schließe 10 Handel ab", 150),
    KNASTBRUDER("Knastbruder", Material.IRON_BARS, "Lande 3-mal in einer Partie im Gefängnis", 75),
    PLEITEGEIER("Pleitegeier", Material.FEATHER, "Geh 5-mal bankrott", 50),
    GLUECKSPILZ("Glückspilz", Material.RABBIT_FOOT, "Würfle 25 Pasche", 75),
    WELTENBUMMLER("Weltenbummler", Material.COMPASS, "Zieh 100-mal über Los", 100),
    CHAMPION("Minigame-Champion", Material.TOTEM_OF_UNDYING, "Gewinne 10 Minigames", 150),
    STAMMGAST("Stammgast", Material.CLOCK, "Spiele 25 Partien", 100);

    public final String title;
    public final Material icon;
    public final String description;
    public final int coins;

    Achievement(String title, Material icon, String description, int coins) {
        this.title = title;
        this.icon = icon;
        this.description = description;
        this.coins = coins;
    }

    public static Achievement parse(String s) {
        if (s == null) return null;
        try {
            return valueOf(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
