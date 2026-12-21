package de.crafterteam.monopoly.board;

import org.bukkit.configuration.file.YamlConfiguration;

import java.util.List;

/**
 * Lage der 40 Felder in der Welt (absolute Blockkoordinaten).
 * Entweder das automatisch gebaute Brett ({@link #generated}) oder eine Map mit layout.yml ({@link #load}).
 * <p>
 * Seite = Feld / 10 (Los-Ecke bis vor Gefängnis = Seite 0 …). Für jede Seite gibt es die Richtung zur Brettmitte („inward“).
 */
public final class Layout {

    public final String name;
    public final int floorY;
    public final boolean generated;
    private final int[][] tiles;
    private final int[][] inward;
    private final double centerX, centerZ;

    private Layout(String name, int floorY, boolean generated, int[][] tiles, int[][] inward) {
        this.name = name;
        this.floorY = floorY;
        this.generated = generated;
        this.tiles = tiles;
        this.inward = inward;
        int[] b = bounds();
        this.centerX = (b[0] + b[2] + 1) / 2.0;
        this.centerZ = (b[1] + b[3] + 1) / 2.0;
    }

    /** Automatisch gebautes Brett mit Ecke 0/0 bei (ox, oz) und Spielfläche auf Höhe oy */
    public static Layout generated(int ox, int oy, int oz) {
        int[][] t = new int[BoardData.SIZE][];
        for (int i = 0; i < BoardData.SIZE; i++) {
            int[] l = Geometry.tile(i);
            t[i] = new int[]{ox + l[0], oz + l[1], ox + l[2], oz + l[3]};
        }
        // Süd → nach Norden, West → nach Osten, Nord → nach Süden, Ost → nach Westen
        return new Layout("Standard", oy, true, t, new int[][]{{0, -1}, {1, 0}, {0, 1}, {-1, 0}});
    }

    /** Aus layout.yml – null bei Fehler (Grund in error[0]) */
    public static Layout load(YamlConfiguration y, String[] error) {
        List<?> fields = y.getList("fields");
        List<String> in = y.getStringList("inward");
        if (fields == null || fields.size() != BoardData.SIZE) {
            error[0] = "fields braucht genau 40 Einträge";
            return null;
        }
        if (in.size() != 4) {
            error[0] = "inward braucht 4 Richtungen (+x, -x, +z, -z)";
            return null;
        }
        int[][] t = new int[BoardData.SIZE][];
        for (int i = 0; i < BoardData.SIZE; i++) {
            Object o = fields.get(i);
            if (!(o instanceof List<?> l) || l.size() != 4) {
                error[0] = "Feld " + i + " braucht [x0, z0, x1, z1]";
                return null;
            }
            int a = ((Number) l.get(0)).intValue(), b = ((Number) l.get(1)).intValue(), c = ((Number) l.get(2)).intValue(), d = ((Number) l.get(3)).intValue();
            t[i] = new int[]{Math.min(a, c), Math.min(b, d), Math.max(a, c), Math.max(b, d)};
        }
        int[][] dir = new int[4][];
        for (int s = 0; s < 4; s++) {
            dir[s] = switch (in.get(s).trim().toLowerCase(java.util.Locale.ROOT)) {
                case "+x" -> new int[]{1, 0};
                case "-x" -> new int[]{-1, 0};
                case "+z" -> new int[]{0, 1};
                case "-z" -> new int[]{0, -1};
                default -> null;
            };
            if (dir[s] == null) {
                error[0] = "inward[" + s + "] muss +x, -x, +z oder -z sein";
                return null;
            }
        }
        return new Layout(y.getString("name", "Map"), y.getInt("floor-y", 64), false, t, dir);
    }

    // ── Geometrie ────────────────────────────────────────────────

    /** {x0, z0, x1, z1} inklusive */
    public int[] tile(int i) {
        return tiles[Math.floorMod(i, BoardData.SIZE)];
    }

    public static boolean corner(int i) {
        return Math.floorMod(i, BoardData.SIZE) % 10 == 0;
    }

    public static int side(int i) {
        return Math.floorMod(i, BoardData.SIZE) / 10;
    }

    /** Richtung zur Brettmitte {dx, dz} */
    public int[] inward(int i) {
        return inward[side(i)];
    }

    public double[] center(int i) {
        int[] t = tile(i);
        return new double[]{(t[0] + t[2] + 1) / 2.0, (t[1] + t[3] + 1) / 2.0};
    }

    public double[] center() {
        return new double[]{centerX, centerZ};
    }

    /** {minX, minZ, maxX, maxZ} des ganzen Bretts */
    public int[] bounds() {
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (int[] t : tiles) {
            b[0] = Math.min(b[0], t[0]);
            b[1] = Math.min(b[1], t[1]);
            b[2] = Math.max(b[2], t[2]);
            b[3] = Math.max(b[3], t[3]);
        }
        return b;
    }

    /** Breite quer zur Laufrichtung, Tiefe Richtung Mitte */
    private double[] dims(int i) {
        int[] t = tile(i);
        double sx = t[2] - t[0] + 1, sz = t[3] - t[1] + 1;
        return inward(i)[0] != 0 ? new double[]{sz, sx} : new double[]{sx, sz};
    }

    /** Punkt im Feld: along = quer (−0.5…0.5), depth = Richtung Mitte (−0.5 außen … 0.5 innen) */
    private double[] point(int i, double along, double depth) {
        double[] c = center(i), d = dims(i);
        int[] in = inward(i);
        // quer = Richtung um 90° gedreht
        double ax = -in[1], az = in[0];
        return new double[]{c[0] + ax * along * d[0] + in[0] * depth * d[1], c[1] + az * along * d[0] + in[1] * depth * d[1]};
    }

    /** Hausposition n (0–3), n = 4 → Hotel; auf der inneren Kante */
    public double[] house(int i, int n) {
        double along = n >= 4 ? 0 : -0.36 + n * 0.24;
        return point(i, along, generated ? 0.4 : 0.42);
    }

    /** Ausdehnung eines Hauses/Hotels quer {quer, tief} */
    public double houseSpan(int i) {
        return dims(i)[0];
    }

    public boolean alongX(int i) {
        return inward(i)[0] == 0;
    }

    /** Besitzer-Markierung: Mittelpunkt + Größe {x, z, sizeX, sizeZ} der äußersten Reihe */
    public double[] ownerStrip(int i) {
        double[] p = point(i, 0, -0.5 + 0.5 / dims(i)[1]);
        double w = dims(i)[0];
        return alongX(i) ? new double[]{p[0], p[1], w, 1} : new double[]{p[0], p[1], 1, w};
    }

    /** Platz für Figur Nr. slot (0–5) */
    public double[] token(int i, int slot, boolean jailed) {
        int idx = Math.floorMod(i, BoardData.SIZE);
        if (generated) {
            double[] l = Geometry.token(idx, slot, jailed);
            int[] t0 = tile(0), g0 = Geometry.tile(0);
            return new double[]{l[0] + t0[0] - g0[0], l[1] + t0[1] - g0[1]};
        }
        double a = (slot % 3 - 1) * 0.27, b = (slot / 3 == 0 ? -0.14 : 0.08);
        if (idx == BoardData.JAIL) {
            // im Gefängnis: zur Brettmitte hin, „nur zu Besuch“: außen
            return jailed ? point(idx, (slot % 3 - 1) * 0.15, 0.22 + (slot / 3) * 0.1) : point(idx, a, -0.32 + (slot / 3) * 0.1);
        }
        return point(idx, a, corner(idx) ? b : b - 0.05);
    }

    /** Blickrichtung beim Laufen über Feld i (Richtung zum nächsten Feld) */
    public float yaw(int i) {
        double[] a = center(i), b = center(i + 1);
        double dx = b[0] - a[0], dz = b[1] - a[1];
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /** Ist der Block (x, z) auf Feld i? */
    public boolean contains(int i, int x, int z) {
        int[] t = tile(i);
        return x >= t[0] && x <= t[2] && z >= t[1] && z <= t[3];
    }
}
