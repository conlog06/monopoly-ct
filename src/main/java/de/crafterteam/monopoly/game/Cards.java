package de.crafterteam.monopoly.game;

import de.crafterteam.monopoly.board.BoardData;
import de.crafterteam.monopoly.board.FieldType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/** Ereignis- und Gemeinschaftskarten. */
public final class Cards {

    @FunctionalInterface
    public interface Effect {
        void apply(Game g, GamePlayer gp, Runnable done);
    }

    public record Card(String text, Effect effect) {
    }

    private Cards() {
    }

    public static Deque<Card> chance() {
        List<Card> l = new ArrayList<>();
        l.add(new Card("Rücke vor bis auf <ok>Los</ok>.", (g, gp, d) -> g.moveTo(gp, 0, true, d)));
        l.add(new Card("Rücke vor bis zur <#3B82F6>Schlossallee</#3B82F6>.", (g, gp, d) -> g.moveTo(gp, 39, true, d)));
        l.add(new Card("Rücke vor bis zum <#EF4444>Opernplatz</#EF4444>. Über Los gibt's Gehalt.", (g, gp, d) -> g.moveTo(gp, 24, true, d)));
        l.add(new Card("Rücke vor bis zur <#E879F9>Seestraße</#E879F9>. Über Los gibt's Gehalt.", (g, gp, d) -> g.moveTo(gp, 11, true, d)));
        l.add(new Card("Ab zum <txt>Südbahnhof</txt>! Über Los gibt's Gehalt.", (g, gp, d) -> g.moveTo(gp, 5, true, d)));
        for (int k = 0; k < 2; k++)
            l.add(new Card("Fahre zum nächsten <txt>Bahnhof</txt> – gehört er jemandem, zahlst du doppelte Miete.",
                    (g, gp, d) -> g.moveToNearest(gp, FieldType.RAILROAD, 2, d)));
        l.add(new Card("Ab zum nächsten <txt>Werk</txt> – gehört es jemandem, würfelst du und zahlst das Zehnfache.",
                (g, gp, d) -> g.moveToNearest(gp, FieldType.UTILITY, 10, d)));
        l.add(new Card("Die Bank schüttet eine Dividende aus: <ok>+50</ok>.", (g, gp, d) -> g.gain(gp.account, 50, d)));
        l.add(new Card("<acc>Gefängnis-frei-Karte!</acc> Behalte sie, bis du sie brauchst.", (g, gp, d) -> {
            gp.account.jailCards++;
            d.run();
        }));
        l.add(new Card("Gehe <txt>3 Felder</txt> zurück.", (g, gp, d) -> g.moveBy(gp, -3, d)));
        l.add(new Card("Gehe <bad>direkt ins Gefängnis</bad>. Nicht über Los.", (g, gp, d) -> {
            g.sendToJail(gp);
            d.run();
        }));
        l.add(new Card("Renovierung! Zahle <bad>25</bad> je Haus und <bad>100</bad> je Hotel.", (g, gp, d) -> g.repairs(gp, 25, 100, d)));
        l.add(new Card("Strafzettel wegen Rasens: <bad>-15</bad>.", (g, gp, d) -> g.payTax(gp, 15, d)));
        l.add(new Card("Du wirst Vorstand – zahle jedem Mitspieler <bad>50</bad>.", (g, gp, d) -> g.payEach(gp, 50, d)));
        l.add(new Card("Dein Bausparvertrag wird fällig: <ok>+150</ok>.", (g, gp, d) -> g.gain(gp.account, 150, d)));
        Collections.shuffle(l);
        return new ArrayDeque<>(l);
    }

    public static Deque<Card> chest() {
        List<Card> l = new ArrayList<>();
        l.add(new Card("Rücke vor bis auf <ok>Los</ok>.", (g, gp, d) -> g.moveTo(gp, 0, true, d)));
        l.add(new Card("Die Bank verrechnet sich zu deinen Gunsten: <ok>+200</ok>.", (g, gp, d) -> g.gain(gp.account, 200, d)));
        l.add(new Card("Arztrechnung: <bad>-50</bad>.", (g, gp, d) -> g.payTax(gp, 50, d)));
        l.add(new Card("Du verkaufst Aktien: <ok>+50</ok>.", (g, gp, d) -> g.gain(gp.account, 50, d)));
        l.add(new Card("<acc>Gefängnis-frei-Karte!</acc> Behalte sie, bis du sie brauchst.", (g, gp, d) -> {
            gp.account.jailCards++;
            d.run();
        }));
        l.add(new Card("Gehe <bad>direkt ins Gefängnis</bad>. Nicht über Los.", (g, gp, d) -> {
            g.sendToJail(gp);
            d.run();
        }));
        l.add(new Card("Urlaubsgeld: <ok>+100</ok>.", (g, gp, d) -> g.gain(gp.account, 100, d)));
        l.add(new Card("Steuerrückzahlung: <ok>+20</ok>.", (g, gp, d) -> g.gain(gp.account, 20, d)));
        l.add(new Card("Du hast Geburtstag – jeder Mitspieler schenkt dir <ok>10</ok>.", (g, gp, d) -> g.collectEach(gp, 10, d)));
        l.add(new Card("Deine Lebensversicherung zahlt aus: <ok>+100</ok>.", (g, gp, d) -> g.gain(gp.account, 100, d)));
        l.add(new Card("Krankenhausgebühren: <bad>-100</bad>.", (g, gp, d) -> g.payTax(gp, 100, d)));
        l.add(new Card("Schulgeld: <bad>-50</bad>.", (g, gp, d) -> g.payTax(gp, 50, d)));
        l.add(new Card("Beratungshonorar: <ok>+25</ok>.", (g, gp, d) -> g.gain(gp.account, 25, d)));
        l.add(new Card("Straßenausbesserung: <bad>40</bad> je Haus, <bad>115</bad> je Hotel.", (g, gp, d) -> g.repairs(gp, 40, 115, d)));
        l.add(new Card("Zweiter Platz beim Schönheitswettbewerb: <ok>+10</ok>.", (g, gp, d) -> g.gain(gp.account, 10, d)));
        l.add(new Card("Du erbst: <ok>+100</ok>.", (g, gp, d) -> g.gain(gp.account, 100, d)));
        Collections.shuffle(l);
        return new ArrayDeque<>(l);
    }

    /** Für Bot-/Debug-Zwecke: Anzahl Felder */
    static int size() {
        return BoardData.SIZE;
    }
}
