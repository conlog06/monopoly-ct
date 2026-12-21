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
        return switch (ThreadLocalRandom.current().nextInt(5)) {
            case 0 -> new Reaction(game, players, onEnd);
            case 1 -> new MathRace(game, players, onEnd);
            case 2 -> new FieldSprint(game, players, onEnd);
            case 3 -> new ClickMarathon(game, players, onEnd);
            default -> new SecretNumber(game, players, onEnd);
        };
    }
}
