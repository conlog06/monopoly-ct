package de.crafterteam.monopoly.board;

import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Alles Bewegliche auf einem Brett: Feld-Schilder, Häuser, Figuren, Würfel, Hologramme. */
public final class BoardView {

    public static final String TAG = "monopoly";

    private final Plugin plugin;
    private final World world;
    private final int ox, oy, oz;
    private final TextDisplay[] labels = new TextDisplay[BoardData.SIZE];
    private final Map<Integer, List<Entity>> houses = new HashMap<>();
    private final Map<UUID, ItemDisplay> tokens = new HashMap<>();
    private final List<Entity> misc = new ArrayList<>();
    private BlockDisplay dieA, dieB;
    private TextDisplay diceText, status, pot, highlightText;
    private BlockDisplay highlight;

    public BoardView(Plugin plugin, World world, int ox, int oy, int oz) {
        this.plugin = plugin;
        this.world = world;
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
    }

    public World world() {
        return world;
    }

    public Location at(double x, double yOff, double z) {
        return new Location(world, ox + x, oy + yOff, oz + z);
    }

    /** Spawnpunkt in der Mitte (etwas südlich der Würfel, Blick nach Norden) */
    public Location spawn() {
        Location l = at(Geometry.CENTER, 1.05, Geometry.CENTER + 4);
        l.setYaw(180f);
        return l;
    }

    public Location fieldCenter(int field, double yOff) {
        double[] c = Geometry.center(field);
        return at(c[0], yOff, c[1]);
    }

    public int[] origin() {
        return new int[]{ox, oy, oz};
    }

    /** Ist (x, z) auf Feld i? */
    public boolean onField(Location l, int field) {
        int[] t = Geometry.tile(field);
        int x = l.getBlockX() - ox, z = l.getBlockZ() - oz;
        return x >= t[0] && x <= t[2] && z >= t[1] && z <= t[3] && Math.abs(l.getY() - oy) < 3;
    }

    // ── Aufbau ───────────────────────────────────────────────────

    public void build() {
        BoardBuilder.build(world, ox, oy, oz);
    }

    public void spawnStatic() {
        clearAll();
        for (Field f : BoardData.FIELDS) {
            double[] c = Geometry.center(f.index());
            labels[f.index()] = text(at(c[0], Geometry.corner(f.index()) ? 2.6 : 2.2, c[1]), "", 0.55f, true);
        }
        TextDisplay logo = text(at(Geometry.CENTER, 7, Geometry.CENTER), Msg.LOGO + "\n<mut>CrafterTeam", 4f, false);
        logo.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        misc.add(logo);
        status = text(at(Geometry.CENTER, 4.6, Geometry.CENTER), "", 1.3f, false);
        misc.add(status);
        double[] fp = Geometry.center(20);
        pot = text(at(fp[0], 3.6, fp[1]), "", 0.8f, false);
        misc.add(pot);
        dieA = die(at(Geometry.CENTER - 0.7, 1.6, Geometry.CENTER));
        dieB = die(at(Geometry.CENTER + 0.7, 1.6, Geometry.CENTER));
        diceText = text(at(Geometry.CENTER, 2.6, Geometry.CENTER), "<mut>Würfel", 1f, false);
        misc.add(dieA);
        misc.add(dieB);
        misc.add(diceText);
    }

    private BlockDisplay die(Location l) {
        return world.spawn(l, BlockDisplay.class, d -> {
            d.setBlock(Material.WHITE_CONCRETE.createBlockData());
            d.setTransformation(cube(0.8f, new Quaternionf()));
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setGlowing(true);
            d.setGlowColorOverride(Color.WHITE);
        });
    }

    private static Transformation cube(float s, Quaternionf rot) {
        return new Transformation(new Vector3f(-s / 2, -s / 2, -s / 2), rot, new Vector3f(s, s, s), new Quaternionf());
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
            t.setViewRange(0.6f);
            t.setPersistent(false);
            t.addScoreboardTag(TAG);
        });
    }

    // ── Zustand ──────────────────────────────────────────────────

    public void label(int field, String mm) {
        TextDisplay t = labels[field];
        if (t != null && t.isValid()) t.text(Msg.mm(mm));
    }

    public void status(String mm) {
        if (status != null && status.isValid()) status.text(Msg.mm(mm));
    }

    public void pot(String mm) {
        if (pot != null && pot.isValid()) pot.text(Msg.mm(mm));
    }

    public void owner(int field, Material color) {
        BoardBuilder.owner(world, ox, oy, oz, field, color);
    }

    /** 0–4 Häuser, 5 = Hotel */
    public void houses(int field, int count) {
        List<Entity> old = houses.remove(field);
        if (old != null) for (Entity e : old) e.remove();
        if (count <= 0) return;
        List<Entity> list = new ArrayList<>();
        if (count >= 5) {
            double[] h = Geometry.house(field, 4);
            list.add(building(at(h[0], 1, h[1]), Material.RED_CONCRETE, Geometry.side(field) % 2 == 0 ? 1.8f : 0.7f, 0.9f,
                    Geometry.side(field) % 2 == 0 ? 0.7f : 1.8f));
        } else {
            for (int n = 0; n < count; n++) {
                double[] h = Geometry.house(field, n);
                list.add(building(at(h[0], 1, h[1]), Material.LIME_CONCRETE, 0.5f, 0.5f, 0.5f));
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

    // ── Figuren ──────────────────────────────────────────────────

    public void token(UUID id, ItemStack item, Color glow, int field, int slot, boolean jailed) {
        removeToken(id);
        double[] p = Geometry.token(field, slot, jailed);
        Location l = at(p[0], 1.45, p[1]);
        l.setYaw(Geometry.yaw(field));
        ItemDisplay d = world.spawn(l, ItemDisplay.class, e -> {
            e.setItemStack(item);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.9f, 0.9f, 0.9f), new Quaternionf()));
            e.setBillboard(Display.Billboard.VERTICAL);
            e.setGlowing(true);
            e.setGlowColorOverride(glow);
            e.setTeleportDuration(3);
            e.setPersistent(false);
            e.addScoreboardTag(TAG);
        });
        tokens.put(id, d);
    }

    public void removeToken(UUID id) {
        ItemDisplay d = tokens.remove(id);
        if (d != null) d.remove();
    }

    public Location tokenLocation(UUID id) {
        ItemDisplay d = tokens.get(id);
        return d == null || !d.isValid() ? null : d.getLocation();
    }

    /** Figur sofort (mit kurzer Gleitbewegung) auf ein Feld setzen */
    public void place(UUID id, int field, int slot, boolean jailed) {
        ItemDisplay d = tokens.get(id);
        if (d == null || !d.isValid()) return;
        double[] p = Geometry.token(field, slot, jailed);
        Location l = at(p[0], 1.45, p[1]);
        l.setYaw(Geometry.yaw(field));
        d.setTeleportDuration(6);
        d.teleport(l);
    }

    /**
     * Figur Feld für Feld laufen lassen (vorwärts oder rückwärts) – je Schritt ein Hüpfer.
     * @param onStep wird bei jedem erreichten Feld aufgerufen (z. B. Los überquert)
     */
    public void walk(UUID id, int from, int steps, int slot, java.util.function.IntConsumer onStep, Runnable done) {
        ItemDisplay d = tokens.get(id);
        int dir = steps >= 0 ? 1 : -1;
        int total = Math.abs(steps);
        if (d == null || !d.isValid() || total == 0) {
            for (int k = 1; k <= total; k++) onStep.accept(Math.floorMod(from + dir * k, BoardData.SIZE));
            done.run();
            return;
        }
        int ticksPerStep = total > 12 ? 4 : 6;
        new org.bukkit.scheduler.BukkitRunnable() {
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
                double[] p = Geometry.token(next, slot, false);
                if (up) {
                    double[] q = Geometry.token(Math.floorMod(from + dir * k, BoardData.SIZE), slot, false);
                    Location mid = at((p[0] + q[0]) / 2, 2.25, (p[1] + q[1]) / 2);
                    mid.setYaw(Geometry.yaw(next));
                    d.setTeleportDuration(ticksPerStep / 2);
                    d.teleport(mid);
                    up = false;
                    return;
                }
                Location l = at(p[0], 1.45, p[1]);
                l.setYaw(Geometry.yaw(next));
                d.setTeleportDuration(ticksPerStep / 2);
                d.teleport(l);
                world.playSound(l, Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.4f + 0.04f * k);
                up = true;
                k++;
                onStep.accept(next);
                if (k >= total) {
                    cancel();
                    world.spawnParticle(Particle.HAPPY_VILLAGER, l, 8, 0.3, 0.2, 0.3);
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
        double[] p = Geometry.token(field, slot, jailed);
        Location up = d.getLocation().clone().add(0, 3, 0);
        d.setTeleportDuration(8);
        d.teleport(up);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!d.isValid()) {
                done.run();
                return;
            }
            Location top = at(p[0], 4.5, p[1]);
            top.setYaw(Geometry.yaw(field));
            d.setTeleportDuration(14);
            d.teleport(top);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Location l = at(p[0], 1.45, p[1]);
                l.setYaw(Geometry.yaw(field));
                d.setTeleportDuration(8);
                d.teleport(l);
                world.playSound(l, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.3f);
                Bukkit.getScheduler().runTaskLater(plugin, done, 9L);
            }, 15L);
        }, 9L);
    }

    // ── Würfel ───────────────────────────────────────────────────

    private static final String FACES = "⚀⚁⚂⚃⚄⚅";

    public static String face(int n) {
        return n >= 1 && n <= 6 ? String.valueOf(FACES.charAt(n - 1)) : "?";
    }

    /** Würfel-Animation; danach steht das Ergebnis über dem Podest */
    public void roll(int a, int b, String extra, Runnable done) {
        world.playSound(at(Geometry.CENTER, 1, Geometry.CENTER), Sound.BLOCK_BAMBOO_WOOD_HIT, 1f, 0.8f);
        new org.bukkit.scheduler.BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                ThreadLocalRandom r = ThreadLocalRandom.current();
                if (t < 6) {
                    for (BlockDisplay d : new BlockDisplay[]{dieA, dieB}) {
                        if (d == null || !d.isValid()) continue;
                        d.setInterpolationDelay(0);
                        d.setInterpolationDuration(3);
                        d.setTransformation(cube(0.8f, new Quaternionf().rotateXYZ(r.nextFloat() * 6.28f, r.nextFloat() * 6.28f, r.nextFloat() * 6.28f)));
                    }
                    if (diceText != null && diceText.isValid())
                        diceText.text(Msg.mm("<txt>" + face(r.nextInt(1, 7)) + " " + face(r.nextInt(1, 7))));
                    world.playSound(at(Geometry.CENTER, 1, Geometry.CENTER), Sound.BLOCK_BAMBOO_WOOD_HIT, 0.7f, 1.2f + t * 0.1f);
                    t++;
                    return;
                }
                cancel();
                for (BlockDisplay d : new BlockDisplay[]{dieA, dieB}) {
                    if (d == null || !d.isValid()) continue;
                    d.setInterpolationDelay(0);
                    d.setInterpolationDuration(4);
                    d.setTransformation(cube(0.8f, new Quaternionf()));
                }
                if (diceText != null && diceText.isValid())
                    diceText.text(Msg.mm("<acc><bold>" + face(a) + " " + face(b) + "</bold> <txt>= " + (a + b) + (extra == null ? "" : "  " + extra)));
                world.playSound(at(Geometry.CENTER, 1, Geometry.CENTER), Sound.BLOCK_NOTE_BLOCK_BELL, 0.9f, 1.6f);
                done.run();
            }
        }.runTaskTimer(plugin, 0L, 3L);
    }

    public void diceText(String mm) {
        if (diceText != null && diceText.isValid()) diceText.text(Msg.mm(mm));
    }

    // ── Minigame-Markierung ──────────────────────────────────────

    public void highlight(int field) {
        unhighlight();
        double[] c = Geometry.center(field);
        int[] t = Geometry.tile(field);
        float sx = t[2] - t[0] + 1, sz = t[3] - t[1] + 1;
        highlight = world.spawn(at(t[0], 1.02, t[1]), BlockDisplay.class, d -> {
            d.setBlock(Material.LIME_STAINED_GLASS.createBlockData());
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(sx, 0.1f, sz), new Quaternionf()));
            d.setGlowing(true);
            d.setGlowColorOverride(Color.LIME);
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
        });
        highlightText = text(at(c[0], 3.8, c[1]), "<ok><bold>▼ ZIEL ▼", 1.6f, false);
    }

    public void unhighlight() {
        if (highlight != null) highlight.remove();
        if (highlightText != null) highlightText.remove();
        highlight = null;
        highlightText = null;
    }

    // ── Aufräumen ────────────────────────────────────────────────

    /** Figuren, Häuser und Markierungen weg (Schilder bleiben) */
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
        Location c = at(Geometry.CENTER, 0, Geometry.CENTER);
        for (Entity e : world.getNearbyEntities(c, 30, 15, 30))
            if (e.getScoreboardTags().contains(TAG)) e.remove();
    }
}
