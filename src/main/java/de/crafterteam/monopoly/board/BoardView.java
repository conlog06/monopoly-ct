package de.crafterteam.monopoly.board;

import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntConsumer;

/**
 * Alles Bewegliche auf einem Brett: Feld-Schilder, Besitzer-Markierungen, Häuser, Figuren, Würfel, Hologramme.
 * Funktioniert für das gebaute Standard-Brett und für eigene Maps (Größen skalieren mit der Feldbreite).
 */
public final class BoardView {

    public static final String TAG = "monopoly";

    private final Plugin plugin;
    private final World world;
    private final Layout layout;
    private final TextDisplay[] labels = new TextDisplay[BoardData.SIZE];
    private final Map<Integer, List<Entity>> houses = new HashMap<>();
    private final Map<Integer, BlockDisplay> owners = new HashMap<>();
    private final Map<UUID, ItemDisplay> tokens = new HashMap<>();
    private final Map<UUID, Float> tokenScale = new HashMap<>();
    private final List<Entity> misc = new ArrayList<>();
    private final Map<Long, Double> tops = new HashMap<>();
    private final double boardSize;
    private ItemDisplay dieA, dieB;
    private TextDisplay diceText, status, pot, highlightText;
    private BlockDisplay highlight;

    public BoardView(Plugin plugin, World world, Layout layout) {
        this.plugin = plugin;
        this.world = world;
        this.layout = layout;
        int[] b = layout.bounds();
        this.boardSize = Math.max(b[2] - b[0] + 1, b[3] - b[1] + 1);
    }

    public World world() {
        return world;
    }

    public Layout layout() {
        return layout;
    }

    public int floorY() {
        return layout.floorY;
    }

    private Location at(double x, double y, double z) {
        return new Location(world, x, y, z);
    }

    /** Oberkante des Bodens in Spalte (x, z) – erste feste Fläche von oben (nur rund um die Brett-Höhe) */
    public double top(double x, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        long key = ((long) bx << 32) ^ (bz & 0xffffffffL);
        Double c = tops.get(key);
        if (c != null) return c;
        double y = layout.floorY + 1;
        for (int yy = layout.floorY + 24; yy >= layout.floorY - 3; yy--) {
            Block b = world.getBlockAt(bx, yy, bz);
            if (!b.isPassable() && b.getType() != Material.BARRIER) {
                y = yy + 1;
                break;
            }
        }
        tops.put(key, y);
        return y;
    }

    /** Höchste Stelle eines Felds (für Schilder über Bauten) */
    private double fieldTop(int field) {
        int[] t = layout.tile(field);
        double max = layout.floorY + 1;
        int step = Math.max(1, (t[2] - t[0] + 1) * (t[3] - t[1] + 1) > 200 ? 2 : 1);
        for (int x = t[0]; x <= t[2]; x += step)
            for (int z = t[1]; z <= t[3]; z += step) max = Math.max(max, top(x + 0.5, z + 0.5));
        return max;
    }

    private float width(int field) {
        int[] t = layout.tile(field);
        return layout.alongX(field) ? t[2] - t[0] + 1 : t[3] - t[1] + 1;
    }

    private static float clamp(double v, double lo, double hi) {
        return (float) Math.max(lo, Math.min(hi, v));
    }

    /** Größe der Figuren (Breite eines normalen Felds) */
    private float tokenSize() {
        return clamp(width(1) * 0.3, 0.9, 3.5);
    }

    /** Spawnpunkt in der Mitte (etwas versetzt zu den Würfeln) */
    public Location spawn() {
        double[] c = layout.center();
        double off = Math.max(4, boardSize / 9);
        Location l = at(c[0], top(c[0], c[1] + off) + 0.05, c[1] + off);
        l.setYaw(180f);
        return l;
    }

    public Location fieldCenter(int field, double yOff) {
        double[] c = layout.center(field);
        return at(c[0], top(c[0], c[1]) + yOff, c[1]);
    }

    public boolean onField(Location l, int field) {
        return layout.contains(field, l.getBlockX(), l.getBlockZ()) && l.getY() > layout.floorY - 3 && l.getY() < layout.floorY + 30;
    }

    // ── Aufbau ───────────────────────────────────────────────────

    public void build() {
        if (layout.generated) {
            int[] t0 = layout.tile(0), g0 = Geometry.tile(0);
            BoardBuilder.build(world, t0[0] - g0[0], layout.floorY, t0[1] - g0[1]);
        }
        tops.clear();
    }

    public void spawnStatic() {
        clearAll();
        for (Field f : BoardData.FIELDS) {
            double[] c = layout.center(f.index());
            float scale = clamp(width(1) * 0.18, 0.55, 2.2) * (Layout.corner(f.index()) ? 1.15f : 1f);
            labels[f.index()] = text(at(c[0], fieldTop(f.index()) + 1.2 * scale / 0.55, c[1]), "", scale, true);
        }
        double[] c = layout.center();
        double ground = top(c[0], c[1]);
        float big = (float) (boardSize / 9.25);
        TextDisplay logo = text(at(c[0], ground + big * 1.5, c[1]), Msg.LOGO + "\n<mut>CrafterTeam", big, false);
        logo.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        misc.add(logo);
        status = text(at(c[0], ground + big * 0.9, c[1]), "", big * 0.32f, false);
        misc.add(status);
        double[] fp = layout.center(20);
        pot = text(at(fp[0], fieldTop(20) + 2.6, fp[1]), "", clamp(width(1) * 0.27, 0.8, 3), false);
        misc.add(pot);
        float die = (float) (boardSize / 46);
        dieA = die(at(c[0] - die * 0.9, ground + die, c[1]), die);
        dieB = die(at(c[0] + die * 0.9, ground + die, c[1]), die);
        diceText = text(at(c[0], ground + die * 2.4, c[1]), "<mut>Würfel", die * 1.25f, false);
        misc.add(dieA);
        misc.add(dieB);
        misc.add(diceText);
    }

    private float dieSize() {
        return (float) (boardSize / 46);
    }

    /** Würfel: Block-Item mit custom_model_data "monopoly_die" – mit Netzwerk-Pack ein 3D-Würfel mit Augen */
    private static ItemStack dieItem(Material m) {
        ItemStack it = new ItemStack(m);
        var meta = it.getItemMeta();
        if (meta != null) {
            var cmd = meta.getCustomModelDataComponent();
            cmd.setStrings(List.of("monopoly_die"));
            meta.setCustomModelDataComponent(cmd);
            it.setItemMeta(meta);
        }
        return it;
    }

    /**
     * Drehung, bei der Augenzahl n oben liegt (Modell: oben 1, Nord 2, Ost 3, West 4, Süd 5, unten 6).
     * Item-Displays drehen das Modell intern um 180° um Y (Ost↔West, Nord↔Süd) – das wird hier rausgerechnet.
     * Dazu eine zufällige Drehung um die Hochachse, damit die Würfel nicht immer gleich stehen.
     */
    private static Quaternionf showing(int n, float yaw) {
        return new Quaternionf().rotateY(yaw).mul(upFace(n)).rotateY((float) Math.PI);
    }

    private static Quaternionf upFace(int n) {
        float q = (float) Math.PI / 2;
        return switch (n) {
            case 2 -> new Quaternionf().rotateX(q);
            case 5 -> new Quaternionf().rotateX(-q);
            case 3 -> new Quaternionf().rotateZ(q);
            case 4 -> new Quaternionf().rotateZ(-q);
            case 6 -> new Quaternionf().rotateX(2 * q);
            default -> new Quaternionf();
        };
    }

    private ItemDisplay die(Location l, float size) {
        return world.spawn(l, ItemDisplay.class, d -> {
            d.setItemStack(dieItem(Material.WHITE_CONCRETE));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(cube(size, new Quaternionf()));
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setGlowing(true);
            d.setGlowColorOverride(Color.WHITE);
        });
    }

    private static Transformation cube(float s, Quaternionf rot) {
        return new Transformation(new Vector3f(), rot, new Vector3f(s, s, s), new Quaternionf());
    }

    private TextDisplay text(Location l, String mm, float scale, boolean background) {
        return world.spawn(l, TextDisplay.class, t -> {
            t.text(Msg.mm(mm));
            t.setBillboard(Display.Billboard.CENTER);
            t.setAlignment(TextDisplay.TextAlignment.CENTER);
            t.setShadowed(true);
            t.setLineWidth(240);
            t.setBackgroundColor(background ? Color.fromARGB(140, 10, 10, 12) : Color.fromARGB(90, 10, 10, 12));
            t.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale, scale, scale), new Quaternionf()));
            t.setViewRange((float) Math.max(0.6, boardSize / 60.0));
            t.setPersistent(false);
            t.addScoreboardTag(TAG);
        });
    }

    // ── Zustand ──────────────────────────────────────────────────

    private final Map<Object, String> lastText = new HashMap<>();

    /** Text nur setzen, wenn er sich geändert hat (spart Pakete an alle Spieler) */
    private void setText(TextDisplay t, String mm) {
        if (t == null || !t.isValid()) return;
        if (mm.equals(lastText.get(t.getUniqueId()))) return;
        lastText.put(t.getUniqueId(), mm);
        t.text(Msg.mm(mm));
    }

    public void label(int field, String mm) {
        setText(labels[field], mm);
    }

    public void status(String mm) {
        setText(status, mm);
    }

    public void pot(String mm) {
        setText(pot, mm);
    }

    /** Besitzer markieren (null = frei). Standard-Brett: Blöcke einfärben, Maps: farbige Platte auf der Außenkante */
    public void owner(int field, Material color) {
        if (layout.generated) {
            int[] t0 = layout.tile(0), g0 = Geometry.tile(0);
            BoardBuilder.owner(world, t0[0] - g0[0], layout.floorY, t0[1] - g0[1], field, color);
            return;
        }
        BlockDisplay old = owners.remove(field);
        if (old != null) old.remove();
        if (color == null) return;
        double[] s = layout.ownerStrip(field);
        float sx = (float) s[2], sz = (float) s[3];
        owners.put(field, world.spawn(at(s[0], layout.floorY + 1.01, s[1]), BlockDisplay.class, d -> {
            d.setBlock(color.createBlockData());
            d.setTransformation(new Transformation(new Vector3f(-sx / 2, 0, -sz / 2), new Quaternionf(), new Vector3f(sx, 0.12f, sz), new Quaternionf()));
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
        }));
    }

    /** 0–4 Häuser, 5 = Hotel, 6 = Wolkenkratzer (Mega) */
    private static final Material[] DEFAULT_SKIN = {Material.LIME_CONCRETE, Material.GREEN_TERRACOTTA, Material.RED_CONCRETE, Material.RED_TERRACOTTA};

    public void houses(int field, int count) {
        houses(field, count, DEFAULT_SKIN);
    }

    /** @param skin Wand Haus, Dach Haus, Wand Hotel, Dach Hotel */
    public void houses(int field, int count, Material[] skin) {
        if (skin == null || skin.length < 4) skin = DEFAULT_SKIN;
        List<Entity> old = houses.remove(field);
        if (old != null) for (Entity e : old) e.remove();
        if (count <= 0) return;
        List<Entity> list = new ArrayList<>();
        float w = width(field), s = clamp(w * 0.17, 0.5, 2.2);
        boolean ax = layout.alongX(field);
        double[] h = layout.house(field, 4);
        Location base = at(h[0], top(h[0], h[1]), h[1]);
        if (count >= 6) {
            // Wolkenkratzer: Glasturm mit Dach und Antenne
            float f = s * 1.3f, height = s * 5f;
            list.add(building(base, Material.LIGHT_BLUE_STAINED_GLASS, f, height, f));
            list.add(building(base.clone().add(0, height * 0.02, 0), Material.GRAY_CONCRETE, f * 0.55f, height * 0.97f, f * 0.55f));
            list.add(building(base.clone().add(0, height, 0), Material.WHITE_CONCRETE, f * 1.05f, s * 0.15f, f * 1.05f));
            list.add(building(base.clone().add(0, height + s * 0.15, 0), Material.LIGHTNING_ROD, s * 0.3f, s * 1.2f, s * 0.3f));
        } else if (count == 5) {
            // Hotel: langer roter Bau mit Satteldach
            float along = w * 0.6f, depth = s * 1.4f, height = s * 1.4f;
            list.add(building(base, skin[2], ax ? along : depth, height, ax ? depth : along));
            list.add(roof(base.clone().add(0, height, 0), skin[3], depth, along, ax));
        } else {
            for (int n = 0; n < count; n++) {
                double[] p = layout.house(field, n);
                Location l = at(p[0], top(p[0], p[1]), p[1]);
                list.add(building(l, skin[0], s, s * 0.8f, s));
                list.add(roof(l.clone().add(0, s * 0.8, 0), skin[1], s, s, ax));
            }
        }
        houses.put(field, list);
    }

    private BlockDisplay building(Location l, Material m, float sx, float sy, float sz) {
        return world.spawn(l, BlockDisplay.class, d -> {
            d.setBlock(m.createBlockData());
            d.setTransformation(new Transformation(new Vector3f(-sx / 2, 0, -sz / 2), new Quaternionf(), new Vector3f(sx, sy, sz), new Quaternionf()));
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
        });
    }

    /** Satteldach: um 45° gedrehter Quader, untere Hälfte steckt im Haus. First entlang der Laufrichtung. */
    private BlockDisplay roof(Location l, Material m, float width, float length, boolean ridgeAlongX) {
        float side = (float) (width / Math.sqrt(2));
        Quaternionf rot = ridgeAlongX ? new Quaternionf().rotateX((float) Math.PI / 4) : new Quaternionf().rotateZ((float) Math.PI / 4);
        Vector3f scale = ridgeAlongX ? new Vector3f(length, side, side) : new Vector3f(side, side, length);
        Vector3f half = new Vector3f(scale).mul(0.5f);
        rot.transform(half);
        Vector3f translation = new Vector3f(half).negate();
        return world.spawn(l, BlockDisplay.class, d -> {
            d.setBlock(m.createBlockData());
            d.setTransformation(new Transformation(translation, rot, scale, new Quaternionf()));
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
        });
    }

    // ── Figuren ──────────────────────────────────────────────────

    private Location tokenAt(int field, int slot, boolean jailed, double lift) {
        double[] p = layout.token(field, slot, jailed);
        float size = tokenSize();
        Location l = at(p[0], top(p[0], p[1]) + 0.5 * size + lift, p[1]);
        l.setYaw(layout.yaw(field));
        return l;
    }

    public void token(UUID id, ItemStack item, Color glow, int field, int slot, boolean jailed) {
        removeToken(id);
        float size = tokenSize();
        ItemDisplay d = world.spawn(tokenAt(field, slot, jailed, 0), ItemDisplay.class, e -> {
            e.setItemStack(item);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size, size, size), new Quaternionf()));
            e.setBillboard(Display.Billboard.VERTICAL);
            e.setGlowing(true);
            e.setGlowColorOverride(glow);
            e.setTeleportDuration(3);
            e.setViewRange((float) Math.max(1, boardSize / 50.0));
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
        });
        tokens.put(id, d);
        tokenScale.put(id, size);
    }

    public org.bukkit.entity.Entity tokenEntity(UUID id) {
        ItemDisplay d = tokens.get(id);
        return d != null && d.isValid() ? d : null;
    }

    public void removeToken(UUID id) {
        ItemDisplay d = tokens.remove(id);
        tokenScale.remove(id);
        if (d != null) d.remove();
    }

    public Location tokenLocation(UUID id) {
        ItemDisplay d = tokens.get(id);
        return d == null || !d.isValid() ? null : d.getLocation();
    }

    public void place(UUID id, int field, int slot, boolean jailed) {
        ItemDisplay d = tokens.get(id);
        if (d == null || !d.isValid()) return;
        d.setTeleportDuration(6);
        d.teleport(tokenAt(field, slot, jailed, 0));
    }

    private final Map<UUID, Particle> trails = new HashMap<>();

    /** Lauf-Spur einer Figur (null = keine) */
    public void trail(UUID id, Particle p) {
        if (p == null) trails.remove(id);
        else trails.put(id, p);
    }

    private void trailAt(UUID id, Location l) {
        Particle p = trails.get(id);
        if (p == null) return;
        double sp = Math.max(0.2, tokenSize() * 0.3);
        world.spawnParticle(p, l, p == Particle.NOTE || p == Particle.HEART ? 2 : 8, sp, sp * 0.5, sp, 0.01);
    }

    /** Schneefall über dem Brett (Winter-Event) */
    public void snow() {
        int[] b = layout.bounds();
        double cx = (b[0] + b[2]) / 2.0 + 0.5, cz = (b[1] + b[3]) / 2.0 + 0.5;
        double rx = (b[2] - b[0]) / 2.0, rz = (b[3] - b[1]) / 2.0;
        int n = (int) Math.min(160, Math.max(40, rx * rz / 10));
        world.spawnParticle(Particle.SNOWFLAKE, cx, floorY() + 14, cz, n, rx * 0.6, 5, rz * 0.6, 0.02);
    }

    /** Figur Feld für Feld laufen lassen (vorwärts oder rückwärts) – je Schritt ein Hüpfer. */
    public void walk(UUID id, int from, int steps, int slot, IntConsumer onStep, Runnable done) {
        ItemDisplay d = tokens.get(id);
        int dir = steps >= 0 ? 1 : -1;
        int total = Math.abs(steps);
        if (d == null || !d.isValid() || total == 0) {
            for (int k = 1; k <= total; k++) onStep.accept(Math.floorMod(from + dir * k, BoardData.SIZE));
            done.run();
            return;
        }
        int ticksPerStep = total > 12 ? 4 : 6;
        double hop = 0.8 * tokenSize();
        new BukkitRunnable() {
            int k = 0;
            boolean up = true;

            @Override
            public void run() {
                if (!d.isValid()) {
                    cancel();
                    for (int j = k + 1; j <= total; j++) onStep.accept(Math.floorMod(from + dir * j, BoardData.SIZE));
                    done.run();
                    return;
                }
                int next = Math.floorMod(from + dir * (k + 1), BoardData.SIZE);
                Location target = tokenAt(next, slot, false, 0);
                if (up) {
                    Location cur = tokenAt(Math.floorMod(from + dir * k, BoardData.SIZE), slot, false, 0);
                    Location mid = at((cur.getX() + target.getX()) / 2, Math.max(cur.getY(), target.getY()) + hop, (cur.getZ() + target.getZ()) / 2);
                    mid.setYaw(target.getYaw());
                    d.setTeleportDuration(ticksPerStep / 2);
                    d.teleport(mid);
                    trailAt(id, mid);
                    up = false;
                    return;
                }
                d.setTeleportDuration(ticksPerStep / 2);
                d.teleport(target);
                trailAt(id, target);
                world.playSound(target, Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.4f + 0.04f * k);
                up = true;
                k++;
                onStep.accept(next);
                if (k >= total) {
                    cancel();
                    world.spawnParticle(Particle.HAPPY_VILLAGER, target, 8, 0.3, 0.2, 0.3);
                    Bukkit.getScheduler().runTaskLater(plugin, done, 4L);
                }
            }
        }.runTaskTimer(plugin, 1L, Math.max(1, ticksPerStep / 2));
    }

    /** Figur fliegt direkt auf ein Feld (Karten, Gefängnis, Teleport) */
    public void jump(UUID id, int field, int slot, boolean jailed, Runnable done) {
        ItemDisplay d = tokens.get(id);
        if (d == null || !d.isValid()) {
            done.run();
            return;
        }
        double lift = Math.max(3, tokenSize() * 3);
        d.setTeleportDuration(8);
        d.teleport(d.getLocation().clone().add(0, lift, 0));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!d.isValid()) {
                done.run();
                return;
            }
            d.setTeleportDuration(14);
            d.teleport(tokenAt(field, slot, jailed, lift));
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Location l = tokenAt(field, slot, jailed, 0);
                d.setTeleportDuration(8);
                d.teleport(l);
                world.playSound(l, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.3f);
                Bukkit.getScheduler().runTaskLater(plugin, done, 9L);
            }, 15L);
        }, 9L);
    }

    // ── Würfel ───────────────────────────────────────────────────

    /** Augenzahl als Text (die ⚀–⚅-Zeichen hat die Minecraft-Schrift nicht → wurden zu Kästchen) */
    public static String face(int n) {
        return n >= 1 && n <= 6 ? String.valueOf(n) : "?";
    }

    private Location centerLoc() {
        double[] c = layout.center();
        return at(c[0], top(c[0], c[1]), c[1]);
    }

    /** Würfel-Animation; danach steht das Ergebnis über den Würfeln */
    public void roll(int a, int b, String extra, Material color, Runnable done) {
        Location c = centerLoc();
        float size = dieSize();
        for (ItemDisplay d : new ItemDisplay[]{dieA, dieB}) if (d != null && d.isValid()) d.setItemStack(dieItem(color));
        world.playSound(c, Sound.BLOCK_BAMBOO_WOOD_HIT, 1f, 0.8f);
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                ThreadLocalRandom r = ThreadLocalRandom.current();
                if (t < 6) {
                    for (ItemDisplay d : new ItemDisplay[]{dieA, dieB}) {
                        if (d == null || !d.isValid()) continue;
                        d.setInterpolationDelay(0);
                        d.setInterpolationDuration(3);
                        d.setTransformation(cube(size, new Quaternionf().rotateXYZ(r.nextFloat() * 6.28f, r.nextFloat() * 6.28f, r.nextFloat() * 6.28f)));
                    }
                    if (diceText != null && diceText.isValid())
                        diceText.text(Msg.mm("<mut>" + face(r.nextInt(1, 7)) + " + " + face(r.nextInt(1, 7))));
                    world.playSound(c, Sound.BLOCK_BAMBOO_WOOD_HIT, 0.7f, 1.2f + t * 0.1f);
                    t++;
                    return;
                }
                cancel();
                int k = 0;
                for (ItemDisplay d : new ItemDisplay[]{dieA, dieB}) {
                    int value = k++ == 0 ? a : b;
                    if (d == null || !d.isValid()) continue;
                    d.setInterpolationDelay(0);
                    d.setInterpolationDuration(4);
                    d.setTransformation(cube(size, showing(value, (r.nextInt(4) * 90 + r.nextInt(-20, 21)) * (float) Math.PI / 180f)));
                }
                if (diceText != null && diceText.isValid())
                    diceText.text(Msg.mm("<acc><bold>" + face(a) + " <mut>+</mut> " + face(b) + "</bold> <txt>= " + (a + b) + (extra == null ? "" : "  " + extra)));
                world.playSound(c, Sound.BLOCK_NOTE_BLOCK_BELL, 0.9f, 1.6f);
                done.run();
            }
        }.runTaskTimer(plugin, 0L, 3L);
    }

    public void diceText(String mm) {
        if (diceText != null && diceText.isValid()) diceText.text(Msg.mm(mm));
    }

    // ── Bestenlisten ─────────────────────────────────────────────

    private TextDisplay boardLeft, boardRight;

    public void leaderboards(String left, String right) {
        double[] c = layout.center();
        double off = Math.max(4, boardSize / 9);
        float scale = clamp(boardSize / 60.0, 0.7, 2.5);
        if (boardLeft == null || !boardLeft.isValid()) {
            boardLeft = text(at(c[0] - off * 1.1, top(c[0] - off * 1.1, c[1] + off * 0.7) + 2.2 * scale, c[1] + off * 0.7), "", scale, true);
            misc.add(boardLeft);
        }
        if (boardRight == null || !boardRight.isValid()) {
            boardRight = text(at(c[0] + off * 1.1, top(c[0] + off * 1.1, c[1] + off * 0.7) + 2.2 * scale, c[1] + off * 0.7), "", scale, true);
            misc.add(boardRight);
        }
        boardLeft.text(Msg.mm(left));
        boardRight.text(Msg.mm(right));
    }

    // ── Minigame-Markierung ──────────────────────────────────────

    public void highlight(int field) {
        unhighlight();
        double[] c = layout.center(field);
        int[] t = layout.tile(field);
        float sx = t[2] - t[0] + 1, sz = t[3] - t[1] + 1;
        highlight = world.spawn(at(t[0], layout.floorY + 1.02, t[1]), BlockDisplay.class, d -> {
            d.setBlock(Material.LIME_STAINED_GLASS.createBlockData());
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(sx, 0.1f, sz), new Quaternionf()));
            d.setGlowing(true);
            d.setGlowColorOverride(Color.LIME);
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
        });
        highlightText = text(at(c[0], fieldTop(field) + 2.6, c[1]), "<ok><bold>▼ ZIEL ▼", clamp(width(1) * 0.5, 1.6, 4), false);
    }

    public void unhighlight() {
        if (highlight != null) highlight.remove();
        if (highlightText != null) highlightText.remove();
        highlight = null;
        highlightText = null;
    }

    // ── Aufräumen ────────────────────────────────────────────────

    /** Figuren, Häuser, Besitz und Markierungen weg (Schilder bleiben) */
    public void resetGame() {
        for (UUID id : new ArrayList<>(tokens.keySet())) removeToken(id);
        for (int f : new ArrayList<>(houses.keySet())) houses(f, 0);
        for (Field f : BoardData.FIELDS) if (f.type().ownable()) owner(f.index(), null);
        unhighlight();
        pot("");
    }

    public void clearAll() {
        resetGame();
        for (int i = 0; i < labels.length; i++) {
            if (labels[i] != null) labels[i].remove();
            labels[i] = null;
        }
        for (Entity e : misc) e.remove();
        misc.clear();
        // Reste nach Absturz/Neustart
        double r = boardSize / 2 + 12;
        for (Entity e : world.getNearbyEntities(centerLoc(), r, 60, r))
            if (e.getScoreboardTags().contains(TAG)) e.remove();
    }
}
