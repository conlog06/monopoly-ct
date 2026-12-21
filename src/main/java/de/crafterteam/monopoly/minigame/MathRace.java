package de.crafterteam.monopoly.minigame;

import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** Kopfrechnen: Ergebnis in den Chat schreiben – wer zuerst richtig liegt, gewinnt. */
final class MathRace extends Minigame {

    private final List<GamePlayer> order = new ArrayList<>();
    private String question;
    private long answer;

    MathRace(Game game, List<GamePlayer> players, Consumer<List<GamePlayer>> onEnd) {
        super(game, players, onEnd);
    }

    @Override
    public String name() {
        return "Kopfrechnen";
    }

    @Override
    public String description() {
        return "Schreib das Ergebnis in den Chat";
    }

    @Override
    protected void start() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        switch (r.nextInt(3)) {
            case 0 -> {
                int a = r.nextInt(12, 99), b = r.nextInt(12, 99);
                question = a + " + " + b;
                answer = a + b;
            }
            case 1 -> {
                int a = r.nextInt(50, 200), b = r.nextInt(10, 49);
                question = a + " − " + b;
                answer = a - b;
            }
            default -> {
                int a = r.nextInt(3, 13), b = r.nextInt(3, 13);
                question = a + " × " + b;
                answer = (long) a * b;
            }
        }
        all(p -> Msg.title(p, "<acc><bold>" + question + " = ?", "<mut>Antwort in den Chat", 400));
        game.broadcast("<acc><bold>" + question + " = ?</bold> <mut>– schreib die Antwort in den Chat!");
        later(() -> finish(order), 20L * 20);
    }

    @Override
    public boolean wantsChat() {
        return running;
    }

    @Override
    public void onChat(Player p, String msg) {
        GamePlayer gp = gp(p);
        if (!running || gp == null || order.contains(gp)) return;
        long v;
        try {
            v = Long.parseLong(msg.trim());
        } catch (NumberFormatException e) {
            return;
        }
        if (v != answer) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            Msg.bar(p, "<bad>Falsch!");
            return;
        }
        order.add(gp);
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
        game.broadcast(gp.display() + " <ok>hat die richtige Antwort (#" + order.size() + ").");
        if (order.size() >= Math.min(3, players.size())) finish(order);
    }
}
