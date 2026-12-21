package de.crafterteam.monopoly.board;

/**
 * Lage der Felder auf dem Brett (lokale Blockkoordinaten ab Ecke 0/0).
 * Ecken 5×5, Randfelder 3 breit × 5 tief → Kantenlänge 37.
 * Los liegt in der Südost-Ecke, gespielt wird im Uhrzeigersinn (von oben gesehen).
 */
public final class Geometry {

    public static final int SIZE = 37;
    public static final double CENTER = SIZE / 2.0;

    private Geometry() {
    }

    /** {x0, z0, x1, z1} inklusive */
    public static int[] tile(int i) {
        i = Math.floorMod(i, BoardData.SIZE);
        if (i == 0) return new int[]{32, 32, 36, 36};
        if (i == 10) return new int[]{0, 32, 4, 36};
        if (i == 20) return new int[]{0, 0, 4, 4};
        if (i == 30) return new int[]{32, 0, 36, 4};
        if (i < 10) {
            int x0 = 32 - 3 * i;
            return new int[]{x0, 32, x0 + 2, 36};
        }
        if (i < 20) {
            int z0 = 32 - 3 * (i - 10);
            return new int[]{0, z0, 4, z0 + 2};
        }
        if (i < 30) {
            int x0 = 2 + 3 * (i - 20);
            return new int[]{x0, 0, x0 + 2, 4};
        }
        int z0 = 2 + 3 * (i - 30);
        return new int[]{32, z0, 36, z0 + 2};
    }

    public static boolean corner(int i) {
        return i % 10 == 0;
    }

    /** Seite 0 = Süd, 1 = West, 2 = Nord, 3 = Ost */
    public static int side(int i) {
        return Math.floorMod(i, BoardData.SIZE) / 10;
    }

    /** Mittelpunkt eines Felds {x, z} */
    public static double[] center(int i) {
        int[] t = tile(i);
        return new double[]{(t[0] + t[2] + 1) / 2.0, (t[1] + t[3] + 1) / 2.0};
    }

    /** Blöcke der Farbleiste (innerste Reihe), je {x, z} */
    public static int[][] strip(int i) {
        int[] t = tile(i);
        int[][] r = new int[3][];
        for (int k = 0; k < 3; k++) {
            r[k] = switch (side(i)) {
                case 0 -> new int[]{t[0] + k, t[1]};
                case 1 -> new int[]{t[2], t[1] + k};
                case 2 -> new int[]{t[0] + k, t[3]};
                default -> new int[]{t[0], t[1] + k};
            };
        }
        return r;
    }

    /** Blöcke der Besitzer-Reihe (äußerste Reihe), je {x, z} */
    public static int[][] ownerRow(int i) {
        int[] t = tile(i);
        int[][] r = new int[3][];
        for (int k = 0; k < 3; k++) {
            r[k] = switch (side(i)) {
                case 0 -> new int[]{t[0] + k, t[3]};
                case 1 -> new int[]{t[0], t[1] + k};
                case 2 -> new int[]{t[0] + k, t[1]};
                default -> new int[]{t[2], t[1] + k};
            };
        }
        return r;
    }

    /** Hausposition n (0–3) auf der Farbleiste, Mitte {x, z}; n = 4 → Hotel in der Mitte */
    public static double[] house(int i, int n) {
        int[][] s = strip(i);
        double along = n >= 4 ? 1.5 : 0.45 + n * 0.7;
        double x, z;
        if (side(i) == 0 || side(i) == 2) {
            x = s[0][0] + along;
            z = s[0][1] + 0.5;
        } else {
            x = s[0][0] + 0.5;
            z = s[0][1] + along;
        }
        return new double[]{x, z};
    }

    /** Platz für Figur Nr. slot (0–5) auf einem Feld {x, z}; im Gefängnis (jailed) in der Zelle */
    public static double[] token(int i, int slot, boolean jailed) {
        double[] c = center(i);
        if (Math.floorMod(i, BoardData.SIZE) == BoardData.JAIL) {
            // Zelle (x 1–3, z 32–34, Gitter außen) bzw. „Nur zu Besuch“ auf der äußeren Reihe
            if (jailed) return new double[]{2.5 + (slot % 2 == 0 ? -0.22 : 0.22), 33.5 + ((slot / 2) % 2 == 0 ? -0.22 : 0.22)};
            return new double[]{0.7 + 0.72 * slot, 35.8};
        }
        double a = (slot % 3 - 1) * 0.8, b = (slot / 3 == 0 ? -0.7 : 0.7);
        if (corner(i)) return new double[]{c[0] + a * 1.3, c[1] + b * 1.3};
        // auf schmalen Feldern quer zur Laufrichtung staffeln
        return side(i) == 0 || side(i) == 2 ? new double[]{c[0] + a * 0.9, c[1] + b * 1.2 + 0.3 * (side(i) == 0 ? 1 : -1)}
                : new double[]{c[0] + b * 1.2 + 0.3 * (side(i) == 1 ? -1 : 1), c[1] + a * 0.9};
    }

    /** Blickrichtung (Yaw) beim Laufen über Feld i */
    public static float yaw(int i) {
        return switch (side(i)) {
            case 0 -> 90f;   // nach Westen
            case 1 -> 180f;  // nach Norden
            case 2 -> -90f;  // nach Osten
            default -> 0f;   // nach Süden
        };
    }
}
