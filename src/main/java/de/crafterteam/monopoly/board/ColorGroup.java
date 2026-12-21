package de.crafterteam.monopoly.board;

import org.bukkit.Material;

/** Farbgruppen des Bretts (inkl. Bahnhöfe und Werke). */
public enum ColorGroup {
    BROWN("Braun", "#A0522D", Material.BROWN_CONCRETE, 50),
    LIGHT_BLUE("Hellblau", "#7DD3FC", Material.LIGHT_BLUE_CONCRETE, 50),
    PINK("Pink", "#E879F9", Material.MAGENTA_CONCRETE, 100),
    ORANGE("Orange", "#FB923C", Material.ORANGE_CONCRETE, 100),
    RED("Rot", "#EF4444", Material.RED_CONCRETE, 150),
    YELLOW("Gelb", "#FACC15", Material.YELLOW_CONCRETE, 150),
    GREEN("Grün", "#22C55E", Material.GREEN_CONCRETE, 200),
    DARK_BLUE("Dunkelblau", "#3B82F6", Material.BLUE_CONCRETE, 200),
    RAILROAD("Bahnhof", "#9CA3AF", Material.BLACK_CONCRETE, 0),
    UTILITY("Werk", "#A5F3FC", Material.LIGHT_GRAY_CONCRETE, 0);

    public final String label;
    public final String hex;
    public final Material block;
    public final int houseCost;

    ColorGroup(String label, String hex, Material block, int houseCost) {
        this.label = label;
        this.hex = hex;
        this.block = block;
        this.houseCost = houseCost;
    }

    public String tag() {
        return "<" + hex + ">";
    }

    public boolean buildable() {
        return houseCost > 0;
    }
}
