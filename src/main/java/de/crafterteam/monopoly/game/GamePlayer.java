package de.crafterteam.monopoly.game;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;

/** Teilnehmer einer Runde. */
public final class GamePlayer {

    public final UUID id;
    public final String name;
    public final Token token;
    /** Platz auf dem Feld (0–5), damit Figuren nicht übereinander stehen */
    public final int slot;
    public Account account;
    public int position;
    public boolean jailed;
    public int jailTurns;
    public int doubles;
    /** seit wann offline (0 = online) */
    public long offlineSince;

    // Statistik dieser Runde
    public int bought, housesBuilt, minigamesWon;
    public long rentPaid, rentEarned;

    public GamePlayer(UUID id, String name, Token token, int slot) {
        this.id = id;
        this.name = name;
        this.token = token;
        this.slot = slot;
    }

    public Player player() {
        return Bukkit.getPlayer(id);
    }

    public boolean online() {
        Player p = player();
        return p != null && p.isOnline() && offlineSince == 0;
    }

    public String display() {
        return account.color.tag() + name;
    }
}
