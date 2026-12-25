package de.crafterteam.monopoly.game;

import de.crafterteam.monopoly.board.BoardData;
import de.crafterteam.monopoly.board.ColorGroup;
import de.crafterteam.monopoly.board.Field;
import de.crafterteam.monopoly.board.FieldType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Entscheidungen der Computergegner: kaufen, bauen, bieten, handeln, Gefängnis. */
final class BotBrain {

    /** Notgroschen, den ein Bot nach Käufen behalten will */
    private static final long RESERVE = 150;
    /** Notgroschen beim Bauen */
    private static final long BUILD_RESERVE = 250;

    private BotBrain() {
    }

    static void turn(Game g, GamePlayer bot) {
        switch (g.phase()) {
            case ROLL -> {
                develop(g, bot);
                if (bot.jailed && !g.rolledThisTurn()) {
                    // früh im Spiel lieber raus (Straßen kaufen), später sitzen bleiben (keine Miete zahlen)
                    boolean pay = g.round() < 12 && bot.account.money > 300;
                    if (bot.account.jailCards > 0 || pay) g.botJail(bot, pay);
                }
                g.botRoll(bot);
            }
            case DECIDE -> {
                Field f = g.pendingBuy();
                if (f == null) return;
                if (wantBuy(g, bot.account, f)) g.botBuy(bot);
                else g.botDecline(bot);
            }
            case DEBT -> g.botDebt();
            case END -> {
                // eigenes Angebot offen → auf Antwort warten
                if (g.offer() != null && g.offer().from == bot.account) return;
                develop(g, bot);
                if (maybeOffer(g, bot)) return;
                g.botEnd(bot);
            }
            default -> {
            }
        }
    }

    private static boolean wantBuy(Game g, Account a, Field f) {
        if (a.money < f.price()) return false;
        if (completes(g, a, f)) return true;
        // blockiert eine Gruppe, die ein anderer fast voll hat
        for (Account o : g.accounts()) if (o != a && !o.bankrupt && f.group() != null && missingOne(g, o, f)) return true;
        return a.money - f.price() >= RESERVE;
    }

    private static boolean completes(Game g, Account a, Field f) {
        if (f.group() == null) return false;
        for (Field o : BoardData.group(f.group())) if (o.index() != f.index() && g.owner(o.index()) != a) return false;
        return true;
    }

    private static boolean missingOne(Game g, Account o, Field f) {
        if (f.group() == null) return false;
        int owned = 0, total = 0;
        for (Field x : BoardData.group(f.group())) {
            total++;
            if (g.owner(x.index()) == o) owned++;
        }
        return owned == total - 1;
    }

    /** Häuser bauen, solange genug Geld übrig bleibt (höchstens 4 pro Zug) */
    private static void develop(Game g, GamePlayer bot) {
        Account a = bot.account;
        for (int n = 0; n < 4; n++) {
            List<Field> options = new ArrayList<>();
            for (Field f : BoardData.FIELDS)
                if (f.type() == FieldType.PROPERTY && g.owner(f.index()) == a && g.canBuild(a, f) == null
                        && a.money - g.houseCost(f) >= BUILD_RESERVE) options.add(f);
            if (options.isEmpty()) return;
            // teuerste Gruppe zuerst (höchste Mieten), dabei immer das am wenigsten bebaute Feld
            options.sort(Comparator.comparingInt((Field f) -> -f.group().houseCost).thenComparingInt(f -> g.houses(f.index())));
            if (!g.botBuild(bot, options.get(0))) return;
        }
    }

    /**
     * Bot bietet einem echten Spieler Geld für die eine Straße, die ihm zur Farbgruppe fehlt
     * (höchstens alle 3 Runden). @return true, wenn ein Angebot läuft
     */
    static boolean maybeOffer(Game g, GamePlayer bot) {
        if (!bot.bot || g.offer() != null || g.round() - bot.lastOfferRound < 3) return false;
        Account a = bot.account;
        for (Field f : BoardData.ownable()) {
            if (f.group() == null || !f.group().buildable()) continue;
            Account o = g.owner(f.index());
            if (o == null || o == a || o.bankrupt || o.botOnly() || !o.anyOnline() || g.mortgaged(f.index())) continue;
            if (!completes(g, a, f)) continue;
            long price = Math.min(Math.round(f.price() * 1.6 / 10.0) * 10, a.money - RESERVE);
            if (price < f.price() * 1.2) continue;
            Trade t = new Trade(a, o);
            t.take.add(f.index());
            t.giveMoney = price;
            if (t.validate(g) != null) continue;
            bot.lastOfferRound = g.round();
            g.botPropose(t);
            return g.offer() == t;
        }
        return false;
    }

    /** Jede Sekunde während einer Auktion */
    static void auction(Game g, Auction au) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (Account a : new ArrayList<>(au.active())) {
            if (!a.botOnly() || a == au.leader()) continue;
            if (r.nextInt(100) < 35) continue; // nicht alle gleichzeitig
            Field f = au.field();
            double factor = completes(g, a, f) ? 1.25 : 0.9;
            long limit = Math.min((long) (f.price() * factor), a.money - 80);
            long inc = au.highest() < f.price() / 2 ? 50 : 10;
            if (au.nextBid(inc) <= limit) au.botBid(a, inc);
            else if (au.nextBid(10) <= limit) au.botBid(a, 10);
            else au.botPass(a);
        }
    }

    /** Handelsangebot an einen Bot: 0 = annehmen, >0 = so viel Geld fehlt noch, -1 = nein (Reserve). */
    static long tradeGap(Game g, Trade t) {
        Account bot = t.to, other = t.from;
        // Mietfreiheit: bekommen ≈ 30 je Runde wert, gewähren kostet ≈ 40 je Runde
        double get = t.giveMoney + t.giveFree * 30.0, give = t.takeMoney + t.takeFree * 40.0;
        for (int i : t.give) get += value(g, bot, i);
        for (int i : t.take) {
            give += value(g, bot, i);
            // gibt er dem anderen die letzte Straße einer Gruppe, will er einen Aufpreis
            Field f = BoardData.get(i);
            if (f.group() != null && f.group() != ColorGroup.UTILITY && missingOneAfter(g, other, t, f)) give += f.price() * 1.5;
        }
        if (bot.money + t.giveMoney - t.takeMoney < RESERVE / 2) return -1;
        double need = give * 1.1 - get;
        if (need <= 0 && (get > 0 || give == 0)) return 0;
        return Math.max(10, (long) Math.ceil(need / 10.0) * 10);
    }

    private static double value(Game g, Account a, int i) {
        Field f = BoardData.get(i);
        double v = g.mortgaged(i) ? f.price() * 0.55 : f.price();
        if (completes(g, a, f)) v *= 2;
        return v;
    }

    /** Hätte other nach dem Tausch die komplette Gruppe von f? */
    private static boolean missingOneAfter(Game g, Account other, Trade t, Field f) {
        for (Field x : BoardData.group(f.group())) {
            boolean ownsAfter = g.owner(x.index()) == other && !t.give.contains(x.index()) || t.take.contains(x.index());
            if (!ownsAfter) return false;
        }
        return true;
    }
}
