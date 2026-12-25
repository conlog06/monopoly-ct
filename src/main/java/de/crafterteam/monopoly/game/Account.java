package de.crafterteam.monopoly.game;

import java.util.ArrayList;
import java.util.List;

/** Konto: ein Spieler (Solo-Modi) oder ein Team. Besitz und Geld hängen am Konto. */
public final class Account {

    public final int id;
    public final PlayerColor color;
    public final List<GamePlayer> members = new ArrayList<>();
    public String name;
    public long money;
    public int jailCards;
    public boolean bankrupt;
    /** Platzierung (1 = Sieger), 0 = noch im Spiel */
    public int place;
    /** offener Bankkredit (Rückzahlbetrag inkl. Zinsen) und Fälligkeitsrunde */
    public long loan;
    public int loanDue;
    /** mietfrei bei Konto (id) bis einschließlich Runde */
    public final java.util.Map<Integer, Integer> rentFree = new java.util.HashMap<>();

    public Account(int id, PlayerColor color, String name, long money) {
        this.id = id;
        this.color = color;
        this.name = name;
        this.money = money;
    }

    public String display() {
        return color.tag() + name;
    }

    public boolean team() {
        return members.size() > 1;
    }

    /** Nur Bots im Konto (keine echten Spieler)? */
    public boolean botOnly() {
        for (GamePlayer gp : members) if (!gp.bot) return false;
        return !members.isEmpty();
    }

    public boolean anyOnline() {
        for (GamePlayer gp : members) if (gp.online()) return true;
        return false;
    }
}
