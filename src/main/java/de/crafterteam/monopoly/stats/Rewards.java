package de.crafterteam.monopoly.stats;

import de.crafterteam.monopoly.Monopoly;
import de.crafterteam.monopoly.game.Account;
import de.crafterteam.monopoly.game.Arena;
import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.entity.Player;

import java.util.EnumMap;
import java.util.Map;

/** Nach der Partie: Statistiken, Netzwerk-Coins und Lobby-XP verteilen. */
public final class Rewards {

    private final Monopoly plugin;

    public Rewards(Monopoly plugin) {
        this.plugin = plugin;
    }

    public void gameOver(Arena arena, Game game, Account winner, Map<Account, Long> worth) {
        var cfg = plugin.getConfig();
        long winCoins = cfg.getLong("rewards.win-coins", 100), playCoins = cfg.getLong("rewards.play-coins", 20),
                mgCoins = cfg.getLong("rewards.minigame-coins", 10), winXp = cfg.getLong("rewards.win-xp", 150), playXp = cfg.getLong("rewards.play-xp", 40);
        boolean bots = false;
        for (GamePlayer gp : game.players()) if (gp.bot) bots = true;
        if (bots && !cfg.getBoolean("bots.rewards", false)) {
            for (GamePlayer gp : game.players()) {
                Player p = gp.player();
                if (p != null) Msg.send(p, "<mut>Runde mit Bots – keine Coins, XP oder Statistiken.");
            }
            return;
        }
        for (GamePlayer gp : game.players()) {
            if (gp.bot) continue;
            boolean won = winner != null && gp.account == winner;
            long coins = playCoins + (won ? winCoins : 0) + gp.minigamesWon * mgCoins;
            long xp = playXp + (won ? winXp : 0);
            Map<Stats.Stat, Long> d = new EnumMap<>(Stats.Stat.class);
            d.put(Stats.Stat.GAMES, 1L);
            d.put(Stats.Stat.WINS, won ? 1L : 0L);
            d.put(Stats.Stat.BANKRUPT, gp.account.bankrupt ? 1L : 0L);
            d.put(Stats.Stat.BOUGHT, (long) gp.bought);
            d.put(Stats.Stat.HOUSES, (long) gp.housesBuilt);
            d.put(Stats.Stat.RENT_PAID, gp.rentPaid);
            d.put(Stats.Stat.RENT_EARNED, gp.rentEarned);
            d.put(Stats.Stat.BEST_WORTH, worth.getOrDefault(gp.account, 0L));
            d.put(Stats.Stat.MINIGAMES, (long) gp.minigamesWon);
            d.put(Stats.Stat.COINS, coins);
            plugin.stats().add(gp.id, gp.name, d);
            plugin.stats().addWeekly(gp.id, gp.name, won);
            plugin.coins().add(gp.id, coins, "Monopoly " + (won ? "Sieg" : "Partie"));
            plugin.lobby().addStats(gp.id, gp.name, won ? 1 : 0, gp.bought, gp.account.bankrupt ? 1 : 0, 1);
            plugin.lobby().addXp(gp.id, xp);
            Player p = gp.player();
            if (p != null)
                Msg.send(p, "<mut>Belohnung: <acc>+" + coins + " Coins <dim>| <info>+" + xp + " XP"
                        + (gp.account.place > 0 ? " <dim>| <mut>Platz <txt>#" + gp.account.place : ""));
        }
    }
}
