package de.crafterteam.monopoly.game;

import de.crafterteam.monopoly.Monopoly;
import de.crafterteam.monopoly.board.BoardView;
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
    private World world;

    public ArenaManager(Monopoly plugin) {
        this.plugin = plugin;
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
        int count = Math.max(1, Math.min(20, plugin.getConfig().getInt("arenas", 2)));
        for (int i = 1; i <= count; i++) {
            int ox = (i - 1) * SPACING;
            // Chunks des Bretts dauerhaft laden – sonst verschwinden Schilder, Figuren und Häuser
            for (int cx = (ox - 8) >> 4; cx <= (ox + 46) >> 4; cx++)
                for (int cz = -8 >> 4; cz <= 46 >> 4; cz++) world.addPluginChunkTicket(cx, cz, plugin);
            BoardView view = new BoardView(plugin, world, ox, Y, 0);
            view.build();
            view.spawnStatic();
            Arena a = new Arena(plugin, i, view);
            a.reset();
            arenas.add(a);
        }
        world.setSpawnLocation(arenas.get(0).view().spawn());
        plugin.getLogger().info(count + " Monopoly-Brett(er) gebaut.");
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Arena a : arenas) a.tick();
        }, 20L, 20L);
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
        for (Arena a : arenas) {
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

    /** Beste Arena: Party-Mitglieder zuerst, dann die vollste mit Platz */
    public Arena best(Player p) {
        String party = plugin.db().party(p.getUniqueId());
        if (party != null)
            for (Arena a : arenas) {
                if (!a.state().joinable() || !a.hasRoom()) continue;
                for (UUID u : a.playerIds()) if (party.equals(plugin.db().party(u))) return a;
            }
        Arena best = null;
        for (Arena a : arenas) {
            if (!a.state().joinable() || !a.hasRoom()) continue;
            if (best == null || a.playerCount() > best.playerCount()) best = a;
        }
        return best;
    }

    public boolean join(Player p, Arena a) {
        Arena cur = arena(p);
        if (cur == a && a != null) return true;
        if (cur != null) cur.leave(p, false);
        if (a == null) a = best(p);
        if (a == null) {
            Msg.send(p, "<bad>Gerade ist kein Brett frei.");
            return false;
        }
        if (!a.join(p)) {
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
        if (!plugin.getConfig().getBoolean("players.auto-join", true)) {
            p.teleport(arenas.isEmpty() ? world.getSpawnLocation() : arenas.get(0).view().spawn());
            return;
        }
        plugin.db().pendingJoin(p, lobbyId -> {
            if (!p.isOnline()) return;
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
