package de.crafterteam.monopoly.minigame;

import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Gui;
import de.crafterteam.monopoly.util.Items;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Geheimzahl: jeder wählt verdeckt 1–10 – die höchste Zahl, die nur einer gewählt hat, gewinnt. */
final class SecretNumber extends Minigame {

    private final Map<GamePlayer, Integer> picks = new HashMap<>();

    SecretNumber(Game game, List<GamePlayer> players, Consumer<List<GamePlayer>> onEnd) {
        super(game, players, onEnd);
    }

    @Override
    public String name() {
        return "Geheimzahl";
    }

    @Override
    public String description() {
        return "Höchste Zahl gewinnt – aber nur, wenn sie kein anderer wählt";
    }

    @Override
    protected void start() {
        all(this::reopen);
        later(this::resolve, 20L * 15);
    }

    @Override
    public boolean hasMenu() {
        return running;
    }

    @Override
    public void reopen(Player p) {
        GamePlayer gp = gp(p);
        if (!running || gp == null) return;
        Gui g = new Gui("secret", 3, "<acc><bold>Geheimzahl");
        g.fill();
        Integer mine = picks.get(gp);
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 21, 22, 23};
        for (int n = 1; n <= 10; n++) {
            int num = n;
            g.set(slots[n - 1], Items.glow(Items.amount(Items.make(mine != null && mine == n ? Material.LIME_CONCRETE : Material.PAPER, null,
                    "<acc><bold>" + n, mine != null ? "<mut>Du hast gewählt." : "<mut>Klicken zum Wählen"), n), mine != null && mine == n), q -> pick(q, gp, num));
        }
        g.open(p);
    }

    private void pick(Player p, GamePlayer gp, int n) {
        if (!running || picks.containsKey(gp)) return;
        picks.put(gp, n);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
        p.closeInventory();
        Msg.send(p, "<mut>Du hast <acc>" + n + " <mut>gewählt.");
        if (picks.size() >= players.size()) resolve();
    }

    private void resolve() {
        if (!running) return;
        all(p -> {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Gui g && "secret".equals(g.kind())) p.closeInventory();
        });
        Map<Integer, Integer> count = new HashMap<>();
        for (int n : picks.values()) count.merge(n, 1, Integer::sum);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<GamePlayer, Integer> e : picks.entrySet())
            sb.append(sb.isEmpty() ? "" : "<mut>, ").append(e.getKey().display()).append(" <acc>").append(e.getValue());
        if (!sb.isEmpty()) game.broadcast("<mut>Gewählt: " + sb);
        List<GamePlayer> r = new ArrayList<>();
        for (int n = 10; n >= 1; n--) {
            if (count.getOrDefault(n, 0) != 1) continue;
            for (Map.Entry<GamePlayer, Integer> e : picks.entrySet()) if (e.getValue() == n) r.add(e.getKey());
        }
        finish(r);
    }
}
