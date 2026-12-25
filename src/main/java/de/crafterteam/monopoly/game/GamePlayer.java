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
    /** Bots: Runde des letzten eigenen Handelsangebots */
    public int lastOfferRound = -10;
    /** AFK erkannt → ein Bot spielt weiter, bis der Spieler wieder etwas tut */
    public boolean afk;
    /** Zähler dieser Partie (Erfolge wie „3 Hotels in einer Partie“) */
    public final java.util.Map<de.crafterteam.monopoly.profile.Ev, Long> session = new java.util.EnumMap<>(de.crafterteam.monopoly.profile.Ev.class);

    /** Computergegner (kein echter Spieler) */
    public final boolean bot;

    public GamePlayer(UUID id, String name, Token token, int slot) {
        this(id, name, token, slot, false);
    }

    public GamePlayer(UUID id, String name, Token token, int slot, boolean bot) {
        this.id = id;
        this.name = name;
        this.token = token;
        this.slot = slot;
        this.bot = bot;
    }

    public Player player() {
        return bot ? null : Bukkit.getPlayer(id);
    }

    public boolean online() {
        if (bot) return true;
        Player p = player();
        return p != null && p.isOnline() && offlineSince == 0;
    }

    public String display() {
        return account.color.tag() + name;
    }
}
