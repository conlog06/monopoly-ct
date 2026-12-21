package de.crafterteam.monopoly.game;

import org.bukkit.Material;

/** Chaos-Modus: zu Beginn jeder Runde ein Ereignis (gilt bis zur nächsten Runde). */
public enum ChaosEvent {
    DOUBLE_RENT("Doppelte Miete", Material.GOLD_BLOCK, "Alle Mieten zählen diese Runde doppelt!"),
    MARKET_CRASH("Marktcrash", Material.COBWEB, "Alle Mieten sind diese Runde halbiert."),
    BUILD_BOOM("Bauboom", Material.BRICKS, "Häuser kosten diese Runde nur die Hälfte."),
    TAX_RAIN("Steuerregen", Material.WATER_BUCKET, "Jeder zahlt 10 % seines Geldes in den Frei-Parken-Topf."),
    LOTTO("Lotto-Jackpot", Material.EMERALD, "Ein zufälliger Spieler gewinnt 300!"),
    ROBIN_HOOD("Robin Hood", Material.BOW, "Der Reichste zahlt dem Ärmsten 200."),
    SHUFFLE("Teleport-Chaos", Material.ENDER_PEARL, "Alle Figuren landen auf einem zufälligen Feld."),
    EARTHQUAKE("Erdbeben", Material.CRACKED_STONE_BRICKS, "Ein zufälliges bebautes Feld verliert ein Haus."),
    BONUS_GO("Bonus-Los", Material.LIME_DYE, "Über Los gibt es diese Runde das doppelte Gehalt."),
    LUCKY("Glückssträhne", Material.RABBIT_FOOT, "Jeder bekommt 100 geschenkt."),
    NOTHING("Ruhige Runde", Material.FEATHER, "Nichts passiert … diesmal.");

    public final String label;
    public final Material icon;
    public final String text;

    ChaosEvent(String label, Material icon, String text) {
        this.label = label;
        this.icon = icon;
        this.text = text;
    }
}
