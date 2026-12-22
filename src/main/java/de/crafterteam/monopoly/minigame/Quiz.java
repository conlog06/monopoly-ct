package de.crafterteam.monopoly.minigame;

import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** CrafterTeam-Quiz: Frage im Titel, Antwort in den Chat – die schnellsten drei gewinnen. */
final class Quiz extends Minigame {

    private static final List<String[]> DEFAULTS = List.of(
            new String[]{"Wie heißt die teuerste Straße?", "schlossallee"},
            new String[]{"Wie viele Felder hat das Brett?", "40", "vierzig"},
            new String[]{"Wie viel Geld gibt es über Los?", "200"},
            new String[]{"Welches Erz braucht man für eine Netherit-Spitzhacke außer Netherit? (Diamant…)", "diamant", "diamanten"},
            new String[]{"Wie viele Bahnhöfe gibt es?", "4", "vier"},
            new String[]{"Wie viele Häuser braucht man vor einem Hotel?", "4", "vier"},
            new String[]{"Welcher Mob explodiert lautlos zischend?", "creeper"},
            new String[]{"Wie heißt unser Netzwerk?", "crafterteam"},
            new String[]{"Was kostet die Badstraße?", "60"},
            new String[]{"In welcher Dimension findet man den Enderdrachen?", "end", "das end", "the end"});

    private final List<GamePlayer> order = new ArrayList<>();
    private String question;
    private List<String> answers;

    Quiz(Game game, List<GamePlayer> players, Consumer<List<GamePlayer>> onEnd) {
        super(game, players, onEnd);
    }

    @Override
    public String name() {
        return "Quiz";
    }

    @Override
    public String description() {
        return "Beantworte die Frage im Chat";
    }

    @Override
    protected void start() {
        List<String[]> pool = new ArrayList<>();
        for (Map<?, ?> m : game.plugin().getConfig().getMapList("quiz")) {
            Object f = m.get("frage"), a = m.get("antworten");
            if (f == null || !(a instanceof List<?> l) || l.isEmpty()) continue;
            String[] q = new String[l.size() + 1];
            q[0] = f.toString();
            for (int i = 0; i < l.size(); i++) q[i + 1] = String.valueOf(l.get(i));
            pool.add(q);
        }
        if (pool.isEmpty()) pool.addAll(DEFAULTS);
        String[] q = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
        question = q[0];
        answers = new ArrayList<>();
        for (int i = 1; i < q.length; i++) answers.add(norm(q[i]));
        all(p -> Msg.title(p, "<acc><bold>Quiz", "<txt>" + question, 300));
        game.broadcast("<acc><bold>Quiz:</bold> <txt>" + question + " <mut>– Antwort in den Chat!");
        later(() -> {
            game.broadcast("<mut>Lösung: <txt>" + answers.get(0));
            finish(order);
        }, 20L * 25);
    }

    private static String norm(String s) {
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT).trim(), Normalizer.Form.NFC);
        return n.replaceAll("[^\\p{L}\\p{N} ]", "").replaceAll("\\s+", " ").trim();
    }

    @Override
    public boolean wantsChat() {
        return running;
    }

    @Override
    public boolean chatAny() {
        return true;
    }

    @Override
    public void onChat(Player p, String msg) {
        GamePlayer gp = gp(p);
        if (!running || gp == null || order.contains(gp)) return;
        if (!answers.contains(norm(msg))) {
            Msg.bar(p, "<bad>Leider falsch.");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        order.add(gp);
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
        game.broadcast(gp.display() + " <ok>weiß es! (#" + order.size() + ")");
        if (order.size() >= Math.min(3, players.size())) {
            game.broadcast("<mut>Lösung: <txt>" + answers.get(0));
            finish(order);
        }
    }
}
