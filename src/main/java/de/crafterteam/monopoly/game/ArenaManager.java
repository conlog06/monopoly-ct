package de.crafterteam.monopoly.game;

import de.crafterteam.monopoly.Monopoly;
import de.crafterteam.monopoly.board.BoardView;
import de.crafterteam.monopoly.board.Layout;
import de.crafterteam.monopoly.board.MapLoader;
import de.crafterteam.monopoly.util.Msg;
import de.crafterteam.monopoly.util.VoidGenerator;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Legt die Monopoly-Welt an, baut die Bretter und verteilt Spieler auf die Arenen. */
public final class ArenaManager {

    /** Abstand der Bretter in der Welt */
    private static final int SPACING = 200;
    private static final int Y = 64;

    private final Monopoly plugin;
    private final List<Arena> arenas = new ArrayList<>();
    private final MapLoader maps;
    private World world;

    public ArenaManager(Monopoly plugin) {
        this.plugin = plugin;
        this.maps = new MapLoader(plugin);
    }

    public MapLoader maps() {
        return maps;
    }

    /** Ist das eine Monopoly-Welt (gebaute Bretter oder Map-Kopie)? */
    public boolean isGameWorld(World w) {
        if (w == null) return false;
        if (w.equals(world)) return true;
        for (Arena a : arenas) if (a.view().world().equals(w)) return true;
        return false;
    }

    public World world() {
        return world;
    }

    public List<Arena> all() {
        return arenas;
    }

    public Arena get(int id) {
        for (Arena a : arenas) if (a.id() == id) return a;
        return null;
    }

    public void start() {
        String name = plugin.getConfig().getString("world", "monopoly");
        world = Bukkit.getWorld(name);
        if (world == null) world = new WorldCreator(name).generator(new VoidGenerator()).createWorld();
        if (world == null) {
            plugin.getLogger().severe("Welt " + name + " konnte nicht erstellt werden!");
            return;
        }
        world.setGameRule(GameRules.ADVANCE_TIME, false);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.SPAWN_MONSTERS, false);
        world.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        world.setGameRule(GameRules.SPAWN_PATROLS, false);
        world.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        world.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        world.setGameRule(GameRules.BLOCK_DROPS, false);
        world.setGameRule(GameRules.ENTITY_DROPS, false);
        world.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        world.setDifficulty(Difficulty.PEACEFUL);
        world.setTime(6000);
        world.setStorm(false);
        maps.saveDefaults();
        List<String> boards = plugin.getConfig().getStringList("boards");
        if (boards.isEmpty()) boards = List.of("generated");
        int count = Math.max(1, Math.min(20, plugin.getConfig().getInt("arenas", 2)));
        for (int i = 1; i <= count; i++) {
            String board = boards.get((i - 1) % boards.size()).toLowerCase(java.util.Locale.ROOT);
            World w = world;
            Layout layout = null;
            if (!board.equals("generated") && !board.equals("standard")) {
                MapLoader.Loaded l = maps.load(board, "mono_" + i);
                if (l != null) {
                    w = l.world();
                    layout = l.layout();
                } else plugin.getLogger().warning("Brett " + i + ": Map " + board + " nicht verfügbar – nutze das gebaute Standard-Brett.");
            }
            if (layout == null) layout = Layout.generated((i - 1) * SPACING, Y, 0);
            // Chunks des Bretts dauerhaft laden – sonst verschwinden Schilder, Figuren und Häuser
            int[] b = layout.bounds();
            for (int cx = (b[0] - 12) >> 4; cx <= (b[2] + 12) >> 4; cx++)
                for (int cz = (b[1] - 12) >> 4; cz <= (b[3] + 12) >> 4; cz++) w.addPluginChunkTicket(cx, cz, plugin);
            if (!layout.generated) {
                int n = MapLoader.disableCommandBlocks(w, layout);
                if (n > 0) plugin.getLogger().info("Brett " + i + ": " + n + " Command-Blöcke der Map geleert.");
            }
            BoardView view = new BoardView(plugin, w, layout);
            view.build();
            view.spawnStatic();
            Arena a = new Arena(plugin, i, view);
            a.reset();
            a.loadSave();
            arenas.add(a);
            plugin.getLogger().info("Brett " + i + ": " + layout.name + (layout.generated ? " (gebaut)" : " (Map " + board + ")"));
        }
        for (Arena a : arenas)
            if (a.view().world().equals(world)) {
                world.setSpawnLocation(a.view().spawn());
                break;
            }
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Arena a : arenas) a.tick();
        }, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::updateLeaderboards, 100L, 20L * 60);
    }

    /** Bestenlisten-Hologramme im Wartebereich (Top 10 gesamt + diese Woche) */
    public void updateLeaderboards() {
        plugin.stats().top(de.crafterteam.monopoly.stats.Stats.Stat.WINS, 10, all -> plugin.stats().topWeek(10, week -> {
            StringBuilder a = new StringBuilder("<acc><bold>🏆 Top 10 – Siege</bold>\n");
            int i = 1;
            for (var e : all) a.append("\n<dim>#").append(i++).append(" <txt>").append(Msg.esc(e.getKey())).append(" <acc>").append(e.getValue());
            if (all.isEmpty()) a.append("\n<dim>noch keine Partien");
            StringBuilder w = new StringBuilder("<ok><bold>📅 Diese Woche</bold>\n");
            i = 1;
            for (var e : week) w.append("\n<dim>#").append(i++).append(" <txt>").append(Msg.esc(e.getKey())).append(" <ok>").append(e.getValue()).append(" Siege");
            if (week.isEmpty()) w.append("\n<dim>noch keine Siege");
            for (Arena ar : arenas) ar.view().leaderboards(a.toString(), w.toString());
        }));
    }

    /** Bretter neu bauen (nur ohne laufende Partien sinnvoll) */
    public void rebuild() {
        for (Arena a : arenas) {
            a.stop();
            a.view().clearAll();
            a.view().build();
            a.view().spawnStatic();
            a.reset();
        }
    }

    public void shutdown() {
        boolean save = plugin.getConfig().getBoolean("save.on-shutdown", true);
        for (Arena a : arenas) {
            if (save && a.saveGame()) plugin.getLogger().info("Brett " + a.id() + ": Partie gespeichert – wird nach dem Neustart fortgesetzt.");
            if (a.game() != null) a.game().shutdown();
            a.view().clearAll();
        }
    }

    public Arena arena(Player p) {
        for (Arena a : arenas) if (a.contains(p)) return a;
        return null;
    }

    public Arena arenaOf(UUID id) {
        for (Arena a : arenas) if (a.isPlayer(id)) return a;
        return null;
    }

    public Arena byCode(String code) {
        for (Arena a : arenas) if (a.privateCode() != null && a.privateCode().equalsIgnoreCase(code)) return a;
        return null;
    }

    /** Private Runde auf einem freien Brett */
    public Arena makePrivate(Player p) {
        Arena cur = arena(p);
        if (cur != null) cur.leave(p, false);
        for (Arena a : arenas)
            if (a.makePrivate(p)) {
                a.join(p, true);
                return a;
            }
        return null;
    }

    /** Beste Arena: Party-Mitglieder zuerst, dann die vollste mit Platz */
    public Arena best(Player p) {
        for (Arena a : arenas) if (a.hasSave() && a.savedHumans().contains(p.getUniqueId()) && a.state().joinable()) return a;
        String party = plugin.db().party(p.getUniqueId());
        if (party != null)
            for (Arena a : arenas) {
                if (!a.state().joinable() || !a.hasRoom() || a.privateCode() != null || a.hasSave()) continue;
                for (UUID u : a.playerIds()) if (party.equals(plugin.db().party(u))) return a;
            }
        Arena best = null;
        for (Arena a : arenas) {
            if (!a.state().joinable() || !a.hasRoom() || a.privateCode() != null || a.hasSave()) continue;
            if (best == null || a.playerCount() > best.playerCount()) best = a;
        }
        return best;
    }

    public boolean join(Player p, Arena a) {
        Arena cur = arena(p);
        if (cur == a && a != null) return true;
        if (cur == null && de.crafterteam.monopoly.util.TurnierHook.shared()) GameListener.sendPack(plugin, p);
        if (cur != null) cur.leave(p, false);
        if (a == null) a = best(p);
        if (a == null) {
            Msg.send(p, "<bad>Gerade ist kein Brett frei.");
            return false;
        }
        if (!a.join(p)) {
            if (a.privateCode() != null) {
                Msg.send(p, "<bad>Brett " + a.id() + " ist privat – nutze <txt>/mono join <Code><bad>.");
                return false;
            }
            if (a.hasSave()) {
                Msg.send(p, "<bad>Auf Brett " + a.id() + " wartet eine pausierte Partie auf ihre Spieler.");
                return false;
            }
            if (a.state() == Arena.State.INGAME) {
                a.spectate(p);
                return true;
            }
            Msg.send(p, "<bad>Brett " + a.id() + " ist voll.");
            return false;
        }
        return true;
    }

    /** Spieler betritt den Server */
    public void onJoin(Player p) {
        Arena running = arenaOf(p.getUniqueId());
        if (running != null && running.rejoin(p)) return;
        // gemeinsamer Server mit dem Turnier-Plugin: Spieler bleiben, wo sie sind, bis sie beitreten
        if (de.crafterteam.monopoly.util.TurnierHook.shared()) return;
        if (!plugin.getConfig().getBoolean("players.auto-join", true)) {
            p.teleport(arenas.isEmpty() ? world.getSpawnLocation() : arenas.get(0).view().spawn());
            return;
        }
        plugin.db().pendingJoin(p, lobbyId -> {
            if (!p.isOnline()) return;
            for (Arena a : arenas)
                if (a.hasSave() && a.savedHumans().contains(p.getUniqueId()) && a.state().joinable()) {
                    join(p, a);
                    return;
                }
            Arena target = lobbyId != null && lobbyId > 0 ? get(lobbyId) : null;
            if (target != null && !target.state().joinable()) {
                target.spectate(p);
                return;
            }
            if (!join(p, target)) {
                // alles voll → zuschauen bei einer laufenden Partie
                for (Arena a : arenas)
                    if (a.state() == Arena.State.INGAME) {
                        a.spectate(p);
                        return;
                    }
                if (!plugin.bungee().toLobby(p)) p.teleport(world.getSpawnLocation());
            }
        });
    }

    public void onQuit(Player p) {
        Arena a = arena(p);
        if (a != null) a.leave(p, true);
    }

    /** Nach Rundenende ohne Lobby-Server: wieder in einen Wartebereich */
    public void afterRound(Player p) {
        if (!p.isOnline()) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && arena(p) == null) join(p, null);
        }, 5L);
    }
}
