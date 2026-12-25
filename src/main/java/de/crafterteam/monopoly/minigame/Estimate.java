package de.crafterteam.monopoly.minigame;

import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** Schätzfrage: jeder tippt einmal eine Zahl – wer am nächsten dran ist, gewinnt. */
final class Estimate extends Minigame {

    private record Q(String text, long answer) {
    }

    private static final List<Q> QUESTIONS = List.of(
            new Q("Wie viele Felder hat ein Monopoly-Brett?", 40),
            new Q("In welchem Jahr kam Minecraft offiziell (Version 1.0) heraus?", 2011),
            new Q("Wie viele Blöcke hoch ist die Bauhöhe in der Overworld (von -64 bis 320)?", 384),
            new Q("Wie viele Häuser gibt es im klassischen Monopoly?", 32),
            new Q("Wie viel kostet die Schlossallee?", 400),
            new Q("Wie viele Sekunden dauert ein Minecraft-Tag?", 1200),
            new Q("Wie viele Tasten hat ein normales Klavier?", 88),
            new Q("Wie viele Länder gibt es in der EU?", 27),
            new Q("Wie viele Minuten hat ein Tag?", 1440),
            new Q("Wie hoch ist der Eiffelturm in Metern (mit Antenne)?", 330),
            new Q("Wie viele Knochen hat ein erwachsener Mensch?", 206),
            new Q("In welchem Jahr erschien das erste Monopoly-Spiel bei Parker Brothers?", 1935),
            new Q("Wie viele Bundesländer hat Deutschland?", 16),
            new Q("Wie lang ist ein Marathon in Metern?", 42195));

    private final Map<GamePlayer, Long> guesses = new LinkedHashMap<>();
    private Q q;

    Estimate(Game game, List<GamePlayer> players, Consumer<List<GamePlayer>> onEnd) {
        super(game, players, onEnd);
    }

    @Override
    public String name() {
        return "Schätzfrage";
    }

    @Override
    public String description() {
        return "Eine Zahl in den Chat – wer am nächsten dran ist, gewinnt";
    }

    @Override
    protected void start() {
        q = QUESTIONS.get(ThreadLocalRandom.current().nextInt(QUESTIONS.size()));
        game.broadcast("<acc><bold>Schätzfrage:</bold> <txt>" + q.text() + " <dim>(eine Zahl in den Chat, nur ein Versuch)");
        all(p -> Msg.title(p, "<acc><bold>Schätzfrage", "<txt>" + q.text(), 100));
        later(this::end, 20L * 25);
    }

    @Override
    public boolean wantsChat() {
        return running;
    }

    @Override
    public void onChat(Player p, String msg) {
        GamePlayer gp = gp(p);
        if (!running || gp == null) return;
        if (guesses.containsKey(gp)) {
            Msg.bar(p, "<mut>Du hast schon getippt.");
            return;
        }
        long v;
        try {
            v = Long.parseLong(msg.trim());
        } catch (NumberFormatException e) {
            return;
        }
        guesses.put(gp, v);
        Msg.send(p, "<mut>Dein Tipp: <acc>" + v);
        game.broadcast(gp.display() + " <mut>hat getippt.");
        if (guesses.size() >= players.size()) end();
    }

    private void end() {
        if (!running) return;
        List<GamePlayer> r = new ArrayList<>(guesses.keySet());
        r.sort(Comparator.comparingLong(g -> Math.abs(guesses.get(g) - q.answer())));
        StringBuilder sb = new StringBuilder();
        for (GamePlayer g : r) sb.append(sb.isEmpty() ? "" : "<mut>, ").append(g.display()).append(" <acc>").append(guesses.get(g));
        game.broadcast("<mut>Richtig: <ok><bold>" + q.answer() + "</bold>" + (sb.isEmpty() ? "" : " <mut>– Tipps: " + sb));
        finish(r);
    }
}
