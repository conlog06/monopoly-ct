package de.crafterteam.monopoly.board;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.Rail;

/** Baut ein Brett aus Blöcken (Felder, Farbleisten, Ecken, Rahmen, Mittelfläche). */
public final class BoardBuilder {

    public static final Material BASE = Material.WHITE_CONCRETE;
    public static final Material CENTER_FLOOR = Material.GREEN_TERRACOTTA;

    private BoardBuilder() {
    }

    /** @param ox,oy,oz Ecke 0/0 des Bretts, oy = Höhe der Spielfläche */
    public static void build(World w, int ox, int oy, int oz) {
        int s = Geometry.SIZE;
        // aufräumen
        for (int x = -5; x <= s + 4; x++)
            for (int z = -5; z <= s + 4; z++)
                for (int y = oy - 1; y <= oy + 12; y++) {
                    Block b = w.getBlockAt(ox + x, y, oz + z);
                    if (!b.getType().isAir()) b.setType(Material.AIR, false);
                }
        // Rahmen + Rand
        for (int x = -4; x <= s + 3; x++)
            for (int z = -4; z <= s + 3; z++) {
                boolean inside = x >= 0 && z >= 0 && x < s && z < s;
                if (inside) continue;
                boolean edge = x == -1 || z == -1 || x == s || z == s;
                set(w, ox + x, oy, oz + z, edge ? Material.GOLD_BLOCK : Material.POLISHED_BLACKSTONE);
                set(w, ox + x, oy - 1, oz + z, Material.BLACKSTONE);
                if (x == -4 || z == -4 || x == s + 3 || z == s + 3)
                    for (int y = 1; y <= 12; y++) set(w, ox + x, oy + y, oz + z, Material.BARRIER);
            }
        // Mittelfläche
        for (int x = 5; x < s - 5; x++)
            for (int z = 5; z < s - 5; z++) {
                set(w, ox + x, oy, oz + z, CENTER_FLOOR);
                set(w, ox + x, oy - 1, oz + z, Material.STONE);
            }
        // Würfel-Podest
        int c = s / 2;
        for (int x = c - 1; x <= c + 1; x++)
            for (int z = c - 1; z <= c + 1; z++) set(w, ox + x, oy, oz + z, Material.POLISHED_DIORITE);
        // Felder
        for (Field f : BoardData.FIELDS) field(w, ox, oy, oz, f);
    }

    private static void field(World w, int ox, int oy, int oz, Field f) {
        int[] t = Geometry.tile(f.index());
        Material base = switch (f.type()) {
            case GO -> Material.LIME_CONCRETE;
            case JAIL -> Material.LIGHT_GRAY_CONCRETE;
            case FREE_PARKING -> Material.LIGHT_BLUE_CONCRETE;
            case GO_TO_JAIL -> Material.RED_CONCRETE;
            default -> BASE;
        };
        for (int x = t[0]; x <= t[2]; x++)
            for (int z = t[1]; z <= t[3]; z++) {
                set(w, ox + x, oy, oz + z, base);
                set(w, ox + x, oy - 1, oz + z, Material.STONE);
            }
        double[] c = Geometry.center(f.index());
        int cx = ox + (int) Math.floor(c[0]), cz = oz + (int) Math.floor(c[1]);
        switch (f.type()) {
            case PROPERTY, RAILROAD, UTILITY -> {
                for (int[] b : Geometry.strip(f.index())) set(w, ox + b[0], oy, oz + b[1], f.group().block);
                if (f.type() == FieldType.RAILROAD) {
                    BlockData rail = Material.RAIL.createBlockData();
                    if (rail instanceof Rail r)
                        r.setShape(Geometry.side(f.index()) % 2 == 0 ? Rail.Shape.NORTH_SOUTH : Rail.Shape.EAST_WEST);
                    w.getBlockAt(cx, oy + 1, cz).setBlockData(rail, false);
                } else if (f.type() == FieldType.UTILITY) {
                    set(w, cx, oy + 1, cz, f.index() == 12 ? Material.REDSTONE_TORCH : Material.CAULDRON);
                }
            }
            case CHANCE -> set(w, cx, oy, cz, Material.ORANGE_GLAZED_TERRACOTTA);
            case CHEST -> {
                BlockData chest = Material.CHEST.createBlockData();
                if (chest instanceof Directional d) d.setFacing(outward(f.index()));
                w.getBlockAt(cx, oy + 1, cz).setBlockData(chest, false);
            }
            case TAX -> set(w, cx, oy, cz, Material.GOLD_BLOCK);
            case JAIL -> {
                // Zelle 3×3 mit Gittern, Mitte frei
                for (int x = 1; x <= 3; x++)
                    for (int z = 32; z <= 34; z++) {
                        set(w, ox + x, oy, oz + z, Material.POLISHED_ANDESITE);
                        if (x == 2 && z == 33) continue;
                        set(w, ox + x, oy + 1, oz + z, Material.IRON_BARS);
                    }
                for (int x = 1; x <= 3; x++)
                    for (int z = 32; z <= 34; z++) {
                        Block b = w.getBlockAt(ox + x, oy + 1, oz + z);
                        if (b.getBlockData() instanceof MultipleFacing mf) {
                            for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST})
                                mf.setFace(face, b.getRelative(face).getType() == Material.IRON_BARS);
                            b.setBlockData(mf, false);
                        }
                    }
            }
            case GO -> {
                for (int k = 0; k < 3; k++) set(w, ox + 33 + k, oy, oz + 34, Material.YELLOW_CONCRETE);
                set(w, ox + 33, oy, oz + 33, Material.YELLOW_CONCRETE);
                set(w, ox + 33, oy, oz + 35, Material.YELLOW_CONCRETE);
            }
            case FREE_PARKING -> set(w, cx, oy, cz, Material.EMERALD_BLOCK);
            default -> {
            }
        }
    }

    /** Färbt die Besitzer-Reihe eines Felds (null = frei) */
    public static void owner(World w, int ox, int oy, int oz, int field, Material color) {
        for (int[] b : Geometry.ownerRow(field)) set(w, ox + b[0], oy, oz + b[1], color == null ? BASE : color);
    }

    private static BlockFace outward(int i) {
        return switch (Geometry.side(i)) {
            case 0 -> BlockFace.SOUTH;
            case 1 -> BlockFace.WEST;
            case 2 -> BlockFace.NORTH;
            default -> BlockFace.EAST;
        };
    }

    private static void set(World w, int x, int y, int z, Material m) {
        Block b = w.getBlockAt(x, y, z);
        if (b.getType() != m) b.setType(m, false);
    }
}
