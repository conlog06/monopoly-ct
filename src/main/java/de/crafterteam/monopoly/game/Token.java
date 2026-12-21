package de.crafterteam.monopoly.game;

import org.bukkit.Material;

/** Spielfiguren (ItemDisplay auf dem Brett) */
public enum Token {
    KOPF("Eigener Kopf", Material.PLAYER_HEAD),
    LORE("Lore", Material.MINECART),
    BOOT("Boot", Material.OAK_BOAT),
    DIAMANT("Diamant", Material.DIAMOND),
    KUCHEN("Kuchen", Material.CAKE),
    GLOCKE("Glocke", Material.BELL),
    DRACHENEI("Drachenei", Material.DRAGON_EGG),
    AMBOSS("Amboss", Material.ANVIL),
    TOTEM("Totem", Material.TOTEM_OF_UNDYING);

    public final String label;
    public final Material item;

    Token(String label, Material item) {
        this.label = label;
        this.item = item;
    }

    /** KOPF darf jeder haben, alle anderen nur einmal pro Runde */
    public boolean unique() {
        return this != KOPF;
    }
}
