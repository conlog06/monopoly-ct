package de.crafterteam.monopoly.bridge;

import de.crafterteam.monopoly.Monopoly;

import java.util.UUID;

/**
 * Netzwerk-Coins – immer das gemeinsame Lobby-Guthaben, wenn möglich:
 * 1. CoinAPI des LobbySystems (auf diesem Server), 2. direkt ls_players (MySQL), 3. lokal in stats.yml (ohne Netzwerk).
 */
public final class Coins {

    private final Monopoly plugin;

    public Coins(Monopoly plugin) {
        this.plugin = plugin;
    }

    public String mode() {
        if (plugin.lobby().coinsActive()) return "LobbySystem";
        if (plugin.db().coinsAvailable()) return "Datenbank";
        return "lokal";
    }

    /** Guthaben anzeigen (Callback im Hauptthread, -1 = unbekannt) */
    public void balance(org.bukkit.entity.Player p, java.util.function.Consumer<Long> done) {
        if (plugin.lobby().coinsActive()) {
            done.accept(plugin.lobby().getCoins(p));
            return;
        }
        if (plugin.db().coinsAvailable()) {
            plugin.db().balance(p.getUniqueId(), done);
            return;
        }
        done.accept(plugin.stats().localWallet(p.getUniqueId()));
    }

    /** Abziehen nur bei genug Guthaben (Callback im Hauptthread) */
    public void spend(UUID id, long amount, String reason, java.util.function.Consumer<Boolean> done) {
        if (amount <= 0) {
            done.accept(true);
            return;
        }
        if (plugin.lobby().coinsActive()) plugin.lobby().removeCoins(id, amount, reason, done);
        else if (plugin.db().coinsAvailable()) plugin.db().spend(id, amount, done);
        else done.accept(plugin.stats().spendLocalWallet(id, amount));
    }

    public void add(UUID id, long amount, String reason) {
        if (amount <= 0) return;
        if (plugin.lobby().coinsActive()) plugin.lobby().addCoins(id, amount, reason);
        else if (plugin.db().coinsAvailable()) plugin.db().addCoins(id, amount);
        else plugin.stats().addLocalWallet(id, amount);
    }
}
