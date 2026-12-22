package de.crafterteam.monopoly.game;

import org.bukkit.Material;

/** Spielmodi */
public enum Mode {
    KLASSISCH("Klassisch", Material.GOLD_INGOT, "<acc>", "Echte Regeln: kaufen, bauen, abkassieren.", "Wer zuletzt übrig ist, gewinnt."),
    SPEED("Speed", Material.SUGAR, "<info>", "Kurze Züge, Speed-Würfel mit Mr. Monopoly & Bus,", "Startstraßen – nach dem Limit zählt das Vermögen."),
    TEAMS("Teams", Material.SHIELD, "<pri>", "Teams à 2: gemeinsames Konto & gemeinsamer Besitz.", "Keine Miete im eigenen Team."),
    CHAOS("Chaos", Material.TNT, "<bad>", "Jede Runde ein Chaos-Ereignis, Minigames um Geld,", "Frei-Parken-Topf und doppeltes Los."),
    MEGA("Mega", Material.END_ROD, "<#C084FC>", "Speed-Würfel, mehr Startgeld und Wolkenkratzer", "nach dem Hotel – die ganz großen Mieten.");

    /** Speed-Würfel (+1–3, Mr. Monopoly, Bus) */
    public boolean speedDie() {
        return this == SPEED || this == MEGA;
    }

    public final String label;
    public final Material icon;
    public final String color;
    public final String line1;
    public final String line2;

    Mode(String label, Material icon, String color, String line1, String line2) {
        this.label = label;
        this.icon = icon;
        this.color = color;
        this.line1 = line1;
        this.line2 = line2;
    }

    public String display() {
        return color + label;
    }

    public String key() {
        return name();
    }

    public static Mode parse(String s) {
        if (s == null) return null;
        for (Mode m : values()) if (m.name().equalsIgnoreCase(s) || m.label.equalsIgnoreCase(s)) return m;
        return null;
    }
}
