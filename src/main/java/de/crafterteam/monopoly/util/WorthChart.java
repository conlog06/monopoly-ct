package de.crafterteam.monopoly.util;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.map.MinecraftFont;

import java.awt.Color;
import java.util.List;

/** Karte (Map-Item) mit dem Vermögensverlauf aller Konten über die Runden. */
public final class WorthChart extends MapRenderer {

    /** eine Linie: Farbe + Werte je Runde */
    public record Line(Color color, List<Long> values) {
    }

    private final String title;
    private final List<Line> lines;
    private boolean drawn;

    private WorthChart(String title, List<Line> lines) {
        super(false);
        this.title = title;
        this.lines = lines;
    }

    public static ItemStack item(World world, String title, List<Line> lines, String name, List<String> lore) {
        MapView view = Bukkit.createMap(world);
        for (MapRenderer r : view.getRenderers()) view.removeRenderer(r);
        view.setTrackingPosition(false);
        view.setUnlimitedTracking(false);
        view.addRenderer(new WorthChart(title, lines));
        ItemStack it = Items.make(Material.FILLED_MAP, "chart", name, lore);
        if (it.getItemMeta() instanceof MapMeta m) {
            m.setMapView(view);
            it.setItemMeta(m);
        }
        return it;
    }

    @Override
    public void render(MapView map, MapCanvas c, Player player) {
        if (drawn) return;
        drawn = true;
        Color bg = new Color(245, 240, 225), grid = new Color(210, 200, 180), axis = new Color(90, 80, 70);
        for (int x = 0; x < 128; x++) for (int y = 0; y < 128; y++) c.setPixelColor(x, y, bg);
        c.drawText(4, 3, MinecraftFont.Font, title);
        int x0 = 6, x1 = 122, y0 = 118, y1 = 16;
        long max = 1;
        int rounds = 1;
        for (Line l : lines) {
            rounds = Math.max(rounds, l.values().size());
            for (long v : l.values()) max = Math.max(max, v);
        }
        for (int k = 1; k <= 3; k++) {
            int gy = y0 - (y0 - y1) * k / 4;
            for (int x = x0; x <= x1; x += 2) c.setPixelColor(x, gy, grid);
        }
        for (int x = x0; x <= x1; x++) c.setPixelColor(x, y0, axis);
        for (int y = y1; y <= y0; y++) c.setPixelColor(x0, y, axis);
        for (Line l : lines) {
            List<Long> v = l.values();
            if (v.isEmpty()) continue;
            int px = -1, py = -1;
            for (int i = 0; i < v.size(); i++) {
                int x = rounds <= 1 ? x0 : x0 + (x1 - x0) * i / (rounds - 1);
                int y = y0 - (int) ((y0 - y1) * Math.max(0, v.get(i)) / max);
                if (px >= 0) line(c, px, py, x, y, l.color());
                else c.setPixelColor(x, y, l.color());
                px = x;
                py = y;
            }
        }
    }

    private static void line(MapCanvas c, int x0, int y0, int x1, int y1, Color col) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx + dy;
        while (true) {
            c.setPixelColor(x0, y0, col);
            if (y0 + 1 < 128) c.setPixelColor(x0, y0 + 1, col);
            if (x0 == x1 && y0 == y1) break;
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x0 += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y0 += sy;
            }
        }
    }
}
