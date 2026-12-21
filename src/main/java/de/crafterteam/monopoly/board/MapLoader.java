package de.crafterteam.monopoly.board;

import de.crafterteam.monopoly.util.FileUtil;
import de.crafterteam.monopoly.util.VoidGenerator;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.BlockState;
import org.bukkit.block.CommandBlock;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Eigene Maps als Spielbrett.
 * <p>
 * plugins/Monopoly/maps/&lt;name&gt;.yml  – Layout (Feld-Koordinaten); „stadt“ und „klassik“ liegen schon bei<br>
 * plugins/Monopoly/maps/&lt;name&gt;.zip  oder  maps/&lt;name&gt;/  – die Welt (Zip oder Ordner, alt oder neu, egal wie tief)
 * <p>
 * Jede Arena bekommt eine eigene Kopie (Welt mono_&lt;arena&gt;). Kopiert wird nur, wenn sich die Quelle geändert hat.
 * Datapacks der Map werden nicht übernommen, Command-Blöcke im Brett werden geleert.
 */
public final class MapLoader {

    public static final String[] BUILTIN = {"stadt", "klassik"};

    public record Loaded(World world, Layout layout) {
    }

    private final JavaPlugin plugin;
    private final File dir;

    public MapLoader(JavaPlugin plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "maps");
    }

    public File dir() {
        return dir;
    }

    /** Mitgelieferte Layouts nach maps/ schreiben (falls noch nicht da) */
    public void saveDefaults() {
        dir.mkdirs();
        for (String n : BUILTIN) {
            File f = new File(dir, n + ".yml");
            if (f.exists()) continue;
            try (InputStream in = plugin.getResource("layouts/" + n + ".yml")) {
                if (in != null) Files.copy(in, f.toPath());
            } catch (IOException e) {
                plugin.getLogger().warning("Layout " + n + " konnte nicht gespeichert werden: " + e.getMessage());
            }
        }
    }

    /** Quelle der Welt: maps/&lt;name&gt;.zip oder maps/&lt;name&gt;/ – null = fehlt */
    public File source(String name) {
        File zip = new File(dir, name + ".zip");
        if (zip.isFile()) return zip;
        File folder = new File(dir, name);
        return folder.isDirectory() ? folder : null;
    }

    public Layout layout(String name, String[] error) {
        File f = new File(dir, name + ".yml");
        if (!f.isFile()) {
            error[0] = "maps/" + name + ".yml fehlt";
            return null;
        }
        return Layout.load(YamlConfiguration.loadConfiguration(f), error);
    }

    /** Map für eine Arena laden (bei Bedarf kopieren). null = nicht möglich (Grund im Log) */
    public Loaded load(String name, String worldName) {
        String[] err = new String[1];
        Layout layout = layout(name, err);
        if (layout == null) {
            plugin.getLogger().warning("Map " + name + ": " + err[0]);
            return null;
        }
        File src = source(name);
        if (src == null) {
            plugin.getLogger().warning("Map " + name + ": Welt fehlt – lege sie als plugins/Monopoly/maps/" + name + ".zip (oder als Ordner maps/" + name + "/) ab.");
            return null;
        }
        Path dst = dimensionFolder(worldName);
        String stamp = name + "|" + src.getName() + "|" + src.lastModified() + "|" + size(src);
        Path marker = dst.resolve("monopoly-map.txt");
        try {
            boolean fresh = !Files.isDirectory(dst.resolve("region")) || !Files.isRegularFile(marker)
                    || !stamp.equals(Files.readString(marker, StandardCharsets.UTF_8).trim());
            if (fresh && Bukkit.getWorld(worldName) == null) {
                plugin.getLogger().info("Kopiere Map " + name + " nach " + worldName + " …");
                FileUtil.delete(dst.toFile());
                Files.createDirectories(dst);
                if (src.isFile()) {
                    Path tmp = Files.createTempDirectory("mono-map");
                    try (InputStream in = new FileInputStream(src)) {
                        FileUtil.unzip(in, "", tmp);
                    }
                    copyDimension(tmp, dst);
                    FileUtil.delete(tmp.toFile());
                } else copyDimension(src.toPath(), dst);
                Files.writeString(marker, stamp, StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Map " + name + " konnte nicht kopiert werden: " + e.getMessage());
            return null;
        }
        World w = Bukkit.getWorld(worldName);
        if (w == null) w = new WorldCreator(worldName).generator(new VoidGenerator()).createWorld();
        if (w == null) return null;
        rules(w);
        return new Loaded(w, layout);
    }

    /** Command-Blöcke im Brett leeren (die Map soll nicht selbst „mitspielen“) */
    public static int disableCommandBlocks(World w, Layout layout) {
        int[] b = layout.bounds();
        int n = 0;
        for (int cx = (b[0] - 16) >> 4; cx <= (b[2] + 16) >> 4; cx++)
            for (int cz = (b[1] - 16) >> 4; cz <= (b[3] + 16) >> 4; cz++) {
                Chunk c = w.getChunkAt(cx, cz);
                for (BlockState s : c.getTileEntities())
                    if (s instanceof CommandBlock cb && !cb.getCommand().isEmpty()) {
                        cb.setCommand("");
                        cb.update(true, false);
                        n++;
                    }
            }
        return n;
    }

    public static void rules(World w) {
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.SPAWN_PATROLS, false);
        w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        w.setGameRule(GameRules.RAIDS, false);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        w.setGameRule(GameRules.BLOCK_DROPS, false);
        w.setGameRule(GameRules.ENTITY_DROPS, false);
        w.setGameRule(GameRules.SPREAD_VINES, false);
        w.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        w.setDifficulty(Difficulty.PEACEFUL);
        w.setTime(6000);
        w.setStorm(false);
        w.setThundering(false);
    }

    public static Path dimensionFolder(String worldName) {
        return Bukkit.getServer().getLevelDirectory().resolve("dimensions").resolve("minecraft")
                .resolve(worldName.toLowerCase(Locale.ROOT).replace(' ', '_'));
    }

    private static long size(File f) {
        if (f.isFile()) return f.length();
        try (var s = Files.walk(f.toPath())) {
            return s.filter(Files::isRegularFile).mapToLong(p -> p.toFile().length()).sum();
        } catch (IOException e) {
            return 0;
        }
    }

    /** Sucht die Dimension mit region/ (alt: ./region, neu: dimensions/minecraft/overworld/region, auch tiefer) */
    private static void copyDimension(Path root, Path dst) throws IOException {
        Path dim = findDimension(root, 0);
        if (dim == null) throw new IOException("Kein region-Ordner gefunden");
        for (String sub : new String[]{"region", "entities", "poi"}) {
            Path p = dim.resolve(sub);
            if (Files.isDirectory(p)) FileUtil.copyWorld(p, dst.resolve(sub));
        }
    }

    private static Path findDimension(Path dir, int depth) throws IOException {
        if (Files.isDirectory(dir.resolve("region"))) return dir;
        Path neu = dir.resolve("dimensions").resolve("minecraft").resolve("overworld");
        if (Files.isDirectory(neu.resolve("region"))) return neu;
        if (depth >= 3) return null;
        try (var s = Files.list(dir)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                if (!Files.isDirectory(p) || p.getFileName().toString().startsWith("__MACOSX")) continue;
                Path found = findDimension(p, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }
}
