package de.crafterteam.monopoly.board;

/**
 * Ein Feld des Bretts.
 * @param rents Straßen: Miete ohne Haus, 1–4 Häuser, Hotel; sonst leer
 * @param price Kaufpreis bzw. Steuerbetrag
 */
public record Field(int index, String name, FieldType type, ColorGroup group, int price, int[] rents) {

    public int mortgage() {
        return price / 2;
    }

    /** Ablösen der Hypothek: +10 % */
    public int unmortgage() {
        return (int) Math.ceil(mortgage() * 1.1);
    }

    public int houseCost() {
        return group == null ? 0 : group.houseCost;
    }

    /** Name mit Gruppenfarbe */
    public String display() {
        if (group != null) return group.tag() + name;
        return switch (type) {
            case CHANCE -> "<#FB923C>" + name;
            case CHEST -> "<#60A5FA>" + name;
            case TAX -> "<#FBBF24>" + name;
            case GO -> "<#4ADE80>" + name;
            case GO_TO_JAIL -> "<#F87171>" + name;
            default -> "<txt>" + name;
        };
    }
}
