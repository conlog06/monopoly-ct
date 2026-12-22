package de.crafterteam.monopoly.minigame;

import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Chaos-Minigame: alle lebenden Spieler treten gegeneinander an, die Besten bekommen Geld. */
public abstract class Minigame {

    protected final Game game;
    protected final List<GamePlayer> players;
    private final Consumer<List<GamePlayer>> onEnd;
    private final List<BukkitTask> tasks = new ArrayList<>();
    protected boolean running;
    private boolean over;

    protected Minigame(Game game, List<GamePlayer> players, Consumer<List<GamePlayer>> onEnd) {
        this.game = game;
        this.players = players;
        this.onEnd = onEnd;
    }

    public abstract String name();

    public abstract String description();

    protected abstract void start();

    /** Intro mit Countdown, dann start() */
    public void begin() {
        game.broadcast("<acc><bold>Minigame:</bold> <txt>" + name() + " <mut>– " + description());
        all(p -> {
            p.closeInventory();
            Msg.title(p, "<acc><bold>" + name(), "<txt>" + description(), 60);
            p.playSound(p.getLocation(), Sound.UI_TOAST_IN, 1f, 1f);
        });
        for (int k = 3; k >= 1; k--) {
            int n = k;
            later(() -> all(p -> {
                Msg.title(p, "<acc><bold>" + n, "<mut>" + name(), 18);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 0.8f + (3 - n) * 0.2f);
            }), 60L + (3 - k) * 20L);
        }
        later(() -> {
            running = true;
            game.refreshHotbars();
            start();
        }, 120L);
    }

    protected void finish(List<GamePlayer> ranking) {
        if (over) return;
        over = true;
        running = false;
        for (BukkitTask t : tasks) t.cancel();
        tasks.clear();
        cleanup();
        onEnd.accept(ranking);
    }

    public void cancel() {
        over = true;
        running = false;
        for (BukkitTask t : tasks) t.cancel();
        tasks.clear();
        cleanup();
    }

    protected void cleanup() {
    }

    /** Hat dieses Minigame ein Menü (Hotbar „Entscheidung“)? */
    public boolean hasMenu() {
        return false;
    }

    public void reopen(Player p) {
    }

    public void onBuzzer(Player p) {
    }

    public boolean wantsChat() {
        return false;
    }

    public void onChat(Player p, String msg) {
    }

    public void onMove(Player p, Location to) {
    }

    /** Darf p diesen Block abbauen (Spleef)? */
    public boolean allowBreak(Player p, org.bukkit.block.Block b) {
        return false;
    }

    /** Chat-Nachrichten jeder Art abfangen (Quiz), sonst nur Zahlen */
    public boolean chatAny() {
        return false;
    }

    protected GamePlayer gp(Player p) {
        GamePlayer gp = game.player(p.getUniqueId());
        return gp != null && players.contains(gp) ? gp : null;
    }

    protected void all(Consumer<Player> c) {
        for (GamePlayer gp : players) {
            Player p = gp.player();
            if (p != null && gp.online()) c.accept(p);
        }
    }

    protected void later(Runnable r, long ticks) {
        tasks.add(Bukkit.getScheduler().runTaskLater(game.plugin(), () -> {
            if (!over) r.run();
        }, ticks));
    }

    protected void every(Runnable r, long period) {
        tasks.add(Bukkit.getScheduler().runTaskTimer(game.plugin(), () -> {
            if (!over) r.run();
        }, period, period));
    }
}
