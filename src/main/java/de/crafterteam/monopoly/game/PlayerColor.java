package de.crafterteam.monopoly.game;

import org.bukkit.Color;
import org.bukkit.Material;

/** Spieler- bzw. Teamfarben */
public enum PlayerColor {
    RED("Rot", "#F87171", Material.RED_WOOL, Color.fromRGB(0xF87171)),
    BLUE("Blau", "#60A5FA", Material.BLUE_WOOL, Color.fromRGB(0x60A5FA)),
    LIME("Grün", "#4ADE80", Material.LIME_WOOL, Color.fromRGB(0x4ADE80)),
    YELLOW("Gelb", "#FACC15", Material.YELLOW_WOOL, Color.fromRGB(0xFACC15)),
    PURPLE("Lila", "#C084FC", Material.PURPLE_WOOL, Color.fromRGB(0xC084FC)),
    ORANGE("Orange", "#FB923C", Material.ORANGE_WOOL, Color.fromRGB(0xFB923C));

    public final String label;
    public final String hex;
    public final Material wool;
    public final Color color;

    PlayerColor(String label, String hex, Material wool, Color color) {
        this.label = label;
        this.hex = hex;
        this.wool = wool;
        this.color = color;
    }

    public String tag() {
        return "<" + hex + ">";
    }
}
