package de.crafterteam.monopoly.game;

import de.crafterteam.monopoly.board.Field;
import de.crafterteam.monopoly.gui.Menus;
import de.crafterteam.monopoly.util.Gui;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;

/** Versteigerung eines Felds, das der Spieler am Zug nicht kaufen wollte. */
public final class Auction {

    private final Game game;
    private final Field field;
    private final List<Account> active;
    private final Runnable done;
    private Account leader;
    private long highest;
    private int timer = 12;
    private BukkitTask task;
    private boolean over;

    Auction(Game game, Field field, List<Account> bidders, Runnable done) {
        this.game = game;
        this.field = field;
        this.active = new ArrayList<>(bidders);
        this.done = done;
    }

    public Field field() {
        return field;
    }

    public Account leader() {
        return leader;
    }

    public long highest() {
        return highest;
    }

    public int timer() {
        return timer;
    }

    void start() {
        game.broadcast("<acc><bold>Auktion!</bold> " + field.display() + " <mut>(Wert " + Msg.money(field.price()) + ") – biete über das Menü.");
        for (Player p : players()) {
            Msg.title(p, "<acc><bold>Auktion", field.display(), 30);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
            open(p);
        }
        task = Bukkit.getScheduler().runTaskTimer(game.plugin(), () -> {
            timer--;
            if (timer <= 3 && timer > 0) for (Player p : players()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, 1.8f);
            if (timer <= 0) end();
        }, 20L, 20L);
    }

    private List<Player> players() {
        List<Player> l = new ArrayList<>();
        for (Account a : active)
            for (GamePlayer gp : a.members) {
                Player p = gp.player();
                if (p != null && gp.online()) l.add(p);
            }
        return l;
    }

    public Account bidder(Player p) {
        if (over) return null;
        GamePlayer gp = game.player(p.getUniqueId());
        return gp != null && active.contains(gp.account) ? gp.account : null;
    }

    public void open(Player p) {
        Menus.auction(p, game, this);
    }

    public long nextBid(long inc) {
        return leader == null ? Math.max(10, inc) : highest + inc;
    }

    public void bid(Player p, long inc) {
        Account a = bidder(p);
        if (a == null) return;
        bid(a, inc, p);
    }

    /** Gebot eines Bots */
    void botBid(Account a, long inc) {
        if (!over && active.contains(a)) bid(a, inc, null);
    }

    /** Bot steigt aus */
    void botPass(Account a) {
        if (over || !active.contains(a) || a == leader) return;
        drop(a);
        game.broadcast(a.display() + " <mut>steigt aus.");
    }

    List<Account> active() {
        return active;
    }

    private void bid(Account a, long inc, Player p) {
        long amount = nextBid(inc);
        if (a.money < amount) {
            if (p != null) Msg.send(p, "<bad>Dafür reicht dein Geld nicht.");
            return;
        }
        if (leader == a) {
            if (p != null) Msg.send(p, "<mut>Du hast schon das Höchstgebot.");
            return;
        }
        leader = a;
        highest = amount;
        timer = Math.max(timer, 6);
        game.broadcast(a.display() + " <mut>bietet <acc>" + Msg.money(amount) + "<mut>.");
        for (Player o : players()) o.playSound(o.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.4f);
        refresh();
    }

    public void pass(Player p) {
        Account a = bidder(p);
        if (a == null) return;
        if (a == leader) {
            Msg.send(p, "<mut>Du führst – dein Gebot gilt.");
            return;
        }
        p.closeInventory();
        drop(a);
        game.broadcast(a.display() + " <mut>steigt aus.");
    }

    void drop(Account a) {
        active.remove(a);
        if (over) return;
        if (active.isEmpty() || (active.size() == 1 && active.get(0) == leader)) end();
        else refresh();
    }

    private void refresh() {
        for (Player p : players())
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Gui g && "auction".equals(g.kind())) open(p);
    }

    private void end() {
        if (over) return;
        over = true;
        if (task != null) task.cancel();
        for (Account a : game.accounts())
            for (GamePlayer gp : a.members) {
                Player p = gp.player();
                if (p != null && p.getOpenInventory().getTopInventory().getHolder() instanceof Gui g && "auction".equals(g.kind())) p.closeInventory();
            }
        if (leader != null && !leader.bankrupt && leader.money >= highest) game.auctionWon(leader, field, highest);
        else game.broadcast("<mut>Kein Gebot – " + field.display() + " <mut>bleibt bei der Bank.");
        done.run();
    }

    void cancel() {
        over = true;
        if (task != null) task.cancel();
    }
}
