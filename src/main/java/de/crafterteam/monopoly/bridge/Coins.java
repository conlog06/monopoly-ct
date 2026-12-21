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

    public void add(UUID id, long amount, String reason) {
        if (amount <= 0) return;
        if (plugin.lobby().coinsActive()) plugin.lobby().addCoins(id, amount, reason);
        else if (plugin.db().coinsAvailable()) plugin.db().addCoins(id, amount);
        else plugin.stats().addLocalWallet(id, amount);
    }
}
