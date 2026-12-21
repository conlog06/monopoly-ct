package de.crafterteam.monopoly.minigame;

import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Items;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** Reaktionstest: beim Signal so schnell wie möglich klicken – wer zu früh klickt, fliegt raus. */
final class Reaction extends Minigame {

    private final List<GamePlayer> order = new ArrayList<>();
    private final Set<GamePlayer> out = new HashSet<>();
    private boolean signal;
    private long signalAt;

    Reaction(Game game, List<GamePlayer> players, Consumer<List<GamePlayer>> onEnd) {
        super(game, players, onEnd);
    }

    @Override
    public String name() {
        return "Reaktion";
    }

    @Override
    public String description() {
        return "Klicke mit dem Buzzer, sobald JETZT! erscheint";
    }

    @Override
    protected void start() {
        ItemStack buzzer = Items.make(Material.STONE_BUTTON, "buzzer", "<acc><bold>Buzzer", "<mut>Rechtsklick beim Signal!");
        all(p -> {
            for (int i = 0; i < 9; i++) p.getInventory().setItem(i, buzzer);
            Msg.title(p, "<bad><bold>Warten …", "<mut>noch nicht klicken!", 200);
        });
        later(() -> {
            signal = true;
            signalAt = System.currentTimeMillis();
            all(p -> {
                Msg.title(p, "<ok><bold>JETZT!", "", 30);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 2f);
            });
            later(() -> finish(order), 100L);
        }, ThreadLocalRandom.current().nextLong(40L, 140L));
    }

    @Override
    public void onBuzzer(Player p) {
        GamePlayer gp = gp(p);
        if (!running || gp == null || out.contains(gp) || order.contains(gp)) return;
        if (!signal) {
            out.add(gp);
            Msg.title(p, "<bad><bold>Zu früh!", "<mut>Du bist raus", 30);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
        } else {
            order.add(gp);
            long ms = System.currentTimeMillis() - signalAt;
            game.broadcast(gp.display() + " <mut>reagiert in <txt>" + ms + " ms");
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
        }
        if (order.size() + out.size() >= players.size()) finish(order);
    }
}
