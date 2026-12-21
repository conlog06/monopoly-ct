package de.crafterteam.monopoly.board;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static de.crafterteam.monopoly.board.ColorGroup.*;
import static de.crafterteam.monopoly.board.FieldType.*;

/** Die 40 Felder (deutsche Straßennamen). */
public final class BoardData {

    public static final int SIZE = 40;
    public static final int JAIL = 10;
    public static final int GO_TO_JAIL = 30;
    public static final List<Field> FIELDS;

    static {
        List<Field> f = new ArrayList<>();
        f.add(special(0, "Los", GO, 0));
        f.add(street(1, "Badstraße", BROWN, 60, 2, 10, 30, 90, 160, 250));
        f.add(special(2, "Gemeinschaftsfeld", CHEST, 0));
        f.add(street(3, "Turmstraße", BROWN, 60, 4, 20, 60, 180, 320, 450));
        f.add(special(4, "Einkommensteuer", TAX, 200));
        f.add(rail(5, "Südbahnhof"));
        f.add(street(6, "Chausseestraße", LIGHT_BLUE, 100, 6, 30, 90, 270, 400, 550));
        f.add(special(7, "Ereignisfeld", CHANCE, 0));
        f.add(street(8, "Elisenstraße", LIGHT_BLUE, 100, 6, 30, 90, 270, 400, 550));
        f.add(street(9, "Poststraße", LIGHT_BLUE, 120, 8, 40, 100, 300, 450, 600));
        f.add(special(10, "Gefängnis", FieldType.JAIL, 0));
        f.add(street(11, "Seestraße", PINK, 140, 10, 50, 150, 450, 625, 750));
        f.add(new Field(12, "Elektrizitätswerk", FieldType.UTILITY, ColorGroup.UTILITY, 150, new int[0]));
        f.add(street(13, "Hafenstraße", PINK, 140, 10, 50, 150, 450, 625, 750));
        f.add(street(14, "Neue Straße", PINK, 160, 12, 60, 180, 500, 700, 900));
        f.add(rail(15, "Westbahnhof"));
        f.add(street(16, "Münchner Straße", ORANGE, 180, 14, 70, 200, 550, 750, 950));
        f.add(special(17, "Gemeinschaftsfeld", CHEST, 0));
        f.add(street(18, "Wiener Straße", ORANGE, 180, 14, 70, 200, 550, 750, 950));
        f.add(street(19, "Berliner Straße", ORANGE, 200, 16, 80, 220, 600, 800, 1000));
        f.add(special(20, "Frei Parken", FREE_PARKING, 0));
        f.add(street(21, "Theaterstraße", RED, 220, 18, 90, 250, 700, 875, 1050));
        f.add(special(22, "Ereignisfeld", CHANCE, 0));
        f.add(street(23, "Museumstraße", RED, 220, 18, 90, 250, 700, 875, 1050));
        f.add(street(24, "Opernplatz", RED, 240, 20, 100, 300, 750, 925, 1100));
        f.add(rail(25, "Nordbahnhof"));
        f.add(street(26, "Lessingstraße", YELLOW, 260, 22, 110, 330, 800, 975, 1150));
        f.add(street(27, "Schillerstraße", YELLOW, 260, 22, 110, 330, 800, 975, 1150));
        f.add(new Field(28, "Wasserwerk", FieldType.UTILITY, ColorGroup.UTILITY, 150, new int[0]));
        f.add(street(29, "Goethestraße", YELLOW, 280, 24, 120, 360, 850, 1025, 1200));
        f.add(special(30, "Gehe ins Gefängnis", FieldType.GO_TO_JAIL, 0));
        f.add(street(31, "Rathausplatz", GREEN, 300, 26, 130, 390, 900, 1100, 1275));
        f.add(street(32, "Hauptstraße", GREEN, 300, 26, 130, 390, 900, 1100, 1275));
        f.add(special(33, "Gemeinschaftsfeld", CHEST, 0));
        f.add(street(34, "Bahnhofstraße", GREEN, 320, 28, 150, 450, 1000, 1200, 1400));
        f.add(rail(35, "Hauptbahnhof"));
        f.add(special(36, "Ereignisfeld", CHANCE, 0));
        f.add(street(37, "Parkstraße", DARK_BLUE, 350, 35, 175, 500, 1100, 1300, 1500));
        f.add(special(38, "Zusatzsteuer", TAX, 100));
        f.add(street(39, "Schlossallee", DARK_BLUE, 400, 50, 200, 600, 1400, 1700, 2000));
        FIELDS = Collections.unmodifiableList(f);
    }

    private BoardData() {
    }

    public static Field get(int index) {
        return FIELDS.get(Math.floorMod(index, SIZE));
    }

    public static List<Field> group(ColorGroup g) {
        List<Field> l = new ArrayList<>();
        for (Field f : FIELDS) if (f.group() == g) l.add(f);
        return l;
    }

    public static List<Field> ownable() {
        List<Field> l = new ArrayList<>();
        for (Field f : FIELDS) if (f.type().ownable()) l.add(f);
        return l;
    }

    private static Field street(int i, String name, ColorGroup g, int price, int... rents) {
        return new Field(i, name, PROPERTY, g, price, rents);
    }

    private static Field rail(int i, String name) {
        return new Field(i, name, FieldType.RAILROAD, ColorGroup.RAILROAD, 200, new int[0]);
    }

    private static Field special(int i, String name, FieldType t, int amount) {
        return new Field(i, name, t, null, amount, new int[0]);
    }
}
