package de.crafterteam.monopoly.minigame;

import de.crafterteam.monopoly.board.BoardData;
import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** Feld-Sprint: ein Feld leuchtet auf – wer zuerst draufsteht, gewinnt. */
final class FieldSprint extends Minigame {

    private final List<GamePlayer> order = new ArrayList<>();
    private int target;

    FieldSprint(Game game, List<GamePlayer> players, Consumer<List<GamePlayer>> onEnd) {
        super(game, players, onEnd);
    }

    @Override
    public String name() {
        return "Feld-Sprint";
    }

    @Override
    public String description() {
        return "Renn auf das leuchtende Feld";
    }

    @Override
    public void begin() {
        all(p -> {
            p.setFlying(false);
            p.setAllowFlight(false);
            p.teleport(game.view().spawn());
        });
        super.begin();
    }

    @Override
    protected void start() {
        do target = ThreadLocalRandom.current().nextInt(BoardData.SIZE); while (target % 10 == 0);
        game.view().highlight(target);
        all(p -> {
            Msg.title(p, "<ok><bold>LOS!", BoardData.get(target).display(), 30);
            p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 1f);
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 25, 1, false, false));
        });
        game.broadcast("<ok>Ziel: " + BoardData.get(target).display());
        later(() -> finish(order), 20L * 25);
    }

    @Override
    public void onMove(Player p, Location to) {
        GamePlayer gp = gp(p);
        if (!running || gp == null || order.contains(gp)) return;
        if (!game.view().onField(to, target)) return;
        order.add(gp);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
        game.broadcast(gp.display() + " <ok>ist da! (#" + order.size() + ")");
        if (order.size() >= Math.min(3, players.size())) finish(order);
    }

    @Override
    protected void cleanup() {
        game.view().unhighlight();
        all(p -> {
            p.removePotionEffect(PotionEffectType.SPEED);
            p.setAllowFlight(true);
        });
    }
}
