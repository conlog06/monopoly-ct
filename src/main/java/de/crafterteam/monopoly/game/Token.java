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
    DRACHENKOPF("Drachenkopf", Material.DRAGON_HEAD, 800),
    // Winter-Event (nur Dezember–Februar, kostenlos)
    TANNE("Tannenbaum", Material.SPRUCE_SAPLING, 0, true),
    SCHNEEBALL("Schneeball", Material.SNOWBALL, 0, true),
    GESCHENK("Geschenk", Material.RED_SHULKER_BOX, 0, true);

    public final String label;
    public final Material item;
    /** 0 = für alle, sonst Preis im Coin-Shop */
    public final int price;
    /** nur während des Winter-Events wählbar */
    public final boolean winter;

    Token(String label, Material item) {
        this(label, item, 0, false);
    }

    Token(String label, Material item, int price) {
        this(label, item, price, false);
    }

    Token(String label, Material item, int price, boolean winter) {
        this.label = label;
        this.item = item;
        this.price = price;
        this.winter = winter;
    }

    /** KOPF darf jeder haben, alle anderen nur einmal pro Runde */
    public boolean unique() {
        return this != KOPF;
    }
}
