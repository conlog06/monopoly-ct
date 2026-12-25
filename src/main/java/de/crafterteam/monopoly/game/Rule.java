package de.crafterteam.monopoly.game;

import org.bukkit.Material;

/** Hausregeln – im Wartebereich per Mehrheit abstimmbar */
public enum Rule {
    POT("Frei-Parken-Topf", Material.EMERALD_BLOCK, "Steuern & Strafen landen im Topf auf Frei Parken"),
    DOUBLE_GO("Doppeltes Los", Material.LIME_CONCRETE, "Genau auf Los landen = doppeltes Gehalt"),
    NO_JAIL_RENT("Keine Miete aus dem Knast", Material.IRON_BARS, "Wer im Gefängnis sitzt, kassiert keine Miete"),
    NO_AUCTION("Keine Auktionen", Material.BARRIER, "Nicht gekaufte Felder bleiben bei der Bank"),
    RICH_START("Reicher Start", Material.GOLD_BLOCK, "+500 Startgeld für alle"),
    FREE_BUILD("Freies Bauen", Material.BRICKS, "Häuser ohne „gleichmäßig bauen“-Regel"),
    RAIL_TRAVEL("Schnellbahn", Material.RAIL, "Auf einem Bahnhof gelandet? Für 50 zu einem anderen Bahnhof fahren");

    public final String label;
    public final Material icon;
    public final String text;

    Rule(String label, Material icon, String text) {
        this.label = label;
        this.icon = icon;
        this.text = text;
    }
}
