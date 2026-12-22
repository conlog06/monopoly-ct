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
    TOTEM("Totem", Material.TOTEM_OF_UNDYING),
    // Shop-Figuren (Netzwerk-Coins)
    KRONE("Krone", Material.GOLDEN_HELMET, 300),
    GOLDAPFEL("Goldapfel", Material.ENCHANTED_GOLDEN_APPLE, 400),
    MEERESHERZ("Herz des Meeres", Material.HEART_OF_THE_SEA, 400),
    NETHERSTERN("Netherstern", Material.NETHER_STAR, 500),
    LEUCHTFEUER("Leuchtfeuer", Material.BEACON, 600),
    ENDKRISTALL("Endkristall", Material.END_CRYSTAL, 700),
    DRACHENKOPF("Drachenkopf", Material.DRAGON_HEAD, 800);

    public final String label;
    public final Material item;
    /** 0 = für alle, sonst Preis im Coin-Shop */
    public final int price;

    Token(String label, Material item) {
        this(label, item, 0);
    }

    Token(String label, Material item, int price) {
        this.label = label;
        this.item = item;
        this.price = price;
    }

    /** KOPF darf jeder haben, alle anderen nur einmal pro Runde */
    public boolean unique() {
        return this != KOPF;
    }
}
