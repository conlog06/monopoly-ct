package de.crafterteam.monopoly.profile;

import org.bukkit.Material;

/** Shop-Artikel für Netzwerk-Coins: Würfel, Sieges-Effekte, Häuser-Skins, Lauf-Spuren (Figuren: siehe Token) */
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
    TOTEM(Kind.EFFECT, "Totem-Wirbel", Material.TOTEM_OF_UNDYING, 600),
    // Häuser-Skins (Wand Haus, Dach Haus, Wand Hotel, Dach Hotel)
    HAUS_STANDARD(Kind.HOUSE, "Klassische Häuser", Material.LIME_CONCRETE, 0),
    HAUS_HOLZ(Kind.HOUSE, "Holzhütten", Material.OAK_PLANKS, 300),
    HAUS_QUARZ(Kind.HOUSE, "Quarz-Villen", Material.QUARTZ_BLOCK, 400),
    HAUS_EIS(Kind.HOUSE, "Eis-Iglus", Material.PACKED_ICE, 400),
    HAUS_NETHER(Kind.HOUSE, "Nether-Festungen", Material.NETHER_BRICKS, 500),
    HAUS_GOLD(Kind.HOUSE, "Goldpaläste", Material.GOLD_BLOCK, 700),
    // Lauf-Spuren der Figur
    SPUR_KEINE(Kind.TRAIL, "Keine Spur", Material.GRAY_DYE, 0),
    SPUR_FLAMMEN(Kind.TRAIL, "Flammenspur", Material.BLAZE_POWDER, 300),
    SPUR_HERZEN(Kind.TRAIL, "Herzspur", Material.PINK_DYE, 300),
    SPUR_NOTEN(Kind.TRAIL, "Notenspur", Material.NOTE_BLOCK, 300),
    SPUR_FUNKEN(Kind.TRAIL, "Funkenspur", Material.END_ROD, 400),
    SPUR_SCHNEE(Kind.TRAIL, "Schneespur", Material.SNOWBALL, 200);

    public enum Kind {DICE, EFFECT, HOUSE, TRAIL}

    /** Blöcke für Haus-Wand, Haus-Dach, Hotel-Wand, Hotel-Dach */
    public Material[] houseBlocks() {
        return switch (this) {
            case HAUS_HOLZ -> new Material[]{Material.OAK_PLANKS, Material.DARK_OAK_PLANKS, Material.SPRUCE_PLANKS, Material.DARK_OAK_PLANKS};
            case HAUS_QUARZ -> new Material[]{Material.QUARTZ_BLOCK, Material.CYAN_TERRACOTTA, Material.QUARTZ_BRICKS, Material.BLUE_TERRACOTTA};
            case HAUS_EIS -> new Material[]{Material.PACKED_ICE, Material.SNOW_BLOCK, Material.BLUE_ICE, Material.SNOW_BLOCK};
            case HAUS_NETHER -> new Material[]{Material.NETHER_BRICKS, Material.RED_NETHER_BRICKS, Material.CRIMSON_PLANKS, Material.NETHER_WART_BLOCK};
            case HAUS_GOLD -> new Material[]{Material.GOLD_BLOCK, Material.YELLOW_TERRACOTTA, Material.GOLD_BLOCK, Material.ORANGE_TERRACOTTA};
            default -> new Material[]{Material.LIME_CONCRETE, Material.GREEN_TERRACOTTA, Material.RED_CONCRETE, Material.RED_TERRACOTTA};
        };
    }

    /** Partikel der Lauf-Spur (null = keine) */
    public org.bukkit.Particle trail() {
        return switch (this) {
            case SPUR_FLAMMEN -> org.bukkit.Particle.FLAME;
            case SPUR_HERZEN -> org.bukkit.Particle.HEART;
            case SPUR_NOTEN -> org.bukkit.Particle.NOTE;
            case SPUR_FUNKEN -> org.bukkit.Particle.END_ROD;
            case SPUR_SCHNEE -> org.bukkit.Particle.SNOWFLAKE;
            default -> null;
        };
    }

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
