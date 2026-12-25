package de.crafterteam.monopoly.minigame;

import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

public final class Minigames {

    private Minigames() {
    }

    public static Minigame random(Game game, List<GamePlayer> players, Consumer<List<GamePlayer>> onEnd) {
        java.util.List<String> all = new java.util.ArrayList<>(java.util.List.of("reaktion", "kopfrechnen", "feldsprint", "klickmarathon", "geheimzahl", "spleef", "quiz", "tntrun", "wortsalat", "schaetzfrage"));
        for (String d : game.plugin().getConfig().getStringList("minigames.disabled")) all.remove(d.toLowerCase(java.util.Locale.ROOT));
        if (all.isEmpty()) all.add("reaktion");
        return switch (all.get(ThreadLocalRandom.current().nextInt(all.size()))) {
            case "kopfrechnen" -> new MathRace(game, players, onEnd);
            case "feldsprint" -> new FieldSprint(game, players, onEnd);
            case "klickmarathon" -> new ClickMarathon(game, players, onEnd);
            case "geheimzahl" -> new SecretNumber(game, players, onEnd);
            case "spleef" -> new Spleef(game, players, onEnd);
            case "quiz" -> new Quiz(game, players, onEnd);
            case "tntrun" -> new TntRun(game, players, onEnd);
            case "wortsalat" -> new WordScramble(game, players, onEnd);
            case "schaetzfrage" -> new Estimate(game, players, onEnd);
            default -> new Reaction(game, players, onEnd);
        };
    }
}
