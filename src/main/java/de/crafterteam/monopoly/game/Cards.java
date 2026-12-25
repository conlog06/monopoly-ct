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

    public static Deque<Card> chance(List<Card> extra) {
        List<Card> l = new ArrayList<>(extra);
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

    /** Winter-Event: Weihnachtskarten (je die Hälfte in Ereignis und Gemeinschaft) */
    public static List<Card> winter(boolean chanceDeck) {
        List<Card> l = new ArrayList<>();
        if (chanceDeck) {
            l.add(new Card("<#7DD3FC>❄ Frohe Weihnachten!</#7DD3FC> Die Bank verteilt Geschenke: <ok>+100</ok>.", (g, gp, d) -> g.gain(gp.account, 100, d)));
            l.add(new Card("<#7DD3FC>❄ Glatteis!</#7DD3FC> Du rutschst <txt>2 Felder</txt> zurück.", (g, gp, d) -> g.moveBy(gp, -2, d)));
            l.add(new Card("<#7DD3FC>❄ Der Weihnachtsmann</#7DD3FC> bringt dir eine <acc>Gefängnis-frei-Karte</acc>.", (g, gp, d) -> {
                gp.account.jailCards++;
                d.run();
            }));
        } else {
            l.add(new Card("<#7DD3FC>❄ Wichteln:</#7DD3FC> Jeder Mitspieler schenkt dir <ok>20</ok>.", (g, gp, d) -> g.collectEach(gp, 20, d)));
            l.add(new Card("<#7DD3FC>❄ Heizkosten</#7DD3FC> im Winter: <bad>-60</bad>.", (g, gp, d) -> g.payTax(gp, 60, d)));
            l.add(new Card("<#7DD3FC>❄ Glühwein</#7DD3FC> für alle – zahle jedem Mitspieler <bad>10</bad>.", (g, gp, d) -> g.payEach(gp, 10, d)));
        }
        return l;
    }

    public static Deque<Card> chest(List<Card> extra) {
        List<Card> l = new ArrayList<>(extra);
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

    /**
     * Eigene Karten aus der Config. Jede Karte: text + aktion + wert.
     * aktion: geld (+wert), zahlen (−wert, Topf), feld (vorrücken bis Feld wert), zurueck (wert Felder zurück),
     * gefaengnis, freikarte, jeder-zahlt (jeder Mitspieler zahlt dir wert), an-jeden (du zahlst jedem wert)
     */
    public static List<Card> custom(List<java.util.Map<?, ?>> raw) {
        List<Card> out = new ArrayList<>();
        if (raw == null) return out;
        for (java.util.Map<?, ?> m : raw) {
            Object t = m.get("text"), a = m.get("aktion"), w = m.get("wert");
            if (t == null || a == null) continue;
            String text = t.toString();
            int v = w instanceof Number n ? n.intValue() : 0;
            Effect e = switch (a.toString().toLowerCase(java.util.Locale.ROOT)) {
                case "geld" -> (g, gp, d) -> g.gain(gp.account, v, d);
                case "zahlen" -> (g, gp, d) -> g.payTax(gp, v, d);
                case "feld" -> (g, gp, d) -> g.moveTo(gp, Math.floorMod(v, BoardData.SIZE), true, d);
                case "zurueck", "zurück" -> (g, gp, d) -> g.moveBy(gp, -Math.abs(v), d);
                case "gefaengnis", "gefängnis" -> (g, gp, d) -> {
                    g.sendToJail(gp);
                    d.run();
                };
                case "freikarte" -> (g, gp, d) -> {
                    gp.account.jailCards++;
                    d.run();
                };
                case "jeder-zahlt" -> (g, gp, d) -> g.collectEach(gp, v, d);
                case "an-jeden" -> (g, gp, d) -> g.payEach(gp, v, d);
                default -> null;
            };
            if (e != null) out.add(new Card(text, e));
        }
        return out;
    }

    /** Für Bot-/Debug-Zwecke: Anzahl Felder */
    static int size() {
        return BoardData.SIZE;
    }
}
