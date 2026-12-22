package de.crafterteam.monopoly.profile;

import org.bukkit.Material;

/** Shop-Artikel für Netzwerk-Coins: Würfel-Farben und Sieges-Effekte (Figuren: siehe Token) */
public enum Cosmetic {
    // Würfel
    WEISS(Kind.DICE, "Weiße Würfel", Material.WHITE_CONCRETE, 0),
    GOLD(Kind.DICE, "Goldene Würfel", Material.GOLD_BLOCK, 300),
    SMARAGD(Kind.DICE, "Smaragd-Würfel", Material.EMERALD_BLOCK, 400),
    DIAMANT(Kind.DICE, "Diamant-Würfel", Material.DIAMOND_BLOCK, 600),
    AMETHYST(Kind.DICE, "Amethyst-Würfel", Material.AMETHYST_BLOCK, 300),
    NETHERIT(Kind.DICE, "Netherit-Würfel", Material.NETHERITE_BLOCK, 900),
    // Sieges-Effekte
    FEUERWERK(Kind.EFFECT, "Feuerwerk", Material.FIREWORK_ROCKET, 0),
    BLITZ(Kind.EFFECT, "Blitzgewitter", Material.LIGHTNING_ROD, 500),
    HERZEN(Kind.EFFECT, "Herzregen", Material.PINK_DYE, 300),
    DRACHE(Kind.EFFECT, "Drachenbrüller", Material.DRAGON_HEAD, 800),
    TOTEM(Kind.EFFECT, "Totem-Wirbel", Material.TOTEM_OF_UNDYING, 600);

    public enum Kind {DICE, EFFECT}

    public final Kind kind;
    public final String label;
    public final Material icon;
    public final int price;

    Cosmetic(Kind kind, String label, Material icon, int price) {
        this.kind = kind;
        this.label = label;
        this.icon = icon;
        this.price = price;
    }

    public static Cosmetic parse(String s, Cosmetic def) {
        if (s == null) return def;
        try {
            return valueOf(s);
        } catch (IllegalArgumentException e) {
            return def;
        }
    }
}
