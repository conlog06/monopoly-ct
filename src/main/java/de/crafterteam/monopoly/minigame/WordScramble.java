package de.crafterteam.monopoly.minigame;

import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** Wortsalat: Buchstaben eines Monopoly-Worts sind vertauscht – wer es zuerst in den Chat schreibt, gewinnt. */
final class WordScramble extends Minigame {

    private static final List<String> WORDS = List.of(
            "SCHLOSSALLEE", "PARKSTRASSE", "BAHNHOF", "GEFAENGNIS", "HYPOTHEK", "AUKTION", "WUERFEL", "HOTEL",
            "WOLKENKRATZER", "MIETE", "STEUER", "ELEKTRIZITAETSWERK", "WASSERWERK", "OPERNPLATZ", "MONOPOL",
            "BANKROTT", "GEMEINSCHAFT", "EREIGNIS", "STRASSE", "VERMOEGEN", "KREDIT", "SPIELFIGUR", "HANDEL");

    private final List<GamePlayer> winners = new ArrayList<>();
    private String word;

    WordScramble(Game game, List<GamePlayer> players, Consumer<List<GamePlayer>> onEnd) {
        super(game, players, onEnd);
    }

    @Override
    public String name() {
        return "Wortsalat";
    }

    @Override
    public String description() {
        return "Ordne die Buchstaben – schreib das Wort in den Chat";
    }

    @Override
    protected void start() {
        word = WORDS.get(ThreadLocalRandom.current().nextInt(WORDS.size()));
        String mixed;
        do {
            List<Character> cs = new ArrayList<>();
            for (char c : word.toCharArray()) cs.add(c);
            Collections.shuffle(cs);
            StringBuilder sb = new StringBuilder();
            for (char c : cs) sb.append(c);
            mixed = sb.toString();
        } while (mixed.equals(word));
        String show = String.join(" ", mixed.split(""));
        game.broadcast("<acc><bold>Wortsalat:</bold> <txt>" + show + " <dim>(" + word.length() + " Buchstaben, ä = ae)");
        String shown = mixed;
        all(p -> Msg.title(p, "<acc>" + shown, "<mut>Schreib das Wort in den Chat!", 100));
        later(() -> game.broadcast("<mut>Tipp: Es beginnt mit <acc>" + word.charAt(0) + "<mut>."), 20L * 15);
        later(this::end, 20L * 35);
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
        if (!running || gp == null || winners.contains(gp)) return;
        String guess = msg.trim().toUpperCase(Locale.GERMAN).replace("Ä", "AE").replace("Ö", "OE").replace("Ü", "UE").replace("ß", "SS").replace(" ", "");
        if (!guess.equals(word)) {
            Msg.bar(p, "<bad>Leider falsch.");
            return;
        }
        winners.add(gp);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
        game.broadcast(gp.display() + " <ok>hat es als #" + winners.size() + " gelöst!");
        if (winners.size() >= Math.min(3, players.size())) end();
    }

    private void end() {
        if (!running) return;
        game.broadcast("<mut>Das Wort war <acc>" + word + "<mut>.");
        finish(new ArrayList<>(winners));
    }
}
