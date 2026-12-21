package de.crafterteam.monopoly.minigame;

import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Gui;
import de.crafterteam.monopoly.util.Items;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** Klick-Marathon: der Goldblock springt herum – in 10 Sekunden so oft wie möglich treffen. */
final class ClickMarathon extends Minigame {

    private final Map<GamePlayer, Integer> score = new HashMap<>();
    private final Map<GamePlayer, Gui> guis = new HashMap<>();
    private final Map<GamePlayer, Integer> spot = new HashMap<>();
    private int left = 10;

    ClickMarathon(Game game, List<GamePlayer> players, Consumer<List<GamePlayer>> onEnd) {
        super(game, players, onEnd);
    }

    @Override
    public String name() {
        return "Klick-Marathon";
    }

    @Override
    public String description() {
        return "Triff den springenden Goldblock so oft wie möglich";
    }

    @Override
    protected void start() {
        all(this::reopen);
        every(() -> {
            left--;
            all(p -> Msg.bar(p, "<acc>" + left + "s <dim>| <mut>Treffer: <txt>" + score.getOrDefault(gp(p), 0)));
            if (left <= 0) {
                all(Player::closeInventory);
                List<GamePlayer> r = new ArrayList<>();
                for (GamePlayer gp : players) if (score.getOrDefault(gp, 0) > 0) r.add(gp);
                r.sort((a, b) -> score.get(b) - score.get(a));
                for (GamePlayer gp : r) game.broadcast(gp.display() + " <mut>– <txt>" + score.get(gp) + " Treffer");
                finish(r);
            }
        }, 20L);
    }

    @Override
    public boolean hasMenu() {
        return running;
    }

    @Override
    public void reopen(Player p) {
        GamePlayer gp = gp(p);
        if (!running || gp == null) return;
        Gui g = new Gui("clicker", 5, "<acc><bold>Klick-Marathon");
        g.fill();
        guis.put(gp, g);
        move(p, gp, g);
        g.open(p);
    }

    private void move(Player p, GamePlayer gp, Gui g) {
        ItemStack pane = Items.make(Material.BLACK_STAINED_GLASS_PANE, null, " ");
        Integer old = spot.get(gp);
        if (old != null) g.set(old, pane, null);
        int s;
        do s = ThreadLocalRandom.current().nextInt(45); while (old != null && s == old);
        spot.put(gp, s);
        g.set(s, Items.make(Material.GOLD_BLOCK, null, "<acc><bold>KLICK!"), q -> hit(q, gp, g));
    }

    private void hit(Player p, GamePlayer gp, Gui g) {
        if (!running) return;
        score.merge(gp, 1, Integer::sum);
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.2f + Math.min(0.8f, score.get(gp) * 0.02f));
        move(p, gp, g);
    }
}
