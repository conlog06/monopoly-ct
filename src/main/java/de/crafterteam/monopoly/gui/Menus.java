package de.crafterteam.monopoly.gui;

import de.crafterteam.monopoly.board.BoardData;
import de.crafterteam.monopoly.board.ColorGroup;
import de.crafterteam.monopoly.board.Field;
import de.crafterteam.monopoly.board.FieldType;
import de.crafterteam.monopoly.game.Account;
import de.crafterteam.monopoly.game.Arena;
import de.crafterteam.monopoly.game.Auction;
import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.game.Mode;
import de.crafterteam.monopoly.game.PlayerColor;
import de.crafterteam.monopoly.game.Token;
import de.crafterteam.monopoly.game.Trade;
import de.crafterteam.monopoly.util.Gui;
import de.crafterteam.monopoly.util.Items;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Alle Klick-Menüs. */
public final class Menus {

    private static final Map<UUID, Trade> drafts = new HashMap<>();

    private Menus() {
    }

    private static ItemStack pane() {
        return Items.make(Material.BLACK_STAINED_GLASS_PANE, null, " ");
    }

    private static void click(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
    }

    // ══════════════════════════════════════════════════════════════
    //  Felder als Items
    // ══════════════════════════════════════════════════════════════

    public static Material icon(Field f) {
        if (f.type() == FieldType.PROPERTY) return f.group().block;
        return switch (f.type()) {
            case RAILROAD -> Material.MINECART;
            case UTILITY -> f.index() == 12 ? Material.REDSTONE_LAMP : Material.WATER_BUCKET;
            case CHANCE -> Material.ORANGE_GLAZED_TERRACOTTA;
            case CHEST -> Material.CHEST;
            case TAX -> Material.GOLD_INGOT;
            case GO -> Material.LIME_CONCRETE;
            case JAIL -> Material.IRON_BARS;
            case FREE_PARKING -> Material.EMERALD_BLOCK;
            case GO_TO_JAIL -> Material.RED_CONCRETE;
            default -> Material.PAPER;
        };
    }

    public static List<String> lore(Game g, Field f) {
        List<String> l = new ArrayList<>();
        switch (f.type()) {
            case PROPERTY -> {
                l.add("<mut>Preis <acc>" + Msg.money(f.price()) + " <dim>| <mut>Haus <txt>" + Msg.money(f.houseCost()));
                l.add("<mut>Miete <txt>" + Msg.money(f.rents()[0]) + " <dim>(Gruppe komplett: ×2)");
                for (int h = 1; h <= 4; h++) l.add("<mut>  " + h + " Haus" + (h > 1 ? "er" : "") + ": <txt>" + Msg.money(f.rents()[h]));
                l.add("<mut>  Hotel: <txt>" + Msg.money(f.rents()[5]));
                if (g != null && g.mode() == de.crafterteam.monopoly.game.Mode.MEGA)
                    l.add("<#C084FC>  Wolkenkratzer: <txt>" + Msg.money(Math.round(f.rents()[5] * 1.5 / 10.0) * 10) + " <dim>(" + Msg.money(f.houseCost() * 2L) + ")");
            }
            case RAILROAD -> {
                l.add("<mut>Preis <acc>" + Msg.money(f.price()));
                l.add("<mut>Miete: 25 / 50 / 100 / 200 <dim>(1–4 Bahnhöfe)");
            }
            case UTILITY -> {
                l.add("<mut>Preis <acc>" + Msg.money(f.price()));
                l.add("<mut>Miete: 4× Wurf, mit beiden Werken 10× Wurf");
            }
            case TAX -> l.add("<bad>" + Msg.money(f.price()));
            default -> {
            }
        }
        if (g != null && f.type().ownable()) {
            Account o = g.owner(f.index());
            l.add("");
            if (o == null) l.add("<ok>Frei – gehört der Bank");
            else {
                l.add("<mut>Besitzer: " + o.display());
                int h = g.houses(f.index());
                if (h > 0) l.add("<mut>Bebaut: " + (h >= 6 ? "<#C084FC>Wolkenkratzer" : h >= 5 ? "<bad>Hotel" : "<ok>" + h + " Haus" + (h > 1 ? "er" : "")));
                if (g.mortgaged(f.index())) l.add("<bad>Belastet <dim>(Ablösen: " + Msg.money(f.unmortgage()) + ")");
                else if (f.type() != FieldType.UTILITY) l.add("<mut>Aktuelle Miete: <acc>" + Msg.money(g.baseRent(f)));
            }
        }
        return l;
    }

    public static ItemStack fieldItem(Game g, Field f, String... extra) {
        List<String> l = lore(g, f);
        for (String e : extra) l.add(e);
        ItemStack it = Items.make(icon(f), null, f.display(), l);
        if (g != null && f.type().ownable() && g.houses(f.index()) > 0) Items.amount(it, g.houses(f.index()));
        return it;
    }

    // ══════════════════════════════════════════════════════════════
    //  Wartebereich
    // ══════════════════════════════════════════════════════════════

    public static void vote(Player p, Arena a) {
        Gui g = new Gui(3, "<acc><bold>Modus wählen");
        g.fill();
        int[] slots = {10, 11, 13, 15, 16, 22};
        Mode[] modes = Mode.values();
        Mode mine = a.vote(p);
        for (int i = 0; i < modes.length; i++) {
            Mode m = modes[i];
            int votes = a.votes(m);
            ItemStack it = Items.make(m.icon, null, m.display() + "<bold>", "<mut>" + m.line1, "<mut>" + m.line2, "",
                    "<txt>Stimmen: <acc>" + votes, mine == m ? "<ok>✔ Deine Wahl" : "<dim>Klicken zum Abstimmen");
            g.set(slots[i], Items.glow(it, mine == m), q -> {
                a.vote(q, m);
                click(q);
                vote(q, a);
            });
        }
        g.open(p);
    }

    public static void token(Player p, Arena a) {
        Gui g = new Gui(3, "<pri><bold>Spielfigur wählen");
        g.fill();
        int slot = 9;
        Token mine = a.token(p);
        var prof = de.crafterteam.monopoly.Monopoly.getPlugin(de.crafterteam.monopoly.Monopoly.class).profiles().get(p);
        for (Token t : Token.values()) {
            if (slot >= 27) break;
            if (t.price > 0 && !prof.owned.contains("token:" + t.name())) continue;
            if (t.winter && !de.crafterteam.monopoly.util.Season.winter(a.plugin())) continue;
            boolean taken = t.unique() && a.tokenTaken(t, p);
            ItemStack it = t == Token.KOPF ? Items.head(p, null, "<txt>" + t.label, List.of()) : Items.make(t.item, null, "<txt>" + t.label);
            List<String> lore = new ArrayList<>();
            lore.add(mine == t ? "<ok>✔ Ausgewählt" : taken ? "<bad>Schon vergeben" : "<dim>Klicken zum Wählen");
            it = Items.make(it.getType(), null, (taken ? "<dim>" : "<txt>") + t.label, lore);
            if (t == Token.KOPF) it = Items.head(p, null, "<txt>" + t.label, lore);
            g.set(slot++, Items.glow(it, mine == t), q -> {
                if (a.token(q, t)) click(q);
                else q.playSound(q.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                token(q, a);
            });
        }
        g.open(p);
    }

    public static void team(Player p, Arena a) {
        Gui g = new Gui(3, "<info><bold>Team wählen");
        g.fill();
        Integer mine = a.team(p);
        PlayerColor[] colors = PlayerColor.values();
        int teams = Math.max(2, (a.maxPlayers() + 1) / 2);
        int[] slots = {10, 12, 14, 16, 11, 15};
        for (int t = 0; t < teams && t < colors.length && t < slots.length; t++) {
            int team = t;
            PlayerColor c = colors[t];
            List<String> lore = new ArrayList<>();
            for (String n : a.teamMembers(t)) lore.add(c.tag() + "● <txt>" + n);
            if (lore.isEmpty()) lore.add("<dim>leer");
            lore.add("");
            lore.add(mine != null && mine == t ? "<ok>✔ Dein Team" : "<dim>Klicken zum Beitreten");
            g.set(slots[t], Items.glow(Items.make(c.wool, null, c.tag() + "<bold>Team " + c.label, lore), mine != null && mine == t), q -> {
                if (a.team(q, team)) click(q);
                else q.playSound(q.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                team(q, a);
            });
        }
        g.set(22, Items.make(Material.BARRIER, null, "<mut>Zufällig", "<dim>Teams werden beim Start aufgefüllt"), q -> {
            a.team(q, -1);
            click(q);
            team(q, a);
        });
        g.open(p);
    }

    public static void houseRules(Player p, Arena a) {
        Gui g = new Gui("houserules", 3, "<pri><bold>Hausregeln – Abstimmung");
        g.fill();
        var active = a.activeRules();
        int slot = 10;
        for (de.crafterteam.monopoly.game.Rule r : de.crafterteam.monopoly.game.Rule.values()) {
            boolean mine = a.ruleVote(p, r), on = active.contains(r);
            g.set(slot++, Items.glow(Items.make(r.icon, null, (on ? "<ok>✔ " : "<txt>") + r.label, "<mut>" + r.text, "",
                    "<txt>Stimmen: <acc>" + a.ruleVotes(r) + "<dim>/" + a.playerCount() + " <dim>(Mehrheit nötig)",
                    mine ? "<ok>Du bist dafür – Klick zum Zurücknehmen" : "<dim>Klick: dafür stimmen"), on), q -> {
                a.toggleRule(q, r);
                click(q);
                houseRules(q, a);
            });
        }
        g.open(p);
    }

    public static void rules(Player p) {
        Gui g = new Gui(3, "<txt><bold>Spielregeln");
        g.fill();
        g.set(10, Items.make(Material.LIME_DYE, null, "<ok><bold>Dein Zug", "<mut>Würfeln → Figur läuft → Feld wird ausgeführt.",
                "<mut>Freie Straße: kaufen oder versteigern.", "<mut>Pasch: nochmal würfeln (3× = Gefängnis)."), null);
        g.set(12, Items.make(Material.BRICKS, null, "<acc><bold>Bauen", "<mut>Besitzt du alle Straßen einer Farbe,",
                "<mut>darfst du gleichmäßig Häuser bauen.", "<mut>Nach 4 Häusern kommt das Hotel."), null);
        g.set(14, Items.make(Material.EMERALD, null, "<pri><bold>Handeln", "<mut>In deinem Zug kannst du Straßen und Geld",
                "<mut>mit anderen tauschen."), null);
        g.set(16, Items.make(Material.TNT, null, "<bad><bold>Pleite?", "<mut>Verkaufe Häuser oder nimm Hypotheken auf.",
                "<mut>Reicht das nicht, bist du bankrott."), null);
        g.open(p);
    }

    // ══════════════════════════════════════════════════════════════
    //  Entscheidungen im Zug
    // ══════════════════════════════════════════════════════════════

    public static void buy(Player p, Game game, Field f) {
        GamePlayer gp = game.player(p.getUniqueId());
        if (gp == null) return;
        Gui g = new Gui("buy", 3, "<acc><bold>" + f.name() + " kaufen?");
        g.fill();
        g.set(13, fieldItem(game, f), null);
        boolean afford = gp.account.money >= f.price();
        g.set(11, afford ? Items.make(Material.LIME_CONCRETE, null, "<ok><bold>Kaufen für " + Msg.money(f.price()),
                        "<mut>Dein Geld: <txt>" + Msg.money(gp.account.money))
                : Items.make(Material.GRAY_CONCRETE, null, "<dim>Kaufen für " + Msg.money(f.price()), "<bad>Zu wenig Geld",
                "<mut>Tipp: Hypotheken im Besitz-Menü"), q -> game.buy(q));
        g.set(15, Items.make(Material.GOLDEN_HELMET, null, "<acc><bold>Versteigern", "<mut>Alle Spieler bieten mit"), q -> game.declineBuy(q));
        g.set(22, Items.make(Material.CHEST, null, "<mut>Besitz verwalten", "<dim>Geld beschaffen (Hypothek)"), q -> manage(q, game));
        g.open(p);
    }

    public static void jail(Player p, Game game) {
        GamePlayer gp = game.player(p.getUniqueId());
        if (gp == null || !gp.jailed) return;
        long fine = game.plugin().getConfig().getLong("money.jail-fine", 50);
        Gui g = new Gui("jail", 3, "<bad><bold>Gefängnis");
        g.fill();
        g.set(11, Items.make(Material.GOLD_INGOT, null, "<acc><bold>" + Msg.money(fine) + " zahlen", "<mut>Danach normal würfeln"), q -> game.payJail(q));
        g.set(13, gp.account.jailCards > 0
                ? Items.glow(Items.make(Material.NAME_TAG, null, "<ok><bold>Gefängnis-frei-Karte", "<mut>Du hast <txt>" + gp.account.jailCards), true)
                : Items.make(Material.PAPER, null, "<dim>Gefängnis-frei-Karte", "<dim>Du hast keine"), q -> game.useJailCard(q));
        g.set(15, Items.make(Material.LIME_DYE, null, "<ok><bold>Auf Pasch würfeln", "<mut>Versuch " + (gp.jailTurns + 1) + "/3"), q -> {
            q.closeInventory();
            game.roll(q);
        });
        g.open(p);
    }

    public static void bus(Player p, Game game, int a, int b) {
        Gui g = new Gui("bus", 3, "<pri><bold>Bus – wie weit?");
        g.fill();
        g.set(11, Items.amount(Items.make(Material.WHITE_CONCRETE, null, "<txt><bold>" + a + " Felder"), a), q -> game.chooseBus(q, a));
        g.set(13, Items.amount(Items.make(Material.WHITE_CONCRETE, null, "<txt><bold>" + b + " Felder"), b), q -> game.chooseBus(q, b));
        g.set(15, Items.amount(Items.make(Material.LIME_CONCRETE, null, "<ok><bold>" + (a + b) + " Felder"), a + b), q -> game.chooseBus(q, a + b));
        g.open(p);
    }

    public static void debt(Player p, Game game) {
        Game.Debt d = game.debt();
        if (d == null) return;
        Gui g = new Gui("debt", 3, "<bad><bold>Schulden");
        g.fill();
        long missing = d.amount() - d.debtor().money;
        g.set(4, Items.make(Material.PAPER, null, "<bad><bold>Du schuldest " + Msg.money(d.amount()),
                "<mut>an " + (d.creditor() == null ? "die Bank" : d.creditor().display()),
                "<mut>Dein Geld: <txt>" + Msg.money(d.debtor().money),
                missing > 0 ? "<bad>Es fehlen " + Msg.money(missing) : "<ok>Genug Geld – jetzt begleichen!"), null);
        g.set(11, Items.make(Material.CHEST, null, "<acc><bold>Besitz verwalten", "<mut>Häuser verkaufen, Hypotheken aufnehmen"), q -> manage(q, game));
        g.set(13, missing <= 0 ? Items.glow(Items.make(Material.LIME_CONCRETE, null, "<ok><bold>Begleichen"), true)
                : Items.make(Material.GRAY_CONCRETE, null, "<dim>Begleichen"), q -> game.payDebt(q));
        g.set(15, Items.make(Material.TNT, null, "<bad><bold>Bankrott erklären", "<mut>Du scheidest aus"), q -> game.declareBankrupt(q));
        g.open(p);
    }

    // ══════════════════════════════════════════════════════════════
    //  Besitz
    // ══════════════════════════════════════════════════════════════

    public static void manage(Player p, Game game) {
        GamePlayer gp = game.player(p.getUniqueId());
        if (gp == null) return;
        Account a = gp.account;
        Gui g = new Gui("manage", 6, "<acc><bold>Besitz – " + Msg.esc(a.name));
        g.fill();
        int slot = 0;
        for (Field f : BoardData.ownable()) {
            if (game.owner(f.index()) != a || slot >= 45) continue;
            g.set(slot++, fieldItem(game, f, "", "<acc>Klicken zum Verwalten"), q -> property(q, game, f));
        }
        if (slot == 0) g.set(22, Items.make(Material.BARRIER, null, "<mut>Du besitzt noch nichts."), null);
        g.set(48, Items.make(Material.GOLD_INGOT, null, "<acc>Geld: <txt>" + Msg.money(a.money),
                "<mut>Vermögen: <txt>" + Msg.money(game.worth(a)),
                "<mut>Gefängnis-frei-Karten: <txt>" + a.jailCards), null);
        g.set(50, Items.make(game.mayManage(p) ? Material.LIME_DYE : Material.GRAY_DYE, null,
                game.mayManage(p) ? "<ok>Du kannst gerade bauen & verwalten" : "<mut>Verwalten nur in deinem Zug"), null);
        if (game.loansEnabled())
            g.set(46, Items.make(Material.GOLD_BLOCK, null, "<acc><bold>Bankkredit",
                    a.loan > 0 ? "<mut>Offen: <bad>" + Msg.money(a.loan) : "<mut>Bis zu <txt>" + Msg.money(game.loanMax()) + " <mut>leihen",
                    a.loan > 0 ? "<mut>Fällig in Runde <txt>" + a.loanDue : "<mut>Zinsen <txt>" + game.loanInterest() + "% <mut>· " + game.loanRounds() + " Runden"),
                    q -> loan(q, game));
        if (game.debt() != null && game.accountTurn(p))
            g.set(53, Items.make(Material.PAPER, null, "<bad><bold>Zurück zu den Schulden"), q -> debt(q, game));
        g.open(p);
    }

    public static void property(Player p, Game game, Field f) {
        GamePlayer gp = game.player(p.getUniqueId());
        if (gp == null || game.owner(f.index()) != gp.account) {
            manage(p, game);
            return;
        }
        Account a = gp.account;
        Gui g = new Gui("property", 3, f.display());
        g.fill();
        g.set(4, fieldItem(game, f), null);
        boolean may = game.mayManage(p);
        if (f.type() == FieldType.PROPERTY) {
            String why = game.canBuild(a, f);
            g.set(11, why == null && may
                    ? Items.make(Material.LIME_CONCRETE, null, "<ok><bold>" + (game.houses(f.index()) == 5 ? "Wolkenkratzer" : game.houses(f.index()) == 4 ? "Hotel" : "Haus") + " bauen", "<mut>Kosten: <txt>" + Msg.money(game.buildCost(f)))
                    : Items.make(Material.GRAY_CONCRETE, null, "<dim>Bauen", "<bad>" + (may ? why : "Nur in deinem Zug")), q -> {
                game.build(q, f);
                property(q, game, f);
            });
            String sellWhy = game.canSell(a, f);
            g.set(13, sellWhy == null && may
                    ? Items.make(Material.ORANGE_CONCRETE, null, "<acc><bold>Gebäude verkaufen", "<mut>Erlös: <txt>" + Msg.money((game.houses(f.index()) >= 6 ? f.houseCost() * 2 : f.houseCost()) / 2))
                    : Items.make(Material.GRAY_CONCRETE, null, "<dim>Gebäude verkaufen", "<bad>" + (may ? sellWhy : "Nur in deinem Zug")), q -> {
                game.sell(q, f);
                property(q, game, f);
            });
        }
        boolean m = game.mortgaged(f.index());
        String mWhy = m ? (a.money >= f.unmortgage() ? null : "Zu wenig Geld") : game.canMortgage(a, f);
        g.set(15, mWhy == null && may
                ? Items.make(m ? Material.LIME_STAINED_GLASS : Material.RED_STAINED_GLASS, null,
                m ? "<ok><bold>Hypothek ablösen" : "<bad><bold>Hypothek aufnehmen", m ? "<mut>Kosten: <txt>" + Msg.money(f.unmortgage()) : "<mut>Du bekommst <ok>" + Msg.money(f.mortgage()))
                : Items.make(Material.GRAY_STAINED_GLASS, null, "<dim>Hypothek", "<bad>" + (may ? mWhy : "Nur in deinem Zug")), q -> {
            game.mortgage(q, f);
            property(q, game, f);
        });
        g.set(18, Items.make(Material.ARROW, null, "<mut>Zurück"), q -> manage(q, game));
        g.open(p);
    }

    /** Übersicht aller 40 Felder */
    public static void board(Player p, Game game) {
        Gui g = new Gui("board", 6, "<acc><bold>Brett-Übersicht");
        g.fill();
        for (Field f : BoardData.FIELDS) g.set(f.index(), fieldItem(game, f), null);
        if (game != null) {
            int slot = 45;
            for (Account a : game.accounts()) {
                if (slot > 51) break;
                List<String> lore = new ArrayList<>();
                for (GamePlayer m : a.members) lore.add("<txt>" + m.name + " <mut>– " + BoardData.get(m.position).display() + (m.jailed ? " <bad>(Gefängnis)" : ""));
                lore.add("<mut>Geld <acc>" + Msg.money(a.money) + " <dim>| <mut>Vermögen <txt>" + Msg.money(game.worth(a)));
                if (a.bankrupt) lore.add("<bad>Bankrott");
                g.set(slot++, Items.make(a.color.wool, null, a.display() + "<bold>", lore), null);
            }
            List<String> info = new ArrayList<>();
            info.add("<mut>Modus " + game.mode().display() + " <dim>| <mut>Runde <txt>" + game.round());
            if (game.event() != null) info.add("<bad>⚡ " + game.event().label + " <mut>– " + game.event().text);
            if (game.pot() > 0) info.add("<ok>Frei-Parken-Topf: " + Msg.money(game.pot()));
            for (de.crafterteam.monopoly.game.Rule r : game.rules()) info.add("<pri>Hausregel: <txt>" + r.label);
            g.set(53, Items.make(Material.CLOCK, null, "<acc><bold>Info", info), null);
        }
        g.open(p);
    }

    // ══════════════════════════════════════════════════════════════
    //  Handel
    // ══════════════════════════════════════════════════════════════

    public static void trade(Player p, Game game) {
        GamePlayer gp = game.player(p.getUniqueId());
        if (gp == null || gp.account.bankrupt) return;
        if (!game.mayTrade(p)) {
            Msg.send(p, "<bad>Handeln geht nur in deinem Zug – vor dem Würfeln oder am Zugende.");
            return;
        }
        Gui g = new Gui("trade-pick", 3, "<pri><bold>Mit wem handeln?");
        g.fill();
        int slot = 10;
        for (Account a : game.accounts()) {
            if (a == gp.account || a.bankrupt) continue;
            GamePlayer first = a.members.get(0);
            g.set(slot++, Items.head(Bukkit.getOfflinePlayer(first.id), null, a.display(),
                    List.of("<mut>Geld: <acc>" + Msg.money(a.money), "<dim>Klicken für ein Angebot")), q -> {
                drafts.put(q.getUniqueId(), new Trade(gp.account, a));
                tradeEdit(q, game);
            });
        }
        g.open(p);
    }

    public static void tradeEdit(Player p, Game game) {
        Trade t = drafts.get(p.getUniqueId());
        if (t == null) return;
        Gui g = new Gui("trade", 6, "<pri><bold>Angebot an " + Msg.esc(t.to.name));
        g.fill();
        // links: meine Felder (Spalten 0–3), rechts: deren Felder (Spalten 5–8)
        int li = 0, ri = 0;
        for (Field f : BoardData.ownable()) {
            Account o = game.owner(f.index());
            if (o == t.from && li < 20) {
                int slot = (li / 4) * 9 + li % 4;
                li++;
                boolean sel = t.give.contains(f.index());
                g.set(slot, Items.glow(fieldItem(game, f, "", sel ? "<ok>✔ Gibst du ab" : "<dim>Klicken: abgeben"), sel), q -> {
                    if (!t.give.remove(f.index())) t.give.add(f.index());
                    click(q);
                    tradeEdit(q, game);
                });
            } else if (o == t.to && ri < 20) {
                int slot = (ri / 4) * 9 + 5 + ri % 4;
                ri++;
                boolean sel = t.take.contains(f.index());
                g.set(slot, Items.glow(fieldItem(game, f, "", sel ? "<ok>✔ Forderst du" : "<dim>Klicken: fordern"), sel), q -> {
                    if (!t.take.remove(f.index())) t.take.add(f.index());
                    click(q);
                    tradeEdit(q, game);
                });
            }
        }
        for (int r = 0; r < 5; r++) g.set(r * 9 + 4, Items.make(Material.WHITE_STAINED_GLASS_PANE, null, "<dim>⇄"), null);
        g.set(45, Items.make(Material.GOLD_NUGGET, null, "<acc>Geld geben: <txt>" + Msg.money(t.giveMoney),
                "<mut>Links +10, Rechts +100", "<mut>Du hast <txt>" + Msg.money(t.from.money)), q -> {
            t.giveMoney = Math.min(t.from.money, t.giveMoney + (Gui.right ? 100 : 10));
            click(q);
            tradeEdit(q, game);
        });
        g.set(46, Items.make(Material.IRON_NUGGET, null, "<mut>Geld geben verringern", "<mut>Links −10, Rechts −100"), q -> {
            t.giveMoney = Math.max(0, t.giveMoney - (Gui.right ? 100 : 10));
            click(q);
            tradeEdit(q, game);
        });
        g.set(49, Items.make(Material.LIME_CONCRETE, null, "<ok><bold>Angebot senden", "<mut>" + t.summary()), q -> {
            drafts.remove(q.getUniqueId());
            q.closeInventory();
            game.propose(q, t);
        });
        g.set(48, Items.make(Material.BARRIER, null, "<bad>Abbrechen"), q -> {
            drafts.remove(q.getUniqueId());
            q.closeInventory();
        });
        g.set(52, Items.make(Material.IRON_NUGGET, null, "<mut>Geld fordern verringern", "<mut>Links −10, Rechts −100"), q -> {
            t.takeMoney = Math.max(0, t.takeMoney - (Gui.right ? 100 : 10));
            click(q);
            tradeEdit(q, game);
        });
        g.set(47, Items.glow(Items.make(Material.CLOCK, null, "<info>Mietfrei geben: <txt>" + t.giveFree + " Runden",
                "<mut>" + t.to.name + " zahlt dir so lange keine Miete", "<mut>Links +1, Rechts −1 <dim>(max. 5)"), t.giveFree > 0), q -> {
            t.giveFree = Math.max(0, Math.min(5, t.giveFree + (Gui.right ? -1 : 1)));
            click(q);
            tradeEdit(q, game);
        });
        g.set(51, Items.glow(Items.make(Material.CLOCK, null, "<info>Mietfrei fordern: <txt>" + t.takeFree + " Runden",
                "<mut>Du zahlst " + t.to.name + " so lange keine Miete", "<mut>Links +1, Rechts −1 <dim>(max. 5)"), t.takeFree > 0), q -> {
            t.takeFree = Math.max(0, Math.min(5, t.takeFree + (Gui.right ? -1 : 1)));
            click(q);
            tradeEdit(q, game);
        });
        g.set(53, Items.make(Material.GOLD_NUGGET, null, "<acc>Geld fordern: <txt>" + Msg.money(t.takeMoney),
                "<mut>Links +10, Rechts +100", t.to.display() + " <mut>hat <txt>" + Msg.money(t.to.money)), q -> {
            t.takeMoney = Math.min(t.to.money, t.takeMoney + (Gui.right ? 100 : 10));
            click(q);
            tradeEdit(q, game);
        });
        g.open(p);
    }

    public static void review(Player p, Game game, Trade t) {
        Gui g = new Gui("review", 6, "<acc><bold>Angebot von " + Msg.esc(t.from.name));
        g.fill();
        int li = 0, ri = 0;
        for (int i : t.give) if (li < 20) g.set((li / 4) * 9 + li++ % 4, fieldItem(game, BoardData.get(i), "", "<ok>Bekommst du"), null);
        for (int i : t.take) if (ri < 20) g.set((ri / 4) * 9 + 5 + ri++ % 4, fieldItem(game, BoardData.get(i), "", "<bad>Gibst du ab"), null);
        for (int r = 0; r < 5; r++) g.set(r * 9 + 4, Items.make(Material.WHITE_STAINED_GLASS_PANE, null, "<dim>⇄"), null);
        g.set(45, Items.make(Material.GOLD_INGOT, null, "<ok>Du bekommst: <acc>" + Msg.money(t.giveMoney)), null);
        g.set(53, Items.make(Material.GOLD_INGOT, null, "<bad>Du zahlst: <acc>" + Msg.money(t.takeMoney)), null);
        if (t.giveFree > 0) g.set(46, Items.make(Material.CLOCK, null, "<ok>Du wohnst <txt>" + t.giveFree + " Runden <ok>mietfrei", "<mut>auf allen Feldern von " + t.from.name), null);
        if (t.takeFree > 0) g.set(52, Items.make(Material.CLOCK, null, "<bad>" + t.from.name + " wohnt <txt>" + t.takeFree + " Runden <bad>mietfrei", "<mut>auf allen deinen Feldern"), null);
        g.set(48, Items.make(Material.LIME_CONCRETE, null, "<ok><bold>Annehmen"), q -> game.answer(q, true));
        g.set(50, Items.make(Material.RED_CONCRETE, null, "<bad><bold>Ablehnen"), q -> game.answer(q, false));
        g.set(49, Items.make(Material.PAPER, null, "<acc>Angebot", "<txt>" + t.summary(), "<dim>Läuft nach 30 s ab"), null);
        g.open(p);
    }

    // ══════════════════════════════════════════════════════════════
    //  Schnellbahn (Hausregel)
    // ══════════════════════════════════════════════════════════════

    public static void rail(Player p, Game game) {
        GamePlayer gp = game.player(p.getUniqueId());
        if (gp == null) return;
        Gui g = new Gui("rail", 3, "<pri><bold>Schnellbahn – wohin?");
        g.fill();
        int[] slots = {10, 12, 14, 16};
        int k = 0;
        for (Field f : BoardData.FIELDS) {
            if (f.type() != FieldType.RAILROAD || k >= slots.length) continue;
            boolean here = gp.position == f.index();
            g.set(slots[k++], Items.glow(fieldItem(game, f, "", here ? "<dim>Hier stehst du" : "<acc>Klick: hinfahren für " + Msg.money(game.railCost())), !here), q -> {
                if (!here) game.railChoose(q, f.index());
            });
        }
        g.set(22, Items.make(Material.BARRIER, null, "<mut>Hierbleiben"), q -> game.railChoose(q, -1));
        g.open(p);
    }

    // ══════════════════════════════════════════════════════════════
    //  Bankkredit
    // ══════════════════════════════════════════════════════════════

    public static void loan(Player p, Game game) {
        GamePlayer gp = game.player(p.getUniqueId());
        if (gp == null) return;
        Account a = gp.account;
        boolean may = game.mayManage(p);
        Gui g = new Gui("loan", 3, "<acc><bold>Bankkredit");
        g.fill();
        if (a.loan > 0) {
            g.set(13, may && a.money >= a.loan
                    ? Items.glow(Items.make(Material.LIME_CONCRETE, null, "<ok><bold>Zurückzahlen: " + Msg.money(a.loan), "<mut>Fällig in Runde <txt>" + a.loanDue), true)
                    : Items.make(Material.GRAY_CONCRETE, null, "<dim>Zurückzahlen: " + Msg.money(a.loan),
                    may ? "<bad>Zu wenig Geld" : "<bad>Nur in deinem Zug", "<mut>Fällig in Runde <txt>" + a.loanDue,
                    "<dim>Wird dann automatisch abgebucht"), q -> {
                game.repayLoan(q);
                loan(q, game);
            });
        } else {
            long max = game.loanMax();
            long[] amounts = {Math.min(100, max), Math.min(250, max), max};
            int[] slots = {11, 13, 15};
            for (int k = 0; k < 3; k++) {
                long amt = amounts[k];
                if (k > 0 && amt == amounts[k - 1]) continue;
            if (amt <= 0) continue;
                g.set(slots[k], may ? Items.make(Material.GOLD_INGOT, null, "<acc><bold>" + Msg.money(amt) + " leihen",
                                "<mut>Zurück: <txt>" + Msg.money(game.loanRepay(amt)), "<mut>in <txt>" + game.loanRounds() + " <mut>Runden (automatisch)")
                        : Items.make(Material.GRAY_DYE, null, "<dim>" + Msg.money(amt) + " leihen", "<bad>Nur in deinem Zug"), q -> {
                    game.takeLoan(q, amt);
                    manage(q, game);
                });
            }
        }
        g.set(22, Items.make(Material.ARROW, null, "<mut>Zurück"), q -> manage(q, game));
        g.open(p);
    }

    // ══════════════════════════════════════════════════════════════
    //  Wetten (Zuschauer)
    // ══════════════════════════════════════════════════════════════

    public static void bets(Player p, Game game) {
        Gui g = new Gui("bets", 3, "<acc><bold>Wetten auf den Sieger");
        g.fill();
        Game.Bet mine = game.bet(p.getUniqueId());
        g.set(4, Items.make(Material.GOLD_BLOCK, null, "<acc><bold>Wett-Topf: " + game.betPool(null) + " Coins",
                game.betsOpen() ? "<ok>Offen bis Runde " + game.betsUntil() : "<bad>Geschlossen",
                mine == null ? "<mut>Du hast noch nicht gewettet" : "<mut>Dein Einsatz: <txt>" + mine.amount() + " Coins",
                "<dim>Richtig getippt = Anteil am Topf (min. 1,5×)"), null);
        int slot = 10;
        for (Account a : game.accounts()) {
            if (a.bankrupt || slot > 16) continue;
            boolean onIt = mine != null && mine.account() == a.id;
            g.set(slot++, Items.glow(Items.make(a.color.wool, null, a.display(),
                    "<mut>Vermögen: <txt>" + Msg.money(game.worth(a)),
                    "<mut>Gesetzt: <txt>" + game.betPool(a) + " Coins",
                    onIt ? "<ok>Deine Wette: " + mine.amount() + " Coins" : "",
                    "<acc>Linksklick: +10 · Rechtsklick: +50"), onIt), q -> game.placeBet(q, a, Gui.right ? 50 : 10));
        }
        g.set(22, Items.make(Material.BARRIER, null, "<mut>Schließen"), q -> q.closeInventory());
        g.open(p);
    }

    // ══════════════════════════════════════════════════════════════
    //  Auktion
    // ══════════════════════════════════════════════════════════════

    public static void auction(Player p, Game game, Auction au) {
        Account me = au.bidder(p);
        if (me == null) return;
        Field f = au.field();
        Gui g = new Gui("auction", 3, "<acc><bold>Auktion: " + f.name());
        g.fill();
        g.set(4, fieldItem(game, f), null);
        g.set(13, Items.make(Material.GOLD_BLOCK, null, au.leader() == null ? "<mut>Noch kein Gebot" : "<acc>Höchstgebot: " + Msg.money(au.highest()),
                au.leader() == null ? "<dim>Erstes Gebot ab 10" : "<mut>von " + au.leader().display(), "<mut>Dein Geld: <txt>" + Msg.money(me.money)), null);
        int[] incs = {10, 50, 100};
        int[] slots = {10, 11, 12};
        for (int k = 0; k < 3; k++) {
            int inc = incs[k];
            long next = au.nextBid(inc);
            boolean ok = me.money >= next && au.leader() != me;
            g.set(slots[k], Items.make(ok ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE, null,
                    (ok ? "<ok><bold>" : "<dim>") + "Bieten: " + Msg.money(next), "<mut>+" + inc), q -> au.bid(q, inc));
        }
        g.set(16, Items.make(au.leader() == me ? Material.GRAY_CONCRETE : Material.RED_CONCRETE, null,
                au.leader() == me ? "<dim>Du führst" : "<bad><bold>Aussteigen"), q -> au.pass(q));
        g.open(p);
    }

    /** Spaltenzahl für Farbgruppen-Anzeige (für künftige Layouts) */
    static int groups() {
        return ColorGroup.values().length;
    }
}
