package de.crafterteam.monopoly.board;

public enum FieldType {
    GO, PROPERTY, RAILROAD, UTILITY, CHANCE, CHEST, TAX, JAIL, FREE_PARKING, GO_TO_JAIL;

    public boolean ownable() {
        return this == PROPERTY || this == RAILROAD || this == UTILITY;
    }
}
