package de.crafterteam.monopoly.game;

import de.crafterteam.monopoly.Monopoly;
import de.crafterteam.monopoly.board.BoardData;
import de.crafterteam.monopoly.board.BoardView;
import de.crafterteam.monopoly.board.ColorGroup;
import de.crafterteam.monopoly.board.Field;
import de.crafterteam.monopoly.board.FieldType;
import de.crafterteam.monopoly.gui.Hotbar;
import de.crafterteam.monopoly.gui.Menus;
import de.crafterteam.monopoly.minigame.Minigame;
import de.crafterteam.monopoly.minigame.Minigames;
import de.crafterteam.monopoly.profile.Cosmetic;
import de.crafterteam.monopoly.profile.Effects;
import de.crafterteam.monopoly.profile.Ev;
import de.crafterteam.monopoly.util.Items;
import de.crafterteam.monopoly.util.Msg;
import de.crafterteam.monopoly.util.Sidebar;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** Eine laufende Monopoly-Partie auf einem Brett. */
public final class Game {

    public enum Phase {
        ROLL, MOVING, DECIDE, AUCTION, DEBT, END, MINIGAME, OVER
    }

    /** Offene Entscheidung (Kaufen, Bus, Gefängnis …): Menü zum (Wieder-)Öffnen + Standard bei Zeitablauf */
    private record Decision(Consumer<Player> menu, Runnable timeout) {
    }

    /** Offene Schuld des Spielers am Zug */
    public record Debt(Account debtor, Account creditor, long amount, boolean toPot, Runnable then) {
    }

    private final Monopoly plugin;
    private final Arena arena;
    private final Mode mode;
    private final BoardView view;
    private final ConfigurationSection cfg;
    private final List<GamePlayer> order = new ArrayList<>();
    private final List<Account> accounts = new ArrayList<>();
    private final Map<UUID, GamePlayer> byId = new HashMap<>();
    private final Account[] owner = new Account[BoardData.SIZE];
    private final int[] houses = new int[BoardData.SIZE];
    private final boolean[] mortgaged = new boolean[BoardData.SIZE];
    private final Deque<Cards.Card> chance, chest;
    private final java.util.Set<Rule> rules;
    private final BossBar bar = BossBar.bossBar(Msg.mm(""), 1f, BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);

    private int housesLeft = 32, hotelsLeft = 12;
    private int turn = -1, round = 1, timer, turnSeconds, bankruptCount;
    private Phase phase = Phase.ROLL;
    private long pot, startedAt;
    private int lastDice;
    private boolean rolledDouble, rolledThisTurn;
    private ChaosEvent event;
    private Decision decision;
    private Debt debt;
    private Auction auction;
    private Trade offer;
    private Minigame minigame;
    private BukkitTask ticker;
    /** Winter-Event aktiv (Schnee, Weihnachtskarten) */
    private final boolean winter;
    private int snowTick;
    /** Vermögen je Konto pro Runde (Grafik am Ende) */
    private final Map<Integer, List<Long>> history = new HashMap<>();
    /** Zuschauer, deren Kamera dem Spieler am Zug folgt */
    private final java.util.Set<UUID> followers = new java.util.HashSet<>();
    private boolean retargeting;
    /** Schnellbahn (Hausregel) */
    private boolean railTravelled;
    private Runnable railThen;
    /** Häuser-Skin je Konto */
    private final Map<Integer, org.bukkit.Material[]> skins = new HashMap<>();

    public Game(Monopoly plugin, Arena arena, Mode mode, List<GamePlayer> players, Map<UUID, Integer> teamChoice, java.util.Set<Rule> rules) {
        this.plugin = plugin;
        this.rules = rules.isEmpty() ? java.util.EnumSet.noneOf(Rule.class) : java.util.EnumSet.copyOf(rules);
        this.winter = de.crafterteam.monopoly.util.Season.winter(plugin);
        List<Cards.Card> exChance = new ArrayList<>(Cards.custom(plugin.getConfig().getMapList("cards.ereignis")));
        List<Cards.Card> exChest = new ArrayList<>(Cards.custom(plugin.getConfig().getMapList("cards.gemeinschaft")));
        if (winter) {
            exChance.addAll(Cards.winter(true));
            exChest.addAll(Cards.winter(false));
        }
        this.chance = Cards.chance(exChance);
        this.chest = Cards.chest(exChest);
        this.arena = arena;
        this.mode = mode;
        this.view = arena.view();
        this.cfg = plugin.getConfig().getConfigurationSection("modes." + mode.name());
        this.turnSeconds = Math.max(10, cfgInt("turn-seconds", 60));
        setupAccounts(players, teamChoice);
    }

    // ══════════════════════════════════════════════════════════════
    //  Zugriff
    // ══════════════════════════════════════════════════════════════

    public Monopoly plugin() {
        return plugin;
    }

    public Arena arena() {
        return arena;
    }

    public Mode mode() {
        return mode;
    }

    public BoardView view() {
        return view;
    }

    public Phase phase() {
        return phase;
    }

    public int round() {
        return round;
    }

    public long pot() {
        return pot;
    }

    public List<Account> accounts() {
        return accounts;
    }

    public List<GamePlayer> players() {
        return order;
    }

    public GamePlayer player(UUID id) {
        return byId.get(id);
    }

    public GamePlayer current() {
        return turn < 0 || turn >= order.size() ? null : order.get(turn);
    }

    public boolean isTurn(Player p) {
        GamePlayer c = current();
        return c != null && c.id.equals(p.getUniqueId());
    }

    /** Darf p gerade für sein Konto handeln (Konto ist am Zug)? */
    public boolean accountTurn(Player p) {
        GamePlayer gp = byId.get(p.getUniqueId()), c = current();
        return gp != null && c != null && gp.account == c.account && !gp.account.bankrupt;
    }

    public Account owner(int field) {
        return owner[field];
    }

    public int houses(int field) {
        return houses[field];
    }

    public boolean mortgaged(int field) {
        return mortgaged[field];
    }

    public Debt debt() {
        return debt;
    }

    public Auction auction() {
        return auction;
    }

    public Trade offer() {
        return offer;
    }

    public Minigame minigame() {
        return minigame;
    }

    public ChaosEvent event() {
        return event;
    }

    public boolean hasDecision() {
        return decision != null;
    }

    public int timer() {
        return timer;
    }

    public double houseFactor() {
        return event == ChaosEvent.BUILD_BOOM ? 0.5 : 1;
    }

    public java.util.Set<Rule> rules() {
        return rules;
    }

    private boolean potActive() {
        return rules.contains(Rule.POT) || (mode == Mode.CHAOS && cfgBool("free-parking-pot", true));
    }

    /** Kosten der nächsten Baustufe (Wolkenkratzer = doppelter Hauspreis) */
    public int buildCost(Field f) {
        return houses[f.index()] >= 5 ? houseCost(f) * 2 : houseCost(f);
    }

    public int houseCost(Field f) {
        return (int) Math.ceil(f.houseCost() * houseFactor());
    }

    private int cfgInt(String key, int def) {
        return cfg == null ? def : cfg.getInt(key, def);
    }

    private double cfgDouble(String key, double def) {
        return cfg == null ? def : cfg.getDouble(key, def);
    }

    private boolean cfgBool(String key, boolean def) {
        return cfg == null ? def : cfg.getBoolean(key, def);
    }

    // ══════════════════════════════════════════════════════════════
    //  Aufbau
    // ══════════════════════════════════════════════════════════════

    private void setupAccounts(List<GamePlayer> players, Map<UUID, Integer> teamChoice) {
        long money = cfgInt("start-money", 1500) + (rules.contains(Rule.RICH_START) ? 500 : 0);
        PlayerColor[] colors = PlayerColor.values();
        List<GamePlayer> shuffled = new ArrayList<>(players);
        java.util.Collections.shuffle(shuffled);
        if (mode == Mode.TEAMS && players.size() >= 4) {
            int size = Math.max(2, cfgInt("team-size", 2));
            int teams = Math.min(colors.length, (players.size() + size - 1) / size);
            List<List<GamePlayer>> buckets = new ArrayList<>();
            for (int t = 0; t < teams; t++) buckets.add(new ArrayList<>());
            List<GamePlayer> rest = new ArrayList<>();
            // Wunsch-Team, dann Party, dann auffüllen
            for (GamePlayer gp : shuffled) {
                Integer want = teamChoice.get(gp.id);
                if (want != null && want < teams && buckets.get(want).size() < size) buckets.get(want).add(gp);
                else rest.add(gp);
            }
            for (GamePlayer gp : new ArrayList<>(rest)) {
                String party = plugin.db().party(gp.id);
                if (party == null) continue;
                for (List<GamePlayer> b : buckets) {
                    if (b.size() >= size) continue;
                    boolean mate = false;
                    for (GamePlayer o : b) if (party.equals(plugin.db().party(o.id))) mate = true;
                    if (mate) {
                        b.add(gp);
                        rest.remove(gp);
                        break;
                    }
                }
            }
            for (GamePlayer gp : rest) {
                List<GamePlayer> smallest = buckets.get(0);
                for (List<GamePlayer> b : buckets) if (b.size() < smallest.size()) smallest = b;
                smallest.add(gp);
            }
            buckets.removeIf(List::isEmpty);
            for (int t = 0; t < buckets.size(); t++) {
                Account a = new Account(t, colors[t], "Team " + colors[t].label, money);
                for (GamePlayer gp : buckets.get(t)) {
                    gp.account = a;
                    a.members.add(gp);
                }
                accounts.add(a);
            }
            // Zugreihenfolge: Teams abwechselnd
            int max = 0;
            for (Account a : accounts) max = Math.max(max, a.members.size());
            for (int k = 0; k < max; k++) for (Account a : accounts) if (k < a.members.size()) order.add(a.members.get(k));
        } else {
            for (int i = 0; i < shuffled.size(); i++) {
                GamePlayer gp = shuffled.get(i);
                Account a = new Account(i, colors[i % colors.length], gp.name, money);
                gp.account = a;
                a.members.add(gp);
                accounts.add(a);
                order.add(gp);
            }
        }
        for (GamePlayer gp : order) byId.put(gp.id, gp);
    }

    public void start() {
        startedAt = System.currentTimeMillis();
        for (GamePlayer gp : order) {
            view.token(gp.id, tokenItem(gp), gp.account.color.color, 0, gp.slot, false);
            Player p = gp.player();
            if (p != null) {
                p.showBossBar(bar);
                p.teleport(view.spawn());
            }
        }
        refreshLabels();
        if (mode == Mode.SPEED || mode == Mode.MEGA) {
            int n = cfgInt("start-properties", mode == Mode.SPEED ? 2 : 0);
            List<Field> free = new ArrayList<>();
            for (Field f : BoardData.FIELDS) if (f.type() == FieldType.PROPERTY) free.add(f);
            java.util.Collections.shuffle(free);
            for (Account a : accounts)
                for (int k = 0; k < n && !free.isEmpty(); k++) {
                    Field f = free.remove(0);
                    setOwner(f.index(), a);
                }
        }
        applyCosmetics();
        recordHistory();
        broadcast("<txt>Die Partie beginnt! Modus: " + mode.display() + "<mut>.");
        if (winter) broadcast("<#7DD3FC>❄ Winter-Event: <txt>Schnee auf dem Brett, Weihnachtskarten im Stapel und Winter-Figuren!");
        for (Account a : accounts)
            if (a.team()) {
                StringBuilder sb = new StringBuilder();
                for (GamePlayer gp : a.members) sb.append(sb.isEmpty() ? "" : "<mut>, ").append(a.color.tag()).append(gp.name);
                broadcast(a.display() + "<mut>: " + sb);
            }
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (mode == Mode.CHAOS) newRoundChaos(this::nextTurn);
            else nextTurn();
        }, 40L);
    }

    // ══════════════════════════════════════════════════════════════
    //  Speichern & Fortsetzen
    // ══════════════════════════════════════════════════════════════

    /** Spielstand (zu Beginn des aktuellen Zugs) */
    public org.bukkit.configuration.file.YamlConfiguration snapshot() {
        var y = new org.bukkit.configuration.file.YamlConfiguration();
        y.set("mode", mode.name());
        y.set("round", round);
        y.set("turn", Math.max(0, turn));
        y.set("pot", pot);
        y.set("houses-left", housesLeft);
        y.set("hotels-left", hotelsLeft);
        y.set("elapsed", System.currentTimeMillis() - startedAt);
        y.set("bankrupt-count", bankruptCount);
        List<String> rl = new ArrayList<>();
        for (Rule r : rules) rl.add(r.name());
        y.set("rules", rl);
        for (Account a : accounts) {
            String k = "accounts." + a.id + ".";
            y.set(k + "color", a.color.name());
            y.set(k + "name", a.name);
            y.set(k + "money", a.money);
            y.set(k + "jail-cards", a.jailCards);
            y.set(k + "bankrupt", a.bankrupt);
            y.set(k + "place", a.place);
            y.set(k + "loan", a.loan);
            y.set(k + "loan-due", a.loanDue);
            List<String> rf = new ArrayList<>();
            for (Map.Entry<Integer, Integer> e : a.rentFree.entrySet()) rf.add(e.getKey() + ":" + e.getValue());
            y.set(k + "rent-free", rf);
        }
        for (int i = 0; i < order.size(); i++) {
            GamePlayer gp = order.get(i);
            String k = "players." + i + ".";
            y.set(k + "uuid", gp.id.toString());
            y.set(k + "name", gp.name);
            y.set(k + "token", gp.token.name());
            y.set(k + "slot", gp.slot);
            y.set(k + "bot", gp.bot);
            y.set(k + "account", gp.account.id);
            y.set(k + "position", gp.position);
            y.set(k + "jailed", gp.jailed);
            y.set(k + "jail-turns", gp.jailTurns);
            y.set(k + "bought", gp.bought);
            y.set(k + "houses", gp.housesBuilt);
            y.set(k + "minigames", gp.minigamesWon);
            y.set(k + "rent-paid", gp.rentPaid);
            y.set(k + "rent-earned", gp.rentEarned);
        }
        List<Integer> own = new ArrayList<>(), hs = new ArrayList<>();
        List<Boolean> mort = new ArrayList<>();
        for (int i = 0; i < BoardData.SIZE; i++) {
            own.add(owner[i] == null ? -1 : owner[i].id);
            hs.add(houses[i]);
            mort.add(mortgaged[i]);
        }
        y.set("owner", own);
        y.set("houses", hs);
        y.set("mortgaged", mort);
        return y;
    }

    /** Partie aus einem Spielstand erzeugen (null bei Fehler) */
    public static Game restore(Monopoly plugin, Arena arena, org.bukkit.configuration.file.YamlConfiguration y) {
        Mode mode = Mode.parse(y.getString("mode"));
        if (mode == null) return null;
        java.util.Set<Rule> rules = java.util.EnumSet.noneOf(Rule.class);
        for (String r : y.getStringList("rules")) {
            try {
                rules.add(Rule.valueOf(r));
            } catch (IllegalArgumentException ignored) {
            }
        }
        Game g = new Game(plugin, arena, mode, List.of(), Map.of(), rules);
        Map<Integer, Account> acc = new HashMap<>();
        var as = y.getConfigurationSection("accounts");
        var ps = y.getConfigurationSection("players");
        if (as == null || ps == null) return null;
        for (String k : as.getKeys(false)) {
            var c = as.getConfigurationSection(k);
            if (c == null) continue;
            PlayerColor color;
            try {
                color = PlayerColor.valueOf(c.getString("color", "RED"));
            } catch (IllegalArgumentException e) {
                color = PlayerColor.RED;
            }
            Account a = new Account(Integer.parseInt(k), color, c.getString("name", "?"), c.getLong("money"));
            a.jailCards = c.getInt("jail-cards");
            a.bankrupt = c.getBoolean("bankrupt");
            a.place = c.getInt("place");
            a.loan = c.getLong("loan");
            a.loanDue = c.getInt("loan-due");
            for (String rf : c.getStringList("rent-free")) {
                String[] parts = rf.split(":");
                try {
                    a.rentFree.put(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
                } catch (RuntimeException ignored) {
                }
            }
            acc.put(a.id, a);
            g.accounts.add(a);
        }
        for (int i = 0; ps.contains(String.valueOf(i)); i++) {
            var c = ps.getConfigurationSection(String.valueOf(i));
            if (c == null) break;
            Token t;
            try {
                t = Token.valueOf(c.getString("token", "KOPF"));
            } catch (IllegalArgumentException e) {
                t = Token.KOPF;
            }
            GamePlayer gp = new GamePlayer(UUID.fromString(c.getString("uuid")), c.getString("name", "?"), t, c.getInt("slot"), c.getBoolean("bot"));
            gp.account = acc.get(c.getInt("account"));
            if (gp.account == null) return null;
            gp.account.members.add(gp);
            gp.position = c.getInt("position");
            gp.jailed = c.getBoolean("jailed");
            gp.jailTurns = c.getInt("jail-turns");
            gp.bought = c.getInt("bought");
            gp.housesBuilt = c.getInt("houses");
            gp.minigamesWon = c.getInt("minigames");
            gp.rentPaid = c.getLong("rent-paid");
            gp.rentEarned = c.getLong("rent-earned");
            g.order.add(gp);
            g.byId.put(gp.id, gp);
        }
        List<Integer> own = y.getIntegerList("owner"), hs = y.getIntegerList("houses");
        List<Boolean> mort = y.getBooleanList("mortgaged");
        for (int i = 0; i < BoardData.SIZE; i++) {
            g.owner[i] = i < own.size() ? acc.get(own.get(i)) : null;
            g.houses[i] = i < hs.size() ? hs.get(i) : 0;
            g.mortgaged[i] = i < mort.size() && mort.get(i);
        }
        g.round = Math.max(1, y.getInt("round", 1));
        g.turn = Math.min(Math.max(0, y.getInt("turn")), Math.max(0, g.order.size() - 1));
        g.pot = y.getLong("pot");
        g.housesLeft = y.getInt("houses-left", 32);
        g.hotelsLeft = y.getInt("hotels-left", 12);
        g.bankruptCount = y.getInt("bankrupt-count");
        g.startedAt = System.currentTimeMillis() - y.getLong("elapsed");
        return g.order.size() < 2 ? null : g;
    }

    /** Fortgesetzte Partie starten (statt start()) */
    public void resume() {
        for (GamePlayer gp : order) {
            if (!gp.account.bankrupt) view.token(gp.id, tokenItem(gp), gp.account.color.color, gp.position, gp.slot, gp.jailed);
            Player p = gp.player();
            if (p != null && arena.contains(p)) {
                p.showBossBar(bar);
                p.teleport(view.spawn());
            } else if (!gp.bot) gp.offlineSince = System.currentTimeMillis();
        }
        for (int i = 0; i < BoardData.SIZE; i++) {
            if (owner[i] != null) view.owner(i, owner[i].color.wool);
            if (houses[i] > 0) view.houses(i, houses[i], skin(owner[i]));
        }
        applyCosmetics();
        refreshLabels();
        broadcast("<ok>Die Partie wird fortgesetzt! <mut>Modus " + mode.display() + " <dim>| <mut>Runde <txt>" + round);
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        Bukkit.getScheduler().runTaskLater(plugin, this::beginTurn, 40L);
    }

    public ItemStack tokenItem(GamePlayer gp) {
        if (gp.token == Token.KOPF && !gp.bot) return Items.head(Bukkit.getOfflinePlayer(gp.id), null, gp.name, List.of());
        return new ItemStack(gp.token.item);
    }

    // ══════════════════════════════════════════════════════════════
    //  Ablauf: Züge
    // ══════════════════════════════════════════════════════════════

    private void nextTurn() {
        if (phase == Phase.OVER) return;
        closeDecision();
        cancelOffer();
        // neutrale Phase, bis der nächste Zug beginnt (Chaos-Ereignis/Minigame dazwischen)
        phase = Phase.MOVING;
        int alive = 0;
        for (Account a : accounts) if (!a.bankrupt) alive++;
        if (alive <= 1) {
            checkWin();
            return;
        }
        int prev = turn, idx = turn;
        boolean wrapped = false;
        for (int k = 0; k < order.size(); k++) {
            idx = (idx + 1) % order.size();
            if (idx == 0 && prev >= 0) wrapped = true;
            if (!order.get(idx).account.bankrupt) break;
        }
        turn = idx;
        if (wrapped) {
            round++;
            recordHistory();
            if (newRound()) return;
        }
        beginTurn();
    }

    /** Neue Runde – @return true, wenn ein Ereignis/Minigame den Zugbeginn übernimmt */
    private boolean newRound() {
        if (mode == Mode.SPEED) {
            int max = cfgInt("max-rounds", 15);
            if (max > 0 && round > max) {
                finishByWorth("Rundenlimit erreicht");
                return true;
            }
            if (max > 0 && round == max) broadcast("<acc><bold>Letzte Runde!</bold>");
        }
        if (mode == Mode.CHAOS) {
            newRoundChaos(this::beginTurn);
            return true;
        }
        event = null;
        return false;
    }

    private void newRoundChaos(Runnable then) {
        int every = Math.max(1, cfgInt("minigame-every", 2));
        Runnable afterEvent = () -> {
            if (phase == Phase.OVER) return;
            if (round > 1 && round % every == 0) startMinigame(then);
            else then.run();
        };
        rollEvent(afterEvent);
    }

    private void beginTurn() {
        if (phase == Phase.OVER) return;
        GamePlayer gp = current();
        if (gp == null) return;
        if (gp.account.bankrupt) {
            nextTurn();
            return;
        }
        Account acc = gp.account;
        if (acc.loan > 0 && round >= acc.loanDue) {
            long due = acc.loan;
            acc.loan = 0;
            broadcast(gp.display() + " <mut>muss den <acc>Bankkredit <mut>zurückzahlen: <bad>" + Msg.money(due) + "<mut>.");
            setPhase(Phase.MOVING);
            charge(acc, null, due, false, () -> {
                if (phase == Phase.OVER) return;
                if (acc.bankrupt) nextTurn();
                else beginTurn();
            });
            return;
        }
        gp.doubles = 0;
        rolledDouble = false;
        rolledThisTurn = false;
        railTravelled = false;
        railThen = null;
        debt = null;
        setPhase(Phase.ROLL);
        updateFollowers();
        Player p = gp.player();
        for (GamePlayer o : order) {
            Player op = o.player();
            if (op == null) continue;
            if (o == gp) {
                Msg.title(op, "<acc><bold>Du bist dran!", gp.jailed ? "<bad>Du sitzt im Gefängnis" : "<mut>Würfle mit dem Würfel-Item", 30);
                op.playSound(op.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.6f);
            } else if (o.account == gp.account) {
                Msg.bar(op, "<pri>Dein Teamkollege " + gp.name + " ist am Zug.");
            }
        }
        broadcast(gp.display() + " <mut>ist am Zug" + (gp.jailed ? " <bad>(Gefängnis)" : "") + ".");
        if (gp.jailed && p != null) {
            decide(q -> Menus.jail(q, this), () -> roll(gp));
            Menus.jail(p, this);
        }
        if (!gp.online()) timer = Math.min(timer, 3);
    }

    private int botWait = 2;

    private void setPhase(Phase ph) {
        phase = ph;
        botWait = 2;
        if (ph == Phase.ROLL || ph == Phase.END || ph == Phase.DEBT || ph == Phase.DECIDE) timer = turnSeconds;
        if (ph == Phase.DEBT) timer = Math.max(timer, 45);
        GamePlayer c = current();
        if (c != null && !c.online() && (ph == Phase.ROLL || ph == Phase.END || ph == Phase.DECIDE || ph == Phase.DEBT)) timer = 2;
        refreshHotbars();
        updateStatus();
    }

    /** Nach dem Landen: weiter würfeln (Pasch) oder Zug beenden */
    private void proceed() {
        if (phase == Phase.OVER) return;
        GamePlayer gp = current();
        if (gp == null || gp.account.bankrupt) {
            nextTurn();
            return;
        }
        if (rolledDouble && !gp.jailed) {
            setPhase(Phase.ROLL);
            Player p = gp.player();
            if (p != null) Msg.title(p, "<acc><bold>Pasch!", "<txt>Du darfst nochmal würfeln", 30);
            return;
        }
        setPhase(Phase.END);
    }

    public void endTurn(Player p) {
        if (!isTurn(p) || phase != Phase.END) return;
        nextTurn();
    }

    // ══════════════════════════════════════════════════════════════
    //  Würfeln & Bewegen
    // ══════════════════════════════════════════════════════════════

    public void roll(Player p) {
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp == null || gp != current() || phase != Phase.ROLL) return;
        roll(gp);
    }

    private void roll(GamePlayer gp) {
        if (phase != Phase.ROLL || gp != current()) return;
        closeDecision();
        setPhase(Phase.MOVING);
        rolledThisTurn = true;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int a = r.nextInt(1, 7), b = r.nextInt(1, 7);
        int speed = mode.speedDie() && !gp.jailed ? r.nextInt(1, 7) : 0;
        String extra = speed == 0 ? null : speed <= 3 ? "<info>+" + speed : speed <= 5 ? "<acc>Mr. Monopoly" : "<pri>Bus";
        boolean dbl = a == b;
        view.roll(a, b, extra, gp.bot ? org.bukkit.Material.WHITE_CONCRETE
                : Cosmetic.parse(plugin.profiles().get(gp.id, gp.name).dice, Cosmetic.WEISS).icon, () -> afterRoll(gp, a, b, speed, dbl));
    }

    private void afterRoll(GamePlayer gp, int a, int b, int speed, boolean dbl) {
        if (phase == Phase.OVER) return;
        int sum = a + b;
        lastDice = sum + (speed >= 1 && speed <= 3 ? speed : 0);
        broadcast(gp.display() + " <mut>würfelt <txt>" + BoardView.face(a) + " + " + BoardView.face(b)
                + (speed > 0 ? " <mut>+ " + (speed <= 3 ? "<info>" + speed : speed <= 5 ? "<acc>Mr. Monopoly" : "<pri>Bus") : "")
                + (dbl ? " <acc>(Pasch)" : ""));
        if (gp.jailed) {
            if (dbl) {
                gp.jailed = false;
                gp.jailTurns = 0;
                broadcast(gp.display() + " <ok>würfelt sich mit einem Pasch frei!");
                rolledDouble = false;
                moveBy(gp, sum, this::proceed);
                return;
            }
            gp.jailTurns++;
            if (gp.jailTurns >= 3) {
                long fine = plugin.getConfig().getLong("money.jail-fine", 50);
                broadcast(gp.display() + " <mut>muss nach drei Versuchen <bad>" + Msg.money(fine) + " <mut>zahlen.");
                charge(gp.account, null, fine, true, () -> {
                    if (gp.account.bankrupt) {
                        proceed();
                        return;
                    }
                    gp.jailed = false;
                    gp.jailTurns = 0;
                    view.place(gp.id, BoardData.JAIL, gp.slot, false);
                    moveBy(gp, sum, this::proceed);
                });
                return;
            }
            Player p = gp.player();
            if (p != null) Msg.title(p, "<bad>Kein Pasch", "<mut>Versuch " + gp.jailTurns + "/3", 30);
            setPhase(Phase.END);
            return;
        }
        if (dbl) {
            gp.doubles++;
            ev(gp, Ev.DOUBLE, 1);
            if (gp.doubles >= 3) {
                broadcast(gp.display() + " <bad>würfelt dreimal Pasch und muss ins Gefängnis!");
                rolledDouble = false;
                sendToJail(gp);
                setPhase(Phase.END);
                return;
            }
        }
        rolledDouble = dbl;
        if (speed == 6 && gp.bot) {
            setPhase(Phase.DECIDE);
            chooseBus(gp, a + b);
            return;
        }
        if (speed == 6) {
            // Bus: Augenzahl wählen
            setPhase(Phase.DECIDE);
            decide(p -> Menus.bus(p, this, a, b), () -> chooseBus(gp, a + b));
            Player p = gp.player();
            if (p != null) Menus.bus(p, this, a, b);
            return;
        }
        int steps = sum + (speed >= 1 && speed <= 3 ? speed : 0);
        boolean mr = speed == 4 || speed == 5;
        moveBy(gp, steps, () -> {
            if (mr && !gp.jailed && !gp.account.bankrupt && phase != Phase.OVER) mrMonopoly(gp);
            else proceed();
        });
    }

    public void chooseBus(Player p, int steps) {
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp == null || gp != current() || phase != Phase.DECIDE || decision == null) return;
        p.closeInventory();
        chooseBus(gp, steps);
    }

    private void chooseBus(GamePlayer gp, int steps) {
        if (phase != Phase.DECIDE) return;
        closeDecision();
        setPhase(Phase.MOVING);
        broadcast(gp.display() + " <mut>nimmt den <pri>Bus <mut>und zieht <txt>" + steps + " <mut>Felder.");
        moveBy(gp, steps, this::proceed);
    }

    /** Speed-Würfel: zur nächsten freien Straße (sonst nächstes fremdes Feld) */
    private void mrMonopoly(GamePlayer gp) {
        int target = -1;
        for (int k = 1; k < BoardData.SIZE && target < 0; k++) {
            int i = (gp.position + k) % BoardData.SIZE;
            if (BoardData.get(i).type().ownable() && owner[i] == null) target = i;
        }
        for (int k = 1; k < BoardData.SIZE && target < 0; k++) {
            int i = (gp.position + k) % BoardData.SIZE;
            if (BoardData.get(i).type().ownable() && owner[i] != null && owner[i] != gp.account) target = i;
        }
        if (target < 0) {
            proceed();
            return;
        }
        broadcast("<acc>Mr. Monopoly <mut>schickt " + gp.display() + " <mut>zu " + BoardData.get(target).display() + "<mut>.");
        setPhase(Phase.MOVING);
        moveTo(gp, target, true, this::proceed);
    }

    /** Relativ ziehen (auch rückwärts), dann landen */
    public void moveBy(GamePlayer gp, int steps, Runnable then) {
        if (phase != Phase.OVER) setPhase(Phase.MOVING);
        int from = gp.position;
        int target = Math.floorMod(from + steps, BoardData.SIZE);
        Runnable cam = camera(gp);
        view.walk(gp.id, from, steps, gp.slot, field -> {
            if (steps > 0 && field == 0) passGo(gp, target == 0);
        }, () -> {
            cam.run();
            gp.position = target;
            land(gp, then);
        });
    }

    /** Vorwärts zu einem Feld ziehen (Karten), optional Gehalt über Los */
    public void moveTo(GamePlayer gp, int target, boolean collect, Runnable then) {
        int steps = Math.floorMod(target - gp.position, BoardData.SIZE);
        if (steps == 0) steps = BoardData.SIZE;
        if (!collect) {
            if (phase != Phase.OVER) setPhase(Phase.MOVING);
            view.jump(gp.id, target, gp.slot, false, () -> {
                gp.position = target;
                land(gp, then);
            });
            return;
        }
        moveBy(gp, steps, then);
    }

    private int nearestRentMultiplier = 1;

    public void moveToNearest(GamePlayer gp, FieldType type, int multiplier, Runnable then) {
        int target = gp.position;
        for (int k = 1; k <= BoardData.SIZE; k++) {
            int i = (gp.position + k) % BoardData.SIZE;
            if (BoardData.get(i).type() == type) {
                target = i;
                break;
            }
        }
        nearestRentMultiplier = multiplier;
        moveTo(gp, target, true, () -> {
            nearestRentMultiplier = 1;
            then.run();
        });
    }

    private void passGo(GamePlayer gp, boolean exact) {
        long salary = plugin.getConfig().getLong("money.go-salary", 200);
        if (event == ChaosEvent.BONUS_GO) salary *= 2;
        if (exact && ((mode == Mode.CHAOS && cfgBool("double-go", true)) || rules.contains(Rule.DOUBLE_GO))) salary *= 2;
        gp.account.money += salary;
        ev(gp, Ev.PASS_GO, 1);
        Player p = gp.player();
        if (p != null) p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
        broadcast(gp.display() + " <mut>zieht über <ok>Los <mut>und bekommt <ok>" + Msg.money(salary) + "<mut>.");
    }

    public void sendToJail(GamePlayer gp) {
        gp.position = BoardData.JAIL;
        gp.jailed = true;
        gp.jailTurns = 0;
        gp.doubles = 0;
        rolledDouble = false;
        view.jump(gp.id, BoardData.JAIL, gp.slot, true, () -> {
        });
        Player p = gp.player();
        if (p != null) {
            Msg.title(p, "<bad><bold>Gefängnis!", "<mut>Gehe nicht über Los", 40);
            p.playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 1f, 0.8f);
        }
        broadcast(gp.display() + " <bad>wandert ins Gefängnis.");
        ev(gp, Ev.JAIL, 1);
        siren(gp);
    }

    // ══════════════════════════════════════════════════════════════
    //  Landen
    // ══════════════════════════════════════════════════════════════

    private void land(GamePlayer gp, Runnable next) {
        if (phase == Phase.OVER) return;
        Runnable then = BoardData.get(gp.position).type() == FieldType.RAILROAD && rules.contains(Rule.RAIL_TRAVEL) ? railOffer(gp, next) : next;
        if (gp.account.bankrupt) {
            then.run();
            return;
        }
        Field f = BoardData.get(gp.position);
        Player p = gp.player();
        switch (f.type()) {
            case PROPERTY, RAILROAD, UTILITY -> {
                Account o = owner[f.index()];
                if (o == null) {
                    offerBuy(gp, f, then);
                } else if (o == gp.account) {
                    if (p != null) Msg.bar(p, "<mut>Das gehört " + (o.team() ? "deinem Team" : "dir") + ".");
                    then.run();
                } else if (mortgaged[f.index()]) {
                    broadcast(f.display() + " <mut>ist belastet – keine Miete.");
                    then.run();
                } else if (o.bankrupt) {
                    then.run();
                } else if (gp.account.rentFree.getOrDefault(o.id, -1) >= round) {
                    broadcast(gp.display() + " <info>wohnt mietfrei <mut>bei " + o.display() + " <dim>(Handel, bis Runde " + gp.account.rentFree.get(o.id) + ")");
                    then.run();
                } else if (rules.contains(Rule.NO_JAIL_RENT) && allJailed(o)) {
                    broadcast(o.display() + " <mut>sitzt im Gefängnis – keine Miete für " + f.display() + "<mut>.");
                    then.run();
                } else {
                    long rent = rent(f, gp);
                    broadcast(gp.display() + " <mut>zahlt <bad>" + Msg.money(rent) + " <mut>Miete an " + o.display() + " <mut>für " + f.display() + "<mut>.");
                    if (p != null) p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
                    charge(gp.account, o, rent, false, () -> {
                        gp.rentPaid += rent;
                        ev(gp, Ev.RENT_PAID, rent);
                        for (GamePlayer m : o.members) {
                            m.rentEarned += rent / Math.max(1, o.members.size());
                            ev(m, Ev.RENT_EARNED, rent / Math.max(1, o.members.size()));
                            Player mp = m.player();
                            if (mp != null) {
                                mp.playSound(mp.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 2f);
                                mp.playSound(mp.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 0.7f);
                                Msg.bar(mp, "<ok>+" + Msg.money(rent / Math.max(1, o.members.size())) + " Miete von " + gp.display());
                            }
                        }
                        then.run();
                    });
                }
            }
            case TAX -> {
                broadcast(gp.display() + " <mut>zahlt " + f.display() + "<mut>: <bad>" + Msg.money(f.price()));
                payTax(gp, f.price(), then);
            }
            case CHANCE -> {
                if (wheelTime()) wheel(gp, then);
                else drawCard(gp, chance, "Ereignis", "<#FB923C>", then);
            }
            case CHEST -> {
                if (wheelTime()) wheel(gp, then);
                else drawCard(gp, chest, "Gemeinschaft", "<#60A5FA>", then);
            }
            case GO_TO_JAIL -> {
                sendToJail(gp);
                Bukkit.getScheduler().runTaskLater(plugin, then, 30L);
            }
            case FREE_PARKING -> {
                if (pot > 0) {
                    long won = pot;
                    pot = 0;
                    gp.account.money += won;
                    broadcast(gp.display() + " <ok>räumt den Frei-Parken-Topf ab: " + Msg.money(won) + "!");
                    if (p != null) p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
                }
                then.run();
            }
            default -> then.run();
        }
        refreshLabels();
    }

    private void drawCard(GamePlayer gp, Deque<Cards.Card> deck, String title, String color, Runnable then) {
        Cards.Card c = deck.pollFirst();
        if (c == null) {
            then.run();
            return;
        }
        deck.addLast(c);
        for (GamePlayer o : order) {
            Player op = o.player();
            if (op == null) continue;
            if (o == gp) Msg.title(op, color + "<bold>" + title, "<txt>" + c.text(), 70);
            op.playSound(op.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 1f);
        }
        broadcast(gp.display() + " <mut>zieht " + color + title + "<mut>: <txt>" + c.text());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (phase == Phase.OVER) return;
            c.effect().apply(this, gp, then);
        }, 30L);
    }

    // ══════════════════════════════════════════════════════════════
    //  Kaufen & Versteigern
    // ══════════════════════════════════════════════════════════════

    private Field pendingBuy;
    private Runnable afterBuy;

    private void offerBuy(GamePlayer gp, Field f, Runnable then) {
        pendingBuy = f;
        afterBuy = then;
        setPhase(Phase.DECIDE);
        decide(p -> Menus.buy(p, this, f), () -> startAuction(f, then));
        Player p = gp.player();
        if (p != null) Menus.buy(p, this, f);
    }

    public void buy(Player p) {
        GamePlayer gp = byId.get(p.getUniqueId());
        Field f = pendingBuy;
        if (gp == null || gp != current() || phase != Phase.DECIDE || f == null) return;
        if (gp.account.money < f.price()) {
            Msg.send(p, "<bad>Dafür reicht dein Geld nicht.");
            return;
        }
        p.closeInventory();
        doBuy(gp, f);
    }

    /** Offenes Kaufangebot (für Bots) */
    Field pendingBuy() {
        return phase == Phase.DECIDE ? pendingBuy : null;
    }

    void botBuy(GamePlayer gp) {
        Field f = pendingBuy;
        if (gp != current() || phase != Phase.DECIDE || f == null || gp.account.money < f.price()) return;
        doBuy(gp, f);
    }

    void botDecline(GamePlayer gp) {
        Field f = pendingBuy;
        if (gp != current() || phase != Phase.DECIDE || f == null) return;
        Runnable then = afterBuy;
        startAuction(f, then);
    }

    private void doBuy(GamePlayer gp, Field f) {
        Player p = gp.player();
        Runnable then = afterBuy;
        pendingBuy = null;
        afterBuy = null;
        closeDecision();
        gp.account.money -= f.price();
        gp.bought++;
        ev(gp, Ev.BUY, 1);
        setOwner(f.index(), gp.account);
        broadcast(gp.display() + " <mut>kauft " + f.display() + " <mut>für <txt>" + Msg.money(f.price()) + "<mut>.");
        if (p != null) p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.6f);
        if (ownsGroup(gp.account, f.group()) && f.group().buildable())
            broadcast(gp.account.display() + " <acc>besitzt jetzt alle " + f.group().tag() + f.group().label + "<acc>-Straßen!");
        then.run();
    }

    public void declineBuy(Player p) {
        GamePlayer gp = byId.get(p.getUniqueId());
        Field f = pendingBuy;
        if (gp == null || gp != current() || phase != Phase.DECIDE || f == null) return;
        p.closeInventory();
        Runnable then = afterBuy;
        pendingBuy = null;
        afterBuy = null;
        closeDecision();
        startAuction(f, then);
    }

    private void startAuction(Field f, Runnable then) {
        pendingBuy = null;
        afterBuy = null;
        closeDecision();
        List<Account> bidders = new ArrayList<>();
        for (Account a : accounts) if (!a.bankrupt && a.anyOnline()) bidders.add(a);
        if (bidders.size() < 2 || rules.contains(Rule.NO_AUCTION)) {
            broadcast(f.display() + " <mut>bleibt bei der Bank.");
            then.run();
            return;
        }
        phase = Phase.AUCTION;
        auction = new Auction(this, f, bidders, () -> {
            auction = null;
            phase = Phase.MOVING;
            refreshHotbars();
            then.run();
        });
        auction.start();
        refreshHotbars();
    }

    /** Vom Auktions-Ende aufgerufen */
    void auctionWon(Account a, Field f, long price) {
        a.money -= price;
        setOwner(f.index(), a);
        GamePlayer buyer = a.members.get(0);
        for (GamePlayer gp : a.members) if (gp == current()) buyer = gp;
        buyer.bought++;
        ev(buyer, Ev.BUY, 1);
        ev(buyer, Ev.AUCTION_WIN, 1);
        view.world().playSound(view.spawn(), Sound.BLOCK_ANVIL_LAND, 0.6f, 1.4f);
        broadcast(a.display() + " <mut>ersteigert " + f.display() + " <mut>für <txt>" + Msg.money(price) + "<mut>.");
    }

    private void setOwner(int field, Account a) {
        owner[field] = a;
        view.owner(field, a == null ? null : a.color.wool);
        refreshLabels();
    }

    // ══════════════════════════════════════════════════════════════
    //  Miete
    // ══════════════════════════════════════════════════════════════

    public boolean ownsGroup(Account a, ColorGroup g) {
        if (a == null || g == null) return false;
        for (Field f : BoardData.group(g)) if (owner[f.index()] != a) return false;
        return true;
    }

    public int countOwned(Account a, ColorGroup g) {
        int n = 0;
        for (Field f : BoardData.group(g)) if (owner[f.index()] == a) n++;
        return n;
    }

    /** Aktuelle Miete (für Anzeige ohne Würfel: Werke mit 7 gerechnet) */
    public long baseRent(Field f) {
        Account o = owner[f.index()];
        if (o == null) return 0;
        long rent;
        switch (f.type()) {
            case PROPERTY -> {
                int h = houses[f.index()];
                rent = h == 0 ? f.rents()[0] * (ownsGroup(o, f.group()) ? 2L : 1L) : h >= 6 ? skyscraperRent(f) : f.rents()[h];
            }
            case RAILROAD -> rent = 25L << (Math.max(1, countOwned(o, ColorGroup.RAILROAD)) - 1);
            case UTILITY -> rent = 7L * (countOwned(o, ColorGroup.UTILITY) >= 2 ? 10 : 4);
            default -> rent = 0;
        }
        return rent;
    }

    private long rent(Field f, GamePlayer payer) {
        Account o = owner[f.index()];
        long rent;
        if (f.type() == FieldType.UTILITY) {
            int dice = lastDice;
            int factor = countOwned(o, ColorGroup.UTILITY) >= 2 ? 10 : 4;
            if (nearestRentMultiplier > 1) {
                dice = ThreadLocalRandom.current().nextInt(1, 7) + ThreadLocalRandom.current().nextInt(1, 7);
                factor = nearestRentMultiplier;
                broadcast(payer.display() + " <mut>würfelt für das Werk: <txt>" + dice);
            }
            rent = (long) dice * factor;
        } else {
            rent = baseRent(f);
            if (f.type() == FieldType.RAILROAD && nearestRentMultiplier > 1) rent *= nearestRentMultiplier;
        }
        if (event == ChaosEvent.DOUBLE_RENT) rent *= 2;
        if (event == ChaosEvent.MARKET_CRASH) rent /= 2;
        return Math.max(0, rent);
    }

    // ══════════════════════════════════════════════════════════════
    //  Geld
    // ══════════════════════════════════════════════════════════════

    public void gain(Account a, long amount, Runnable then) {
        a.money += amount;
        for (GamePlayer gp : a.members) {
            Player p = gp.player();
            if (p != null) p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
        }
        then.run();
    }

    /** Steuer/Strafe an die Bank (Chaos: in den Frei-Parken-Topf) */
    public void payTax(GamePlayer gp, long amount, Runnable then) {
        charge(gp.account, null, amount, true, then);
    }

    public void repairs(GamePlayer gp, int perHouse, int perHotel, Runnable then) {
        long sum = 0;
        for (int i = 0; i < BoardData.SIZE; i++)
            if (owner[i] == gp.account) sum += houses[i] >= 6 ? perHotel * 2L : houses[i] >= 5 ? perHotel : (long) houses[i] * perHouse;
        if (sum == 0) {
            broadcast(gp.display() + " <mut>hat nichts gebaut – Glück gehabt.");
            then.run();
            return;
        }
        broadcast(gp.display() + " <mut>zahlt <bad>" + Msg.money(sum) + " <mut>für Reparaturen.");
        payTax(gp, sum, then);
    }

    public void payEach(GamePlayer gp, long amount, Runnable then) {
        List<Account> others = new ArrayList<>();
        for (Account a : accounts) if (a != gp.account && !a.bankrupt) others.add(a);
        chain(others, 0, a -> next -> charge(gp.account, a, amount, false, next), then);
    }

    public void collectEach(GamePlayer gp, long amount, Runnable then) {
        List<Account> others = new ArrayList<>();
        for (Account a : accounts) if (a != gp.account && !a.bankrupt) others.add(a);
        chain(others, 0, a -> next -> charge(a, gp.account, amount, false, next), then);
    }

    private <T> void chain(List<T> items, int i, java.util.function.Function<T, Consumer<Runnable>> step, Runnable then) {
        if (i >= items.size() || phase == Phase.OVER) {
            then.run();
            return;
        }
        step.apply(items.get(i)).accept(() -> chain(items, i + 1, step, then));
    }

    /**
     * Bezahlen. Reicht das Geld nicht: Spieler am Zug muss Geld beschaffen (Schulden-Phase),
     * alle anderen werden automatisch liquidiert; reicht auch das nicht → Bankrott.
     */
    public void charge(Account from, Account to, long amount, boolean toPot, Runnable then) {
        if (amount <= 0 || from.bankrupt) {
            then.run();
            return;
        }
        if (from.money >= amount) {
            transfer(from, to, amount, toPot);
            then.run();
            return;
        }
        if (from.money + liquidation(from) < amount) {
            broadcast(from.display() + " <bad>kann " + Msg.money(amount) + " nicht bezahlen!");
            bankrupt(from, to);
            then.run();
            return;
        }
        GamePlayer c = current();
        if (c != null && c.account == from && c.online()) {
            debt = new Debt(from, to, amount, toPot, then);
            setPhase(Phase.DEBT);
            Player p = c.player();
            if (p != null) {
                Msg.title(p, "<bad><bold>Schulden!", "<txt>Dir fehlen " + Msg.money(amount - from.money), 50);
                Menus.debt(p, this);
            }
            decide(q -> Menus.debt(q, this), this::autoDebt);
            return;
        }
        autoLiquidate(from, amount);
        transfer(from, to, amount, toPot);
        then.run();
    }

    private void transfer(Account from, Account to, long amount, boolean toPot) {
        from.money -= amount;
        if (to != null) to.money += amount;
        else if (toPot && potActive()) pot += amount;
        updatePot();
    }

    public void payDebt(Player p) {
        Debt d = debt;
        if (d == null || phase != Phase.DEBT || !accountTurn(p)) return;
        if (d.debtor.money < d.amount) {
            Msg.send(p, "<bad>Dir fehlen noch " + Msg.money(d.amount - d.debtor.money) + ". <mut>Verkaufe Häuser oder nimm Hypotheken auf.");
            return;
        }
        p.closeInventory();
        debt = null;
        closeDecision();
        transfer(d.debtor, d.creditor, d.amount, d.toPot);
        broadcast(d.debtor.display() + " <ok>hat die Schulden beglichen.");
        phase = Phase.MOVING;
        d.then.run();
    }

    private void autoDebt() {
        Debt d = debt;
        if (d == null) return;
        debt = null;
        closeDecision();
        autoLiquidate(d.debtor, d.amount);
        if (d.debtor.money >= d.amount) {
            transfer(d.debtor, d.creditor, d.amount, d.toPot);
            broadcast(d.debtor.display() + " <mut>hat automatisch Besitz verkauft und bezahlt.");
        } else bankrupt(d.debtor, d.creditor);
        phase = Phase.MOVING;
        d.then.run();
    }

    public void declareBankrupt(Player p) {
        Debt d = debt;
        if (d == null || phase != Phase.DEBT || !accountTurn(p)) return;
        p.closeInventory();
        debt = null;
        closeDecision();
        bankrupt(d.debtor, d.creditor);
        phase = Phase.MOVING;
        d.then.run();
    }

    /** Wie viel Geld ließe sich noch beschaffen (Häuser zum halben Preis, Hypotheken)? */
    public long liquidation(Account a) {
        long v = 0;
        for (int i = 0; i < BoardData.SIZE; i++) {
            if (owner[i] != a) continue;
            Field f = BoardData.get(i);
            v += (long) (houses[i] >= 6 ? 7 : houses[i]) * f.houseCost() / 2;
            if (!mortgaged[i]) v += f.mortgage();
        }
        return v;
    }

    private void autoLiquidate(Account a, long needed) {
        // erst Häuser (immer vom höchstbebauten Feld), dann Hypotheken (günstigste zuerst)
        while (a.money < needed) {
            int best = -1;
            for (int i = 0; i < BoardData.SIZE; i++) if (owner[i] == a && houses[i] > 0 && (best < 0 || houses[i] > houses[best])) best = i;
            if (best < 0) break;
            sellHouse(a, best);
        }
        while (a.money < needed) {
            int best = -1;
            for (int i = 0; i < BoardData.SIZE; i++)
                if (owner[i] == a && !mortgaged[i] && (best < 0 || BoardData.get(i).price() < BoardData.get(best).price())) best = i;
            if (best < 0) break;
            mortgaged[best] = true;
            a.money += BoardData.get(best).mortgage();
        }
        refreshLabels();
    }

    // ══════════════════════════════════════════════════════════════
    //  Bauen, Verkaufen, Hypotheken
    // ══════════════════════════════════════════════════════════════

    public boolean mayManage(Player p) {
        return accountTurn(p) && (phase == Phase.ROLL || phase == Phase.END || phase == Phase.DEBT || (phase == Phase.DECIDE && pendingBuy != null));
    }

    /** null = erlaubt, sonst Grund */
    public String canBuild(Account a, Field f) {
        if (f.type() != FieldType.PROPERTY) return "Nur Straßen können bebaut werden.";
        if (owner[f.index()] != a) return "Das gehört dir nicht.";
        if (!ownsGroup(a, f.group())) return "Dir fehlen Straßen der Farbgruppe.";
        int min = Integer.MAX_VALUE;
        for (Field g : BoardData.group(f.group())) {
            if (mortgaged[g.index()]) return "Eine Straße der Gruppe ist belastet.";
            min = Math.min(min, houses[g.index()]);
        }
        int h = houses[f.index()];
        if (h >= 6) return "Hier steht schon ein Wolkenkratzer.";
        if (h == 5 && mode != Mode.MEGA) return "Hier steht schon ein Hotel.";
        if (h == 5 && min < 5) return "Erst Hotels auf allen Straßen der Gruppe.";
        if (h > min && !rules.contains(Rule.FREE_BUILD)) return "Baue gleichmäßig – erst die anderen Straßen.";
        if (h == 4 && hotelsLeft <= 0) return "Die Bank hat keine Hotels mehr.";
        if (h < 4 && housesLeft <= 0) return "Die Bank hat keine Häuser mehr.";
        if (a.money < buildCost(f)) return "Dafür reicht dein Geld nicht.";
        return null;
    }

    public void build(Player p, Field f) {
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp == null || !mayManage(p)) return;
        String why = canBuild(gp.account, f);
        if (why != null) {
            Msg.send(p, "<bad>" + why);
            return;
        }
        doBuild(gp, f);
    }

    /** Bot baut (Prüfung inklusive) – true = gebaut */
    boolean botBuild(GamePlayer gp, Field f) {
        if (gp != current() || !(phase == Phase.ROLL || phase == Phase.END) || canBuild(gp.account, f) != null) return false;
        doBuild(gp, f);
        return true;
    }

    private void doBuild(GamePlayer gp, Field f) {
        Player p = gp.player();
        int i = f.index();
        gp.account.money -= buildCost(f);
        houses[i]++;
        if (houses[i] == 5) {
            housesLeft += 4;
            hotelsLeft--;
        } else if (houses[i] < 5) housesLeft--;
        gp.housesBuilt++;
        ev(gp, houses[i] >= 6 ? Ev.SKYSCRAPER : houses[i] == 5 ? Ev.HOTEL : Ev.HOUSE, 1);
        view.houses(i, houses[i], skin(owner[i]));
        if (p != null) p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.6f, 1.4f);
        if (houses[i] >= 5) celebrate(f);
        broadcast(gp.display() + " <mut>baut " + (houses[i] >= 6 ? "einen <#C084FC>Wolkenkratzer" : houses[i] == 5 ? "ein <bad>Hotel" : "ein <ok>Haus") + " <mut>auf " + f.display() + "<mut>.");
        refreshLabels();
    }

    public String canSell(Account a, Field f) {
        if (owner[f.index()] != a) return "Das gehört dir nicht.";
        int h = houses[f.index()];
        if (h <= 0) return "Hier steht nichts.";
        if (!rules.contains(Rule.FREE_BUILD))
            for (Field g : BoardData.group(f.group())) if (houses[g.index()] > h) return "Verkaufe gleichmäßig – erst die anderen Straßen.";
        return null;
    }

    public void sell(Player p, Field f) {
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp == null || !mayManage(p)) return;
        String why = canSell(gp.account, f);
        if (why != null) {
            Msg.send(p, "<bad>" + why);
            return;
        }
        sellHouse(gp.account, f.index());
        p.playSound(p.getLocation(), Sound.BLOCK_WOOD_BREAK, 0.8f, 1f);
        broadcast(gp.display() + " <mut>verkauft ein Gebäude auf " + f.display() + "<mut>.");
        refreshLabels();
    }

    private void sellHouse(Account a, int i) {
        Field f = BoardData.get(i);
        a.money += (houses[i] >= 6 ? f.houseCost() * 2 : f.houseCost()) / 2;
        dropLevel(i);
    }

    /** Eine Baustufe abreißen (Vorrat der Bank anpassen) */
    private void dropLevel(int i) {
        if (houses[i] == 5) {
            hotelsLeft++;
            housesLeft = Math.max(0, housesLeft - 4);
        } else if (houses[i] < 5) housesLeft++;
        houses[i]--;
        view.houses(i, houses[i], skin(owner[i]));
    }

    private long skyscraperRent(Field f) {
        return Math.round(f.rents()[5] * 1.5 / 10.0) * 10;
    }

    private boolean allJailed(Account a) {
        for (GamePlayer m : a.members) if (!m.jailed) return false;
        return true;
    }

    public String canMortgage(Account a, Field f) {
        if (owner[f.index()] != a) return "Das gehört dir nicht.";
        if (mortgaged[f.index()]) return "Schon belastet.";
        if (f.group() != null) for (Field g : BoardData.group(f.group()))
            if (houses[g.index()] > 0) return "Verkaufe erst alle Häuser der Farbgruppe.";
        return null;
    }

    public void mortgage(Player p, Field f) {
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp == null || !mayManage(p)) return;
        if (mortgaged[f.index()]) {
            if (owner[f.index()] != gp.account) return;
            if (gp.account.money < f.unmortgage()) {
                Msg.send(p, "<bad>Zum Ablösen brauchst du " + Msg.money(f.unmortgage()) + ".");
                return;
            }
            gp.account.money -= f.unmortgage();
            mortgaged[f.index()] = false;
            broadcast(gp.display() + " <mut>löst die Hypothek auf " + f.display() + " <mut>ab.");
        } else {
            String why = canMortgage(gp.account, f);
            if (why != null) {
                Msg.send(p, "<bad>" + why);
                return;
            }
            mortgaged[f.index()] = true;
            gp.account.money += f.mortgage();
            broadcast(gp.display() + " <mut>nimmt eine Hypothek auf " + f.display() + " <mut>auf (<ok>+" + Msg.money(f.mortgage()) + "<mut>).");
        }
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
        refreshLabels();
    }

    // ══════════════════════════════════════════════════════════════
    //  Gefängnis
    // ══════════════════════════════════════════════════════════════

    /** Bot im Gefängnis: Karte nutzen oder zahlen */
    void botJail(GamePlayer gp, boolean pay) {
        if (gp != current() || !gp.jailed || phase != Phase.ROLL || rolledThisTurn) return;
        long fine = plugin.getConfig().getLong("money.jail-fine", 50);
        closeDecision();
        if (gp.account.jailCards > 0) {
            gp.account.jailCards--;
            release(gp, "nutzt eine Gefängnis-frei-Karte");
        } else if (pay && gp.account.money >= fine) {
            transfer(gp.account, null, fine, true);
            release(gp, "zahlt " + Msg.money(fine) + " und ist frei");
        }
    }

    boolean rolledThisTurn() {
        return rolledThisTurn;
    }

    void botRoll(GamePlayer gp) {
        roll(gp);
    }

    void botEnd(GamePlayer gp) {
        if (gp == current() && phase == Phase.END) nextTurn();
    }

    void botDebt() {
        if (phase == Phase.DEBT) autoDebt();
    }

    public void payJail(Player p) {
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp == null || gp != current() || !gp.jailed || phase != Phase.ROLL || rolledThisTurn) return;
        long fine = plugin.getConfig().getLong("money.jail-fine", 50);
        if (gp.account.money < fine) {
            Msg.send(p, "<bad>Dafür reicht dein Geld nicht.");
            return;
        }
        p.closeInventory();
        closeDecision();
        transfer(gp.account, null, fine, true);
        release(gp, "zahlt " + Msg.money(fine) + " und ist frei");
    }

    public void useJailCard(Player p) {
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp == null || gp != current() || !gp.jailed || phase != Phase.ROLL || rolledThisTurn || gp.account.jailCards <= 0) return;
        p.closeInventory();
        closeDecision();
        gp.account.jailCards--;
        release(gp, "nutzt eine Gefängnis-frei-Karte");
    }

    private void release(GamePlayer gp, String how) {
        gp.jailed = false;
        gp.jailTurns = 0;
        view.place(gp.id, BoardData.JAIL, gp.slot, false);
        broadcast(gp.display() + " <ok>" + how + ".");
        refreshHotbars();
    }

    // ══════════════════════════════════════════════════════════════
    //  Handel
    // ══════════════════════════════════════════════════════════════

    public boolean mayTrade(Player p) {
        return accountTurn(p) && (phase == Phase.ROLL || phase == Phase.END || phase == Phase.DEBT) && offer == null;
    }

    public void propose(Player p, Trade t) {
        if (!mayTrade(p)) {
            Msg.send(p, "<bad>Handeln geht nur in deinem Zug (vor dem Würfeln, am Zugende oder bei Schulden) und wenn kein anderes Angebot offen ist.");
            return;
        }
        String why = t.validate(this);
        if (why != null) {
            Msg.send(p, "<bad>" + why);
            return;
        }
        Player target = null;
        for (GamePlayer gp : t.to.members) if (gp.online() && !gp.bot) target = gp.player();
        if (target == null && t.to.botOnly()) {
            offer = t;
            Msg.send(p, "<ok>Angebot an " + t.to.display() + " <ok>gesendet – der Bot überlegt …");
            refreshHotbars();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (offer != t) return;
                offer = null;
                long gap = BotBrain.tradeGap(this, t);
                String bad = t.validate(this);
                if (gap == 0 && bad == null) execute(t);
                else if (bad != null) broadcastTo(t.from, "<bad>Handel nicht mehr möglich: " + bad);
                else if (gap < 0) broadcastTo(t.from, "<bad>" + t.to.display() + " <bad>lehnt ab – zu wenig Geld übrig.");
                else broadcastTo(t.from, "<bad>" + t.to.display() + " <bad>lehnt ab. <mut>Mit <acc>" + Msg.money(gap)
                        + " <mut>mehr würde er zusagen.");
                refreshHotbars();
            }, 50L);
            return;
        }
        if (target == null) {
            Msg.send(p, "<bad>Niemand aus " + t.to.display() + " <bad>ist online.");
            return;
        }
        offer = t;
        Player tp = target;
        Msg.send(p, "<ok>Angebot an " + t.to.display() + " <ok>gesendet.");
        Msg.title(tp, "<acc><bold>Handelsangebot", "<txt>von " + t.from.display(), 40);
        tp.playSound(tp.getLocation(), Sound.ENTITY_VILLAGER_TRADE, 1f, 1f);
        Menus.review(tp, this, t);
        refreshHotbars();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (offer == t) cancelOffer();
        }, 20L * 30);
    }

    public void answer(Player p, boolean accept) {
        Trade t = offer;
        GamePlayer gp = byId.get(p.getUniqueId());
        if (t == null || gp == null || gp.account != t.to) return;
        offer = null;
        p.closeInventory();
        refreshHotbars();
        if (!accept) {
            broadcastTo(t.from, "<bad>" + t.to.display() + " <bad>lehnt dein Angebot ab.");
            Msg.send(p, "<mut>Angebot abgelehnt.");
            return;
        }
        String why = t.validate(this);
        if (why != null) {
            Msg.send(p, "<bad>Handel nicht mehr möglich: " + why);
            broadcastTo(t.from, "<bad>Handel nicht mehr möglich: " + why);
            return;
        }
        execute(t);
    }

    private void execute(Trade t) {
        GamePlayer c = current();
        if (c != null && c.account == t.from) ev(c, Ev.TRADE, 1);
        for (GamePlayer m : t.to.members) ev(m, Ev.TRADE, 1);
        t.from.money += t.takeMoney - t.giveMoney;
        t.to.money += t.giveMoney - t.takeMoney;
        for (int i : t.give) setOwner(i, t.to);
        for (int i : t.take) setOwner(i, t.from);
        if (t.giveFree > 0) t.to.rentFree.merge(t.from.id, round + t.giveFree, Math::max);
        if (t.takeFree > 0) t.from.rentFree.merge(t.to.id, round + t.takeFree, Math::max);
        broadcast("<acc>Handel: <txt>" + t.from.display() + " <mut>⇄ " + t.to.display() + " <mut>(" + t.summary() + "<mut>)");
        for (GamePlayer m : order) {
            Player mp = m.player();
            if (mp != null && (m.account == t.from || m.account == t.to)) mp.playSound(mp.getLocation(), Sound.ENTITY_VILLAGER_YES, 1f, 1.2f);
        }
        refreshLabels();
    }

    // ══════════════════════════════════════════════════════════════
    //  Bankrott & Spielende
    // ══════════════════════════════════════════════════════════════

    private void bankrupt(Account a, Account creditor) {
        if (a.bankrupt) return;
        a.bankrupt = true;
        for (GamePlayer m : a.members) ev(m, Ev.BANKRUPT, 1);
        bankruptCount++;
        int alive = 0;
        for (Account o : accounts) if (!o.bankrupt) alive++;
        a.place = alive + 1;
        if (creditor != null && !creditor.bankrupt) {
            creditor.money += Math.max(0, a.money);
            creditor.jailCards += a.jailCards;
        }
        a.money = 0;
        a.jailCards = 0;
        a.loan = 0;
        for (int i = 0; i < BoardData.SIZE; i++) {
            if (owner[i] != a) continue;
            Field f = BoardData.get(i);
            if (houses[i] > 0) {
                long value = (long) (houses[i] >= 6 ? 7 : houses[i]) * f.houseCost() / 2;
                if (creditor != null && !creditor.bankrupt) creditor.money += value;
                if (houses[i] >= 5) hotelsLeft++;
                else housesLeft += houses[i];
                houses[i] = 0;
                view.houses(i, 0);
            }
            if (creditor != null && !creditor.bankrupt) setOwner(i, creditor);
            else {
                mortgaged[i] = false;
                setOwner(i, null);
            }
        }
        for (GamePlayer gp : a.members) {
            view.removeToken(gp.id);
            Player p = gp.player();
            if (p != null) {
                Msg.title(p, "<bad><bold>Bankrott!", "<mut>Du schaust ab jetzt zu", 60);
                p.playSound(p.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.5f, 1.2f);
            }
        }
        broadcast(a.display() + " <bad><bold>ist bankrott!</bold>" + (creditor != null ? " <mut>Alles geht an " + creditor.display() + "<mut>." : ""));
        refreshLabels();
        refreshHotbars();
        checkWin();
    }

    private void checkWin() {
        if (phase == Phase.OVER) return;
        List<Account> alive = new ArrayList<>();
        for (Account a : accounts) if (!a.bankrupt) alive.add(a);
        boolean human = false;
        for (Account a : alive) if (!a.botOnly()) human = true;
        if (!human && alive.size() > 1) {
            finishByWorth("Nur noch Bots im Spiel");
            return;
        }
        if (alive.size() == 1) finish(alive.get(0), "Alle anderen sind pleite");
        else if (alive.isEmpty()) finish(null, "Alle sind pleite");
    }

    public long worth(Account a) {
        long v = a.money - a.loan;
        for (int i = 0; i < BoardData.SIZE; i++) {
            if (owner[i] != a) continue;
            Field f = BoardData.get(i);
            v += mortgaged[i] ? f.mortgage() : f.price();
            v += (long) houses[i] * f.houseCost();
        }
        return v;
    }

    private void finishByWorth(String reason) {
        List<Account> alive = new ArrayList<>();
        for (Account a : accounts) if (!a.bankrupt) alive.add(a);
        alive.sort(Comparator.comparingLong(this::worth).reversed());
        finish(alive.isEmpty() ? null : alive.get(0), reason);
    }

    private void finish(Account winner, String reason) {
        if (phase == Phase.OVER) return;
        phase = Phase.OVER;
        closeDecision();
        if (auction != null) auction.cancel();
        auction = null;
        if (minigame != null) minigame.cancel();
        minigame = null;
        if (ticker != null) ticker.cancel();
        // Platzierungen: Lebende nach Vermögen, dann Bankrotte nach Reihenfolge
        List<Account> alive = new ArrayList<>();
        for (Account a : accounts) if (!a.bankrupt) alive.add(a);
        alive.sort(Comparator.comparingLong(this::worth).reversed());
        if (winner != null) {
            alive.remove(winner);
            alive.add(0, winner);
        }
        for (int k = 0; k < alive.size(); k++) alive.get(k).place = k + 1;
        Map<Account, Long> worth = new HashMap<>();
        for (Account a : accounts) worth.put(a, worth(a));
        broadcast("");
        broadcast("<acc><bold>Spielende</bold> <mut>– " + reason);
        List<Account> ranking = new ArrayList<>(accounts);
        ranking.sort(Comparator.comparingInt(a -> a.place));
        for (Account a : ranking)
            broadcast("<acc>#" + a.place + " " + a.display() + " <mut>– " + (a.bankrupt ? "<bad>bankrott" : "<txt>" + Msg.money(worth.get(a))));
        for (GamePlayer gp : order) {
            Player p = gp.player();
            if (p == null) continue;
            p.hideBossBar(bar);
            boolean won = winner != null && gp.account == winner;
            if (won) {
                Msg.title(p, "<acc><bold>SIEG!", "<txt>Du bist der Monopolist", 80);
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            } else {
                Msg.title(p, winner == null ? "<mut>Spielende" : winner.display(), winner == null ? "" : "<txt>gewinnt die Partie", 80);
            }
        }
        for (GamePlayer gp : order) {
            plugin.progress().check(this, gp);
            ev(gp, Ev.GAME, 1);
            if (winner != null && gp.account == winner) ev(gp, Ev.WIN, 1);
        }
        if (winner != null) for (GamePlayer gp : winner.members) {
            Location l = view.tokenLocation(gp.id);
            Cosmetic fx = gp.bot ? Cosmetic.FEUERWERK : Cosmetic.parse(plugin.profiles().get(gp.id, gp.name).effect, Cosmetic.FEUERWERK);
            if (l != null) Effects.win(plugin, l, fx, gp.account.color.color);
        }
        awards();
        payBets(winner);
        recordHistory();
        for (UUID f : new ArrayList<>(followers)) {
            Player fp = Bukkit.getPlayer(f);
            if (fp != null) stopFollow(fp);
        }
        followers.clear();
        ranked();
        view.status(winner == null ? "<mut>Spielende" : "<acc><bold>🏆 " + winner.display() + "</bold>\n<txt>gewinnt!");
        arena.finished(this, winner, worth);
    }

    // ══════════════════════════════════════════════════════════════
    //  Kosmetik (Häuser-Skins, Lauf-Spuren)
    // ══════════════════════════════════════════════════════════════

    private void applyCosmetics() {
        for (GamePlayer gp : order) {
            if (gp.bot) continue;
            var pr = plugin.profiles().get(gp.id, gp.name);
            view.trail(gp.id, Cosmetic.parse(pr.trail, Cosmetic.SPUR_KEINE).trail());
        }
    }

    /** Häuser-Skin eines Kontos (erster echter Spieler entscheidet) */
    public org.bukkit.Material[] skin(Account a) {
        if (a == null) return Cosmetic.HAUS_STANDARD.houseBlocks();
        return skins.computeIfAbsent(a.id, k -> {
            for (GamePlayer gp : a.members)
                if (!gp.bot) return Cosmetic.parse(plugin.profiles().get(gp.id, gp.name).house, Cosmetic.HAUS_STANDARD).houseBlocks();
            return Cosmetic.HAUS_STANDARD.houseBlocks();
        });
    }

    // ══════════════════════════════════════════════════════════════
    //  Vermögensverlauf
    // ══════════════════════════════════════════════════════════════

    private void recordHistory() {
        for (Account a : accounts) history.computeIfAbsent(a.id, k -> new ArrayList<>()).add(a.bankrupt ? 0 : Math.max(0, worth(a)));
    }

    /** Karte mit dem Vermögensverlauf (null, wenn es nichts zu zeigen gibt) */
    public ItemStack chartItem() {
        List<de.crafterteam.monopoly.util.WorthChart.Line> lines = new ArrayList<>();
        List<String> lore = new ArrayList<>();
        for (Account a : accounts) {
            List<Long> v = history.get(a.id);
            if (v == null || v.isEmpty()) continue;
            lines.add(new de.crafterteam.monopoly.util.WorthChart.Line(new java.awt.Color(a.color.color.asRGB()), v));
            lore.add(a.display() + " <mut>– Spitze " + Msg.money(java.util.Collections.max(v)));
        }
        if (lines.isEmpty()) return null;
        lore.add("<dim>In die Hand nehmen zum Ansehen");
        return de.crafterteam.monopoly.util.WorthChart.item(view.world(), "Vermoegen je Runde", lines, "<acc><bold>Vermögensverlauf", lore);
    }

    // ══════════════════════════════════════════════════════════════
    //  Ranked
    // ══════════════════════════════════════════════════════════════

    private void ranked() {
        if (!plugin.ranked().enabled() || arena.privateCode() != null) return;
        Map<UUID, String> names = new HashMap<>();
        Map<UUID, Integer> places = new HashMap<>();
        for (GamePlayer gp : order) {
            if (gp.bot) return; // Partien mit Bots zählen nicht
            names.put(gp.id, gp.name);
            places.put(gp.id, gp.account.place <= 0 ? order.size() : gp.account.place);
        }
        if (places.size() < plugin.getConfig().getInt("ranked.min-players", 2)) return;
        plugin.ranked().gameOver(names, places);
    }

    // ══════════════════════════════════════════════════════════════
    //  AFK & Bot-Übernahme
    // ══════════════════════════════════════════════════════════════

    /** Echter Spieler, für den gerade ein Bot spielt (AFK oder Verbindung weg) */
    public boolean autopilot(GamePlayer gp) {
        return !gp.bot && (gp.afk || !gp.online()) && plugin.getConfig().getBoolean("players.afk-bot", true);
    }

    /** Spieler hat etwas getan → AFK-Modus aus */
    public void active(Player p) {
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp == null || !gp.afk) return;
        gp.afk = false;
        broadcast(gp.display() + " <ok>ist zurück <mut>und spielt wieder selbst.");
        Msg.bar(p, "<ok>Willkommen zurück – du spielst wieder selbst.");
    }

    // ══════════════════════════════════════════════════════════════
    //  Zuschauer-Kamera
    // ══════════════════════════════════════════════════════════════

    public boolean following(UUID id) {
        return followers.contains(id);
    }

    public boolean retargeting() {
        return retargeting;
    }

    public void toggleFollow(Player p) {
        if (followers.contains(p.getUniqueId())) {
            stopFollow(p);
            return;
        }
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp != null && !gp.account.bankrupt) {
            Msg.send(p, "<bad>Die Kamera gibt es nur für Zuschauer.");
            return;
        }
        followers.add(p.getUniqueId());
        p.closeInventory();
        p.setGameMode(org.bukkit.GameMode.SPECTATOR);
        follow(p);
        Msg.send(p, "<info>Die Kamera folgt jetzt dem Spieler am Zug. <dim>Schleichen beendet sie.");
    }

    private void follow(Player p) {
        GamePlayer c = current();
        org.bukkit.entity.Entity e = c == null ? null : view.tokenEntity(c.id);
        if (e == null || !p.isOnline()) return;
        retargeting = true;
        try {
            if (p.getGameMode() != org.bukkit.GameMode.SPECTATOR) p.setGameMode(org.bukkit.GameMode.SPECTATOR);
            p.setSpectatorTarget(null);
            p.setSpectatorTarget(e);
        } finally {
            retargeting = false;
        }
        Msg.bar(p, "<mut>Kamera: " + c.display());
    }

    private void updateFollowers() {
        for (UUID id : new ArrayList<>(followers)) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || !arena.contains(p) && !arena.spectators().contains(p)) followers.remove(id);
            else follow(p);
        }
    }

    public void stopFollow(Player p) {
        followers.remove(p.getUniqueId());
        retargeting = true;
        try {
            p.setSpectatorTarget(null);
        } finally {
            retargeting = false;
        }
        p.setGameMode(org.bukkit.GameMode.ADVENTURE);
        p.setAllowFlight(true);
        p.teleport(view.spawn());
        de.crafterteam.monopoly.gui.Hotbar.spectator(p);
        Msg.bar(p, "<mut>Kamera beendet.");
    }

    // ══════════════════════════════════════════════════════════════
    //  Schnellbahn (Hausregel)
    // ══════════════════════════════════════════════════════════════

    public long railCost() {
        return plugin.getConfig().getLong("money.rail-travel", 50);
    }

    private Runnable railOffer(GamePlayer gp, Runnable then) {
        return () -> {
            if (phase == Phase.OVER || railTravelled || gp != current() || gp.account.bankrupt || gp.jailed
                    || gp.account.money < railCost() || gp.bot || autopilot(gp) || gp.player() == null) {
                then.run();
                return;
            }
            railTravelled = true;
            railThen = then;
            setPhase(Phase.DECIDE);
            decide(p -> Menus.rail(p, this), () -> railChoose(gp, -1));
            Menus.rail(gp.player(), this);
        };
    }

    public void railChoose(Player p, int target) {
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp == null || gp != current() || railThen == null || phase != Phase.DECIDE) return;
        p.closeInventory();
        railChoose(gp, target);
    }

    private void railChoose(GamePlayer gp, int target) {
        Runnable then = railThen;
        if (then == null) return;
        railThen = null;
        closeDecision();
        setPhase(Phase.MOVING);
        if (target < 0 || target == gp.position || BoardData.get(target).type() != FieldType.RAILROAD) {
            then.run();
            return;
        }
        broadcast(gp.display() + " <mut>nimmt die <pri>Schnellbahn <mut>zum " + BoardData.get(target).display() + " <dim>(" + Msg.money(railCost()) + ")");
        charge(gp.account, null, railCost(), true, () -> {
            if (phase == Phase.OVER || gp.account.bankrupt) {
                then.run();
                return;
            }
            moveTo(gp, target, false, then);
        });
    }

    // ══════════════════════════════════════════════════════════════
    //  Glücksrad (Chaos)
    // ══════════════════════════════════════════════════════════════

    private boolean wheelTime() {
        return mode == Mode.CHAOS && ThreadLocalRandom.current().nextDouble() < cfgDouble("wheel-chance", 0.35);
    }

    private static final String[] WHEEL = {"<ok>+250", "<bad>-150", "<bad>Gefängnis", "<acc>Gratis-Haus", "<ok>Alle zahlen 50",
            "<info>Nochmal würfeln", "<ok>Topf leeren", "<ok>+10 % Zinsen"};

    private void wheel(GamePlayer gp, Runnable then) {
        int pick = ThreadLocalRandom.current().nextInt(WHEEL.length);
        broadcast(gp.display() + " <mut>dreht das <acc><bold>Glücksrad</bold><mut>!");
        int spins = 14;
        long t = 0;
        for (int k = 0; k <= spins; k++) {
            int idx = Math.floorMod(pick - spins + k, WHEEL.length);
            boolean last = k == spins;
            t += 2 + k / 3;
            float pitch = 0.6f + k * 0.08f;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (phase == Phase.OVER) return;
                for (GamePlayer o : order) {
                    Player op = o.player();
                    if (op == null) continue;
                    Msg.title(op, "<acc><bold>🎡 Glücksrad", (last ? "<bold>" : "") + WHEEL[idx], last ? 50 : 8);
                    op.playSound(op.getLocation(), last ? Sound.ENTITY_PLAYER_LEVELUP : Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, pitch);
                }
            }, t);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (phase == Phase.OVER) return;
            wheelEffect(gp, pick, then);
        }, t + 25);
    }

    private void wheelEffect(GamePlayer gp, int pick, Runnable then) {
        Account a = gp.account;
        broadcast(gp.display() + " <mut>– Glücksrad: " + WHEEL[pick]);
        switch (pick) {
            case 0 -> gain(a, 250, then);
            case 1 -> payTax(gp, 150, then);
            case 2 -> {
                sendToJail(gp);
                Bukkit.getScheduler().runTaskLater(plugin, then, 30L);
            }
            case 3 -> {
                List<Field> own = new ArrayList<>();
                for (Field f : BoardData.FIELDS) if (f.type() == FieldType.PROPERTY && owner[f.index()] == a) own.add(f);
                java.util.Collections.shuffle(own);
                boolean built = false;
                for (Field f : own) {
                    int cost = buildCost(f);
                    a.money += cost;
                    if (canBuild(a, f) == null) {
                        doBuild(gp, f);
                        built = true;
                        break;
                    }
                    a.money -= cost;
                }
                if (built) then.run();
                else {
                    broadcast("<mut>Kein Bauplatz frei – stattdessen <ok>+100<mut>.");
                    gain(a, 100, then);
                }
            }
            case 4 -> collectEach(gp, 50, then);
            case 5 -> {
                rolledDouble = true;
                then.run();
            }
            case 6 -> {
                if (pot > 0) {
                    long won = pot;
                    pot = 0;
                    a.money += won;
                    broadcast(gp.display() + " <ok>räumt den Topf ab: " + Msg.money(won) + "!");
                    then.run();
                } else gain(a, 100, then);
            }
            default -> gain(a, Math.max(10, Math.round(a.money * 0.1 / 10.0) * 10), then);
        }
        refreshLabels();
    }

    // ══════════════════════════════════════════════════════════════
    //  Auszeichnungen am Spielende
    // ══════════════════════════════════════════════════════════════

    private void awards() {
        broadcast("");
        broadcast("<acc><bold>Auszeichnungen");
        award("💰 Mietkönig", g -> g.rentEarned, true);
        award("💸 Großzahler", g -> g.rentPaid, true);
        award("🏗 Bauherr", g -> g.housesBuilt, false);
        award("🛒 Einkaufsbummel", g -> g.bought, false);
        award("🎮 Minigame-Ass", g -> g.minigamesWon, false);
        for (GamePlayer gp : order) {
            Player p = gp.player();
            if (p == null) continue;
            Msg.send(p, "<mut>Deine Partie: <txt>" + gp.bought + " <mut>Käufe, <txt>" + gp.housesBuilt + " <mut>Gebäude, Miete <ok>+"
                    + Msg.money(gp.rentEarned) + " <mut>/ <bad>-" + Msg.money(gp.rentPaid));
        }
    }

    private void award(String title, java.util.function.ToLongFunction<GamePlayer> stat, boolean money) {
        GamePlayer best = null;
        long v = 0;
        for (GamePlayer gp : order) {
            long x = stat.applyAsLong(gp);
            if (x > v) {
                v = x;
                best = gp;
            }
        }
        if (best != null) broadcast("<acc>" + title + " <mut>– " + best.display() + " <txt>" + (money ? Msg.money(v) : String.valueOf(v)));
    }

    // ══════════════════════════════════════════════════════════════
    //  Bankkredit
    // ══════════════════════════════════════════════════════════════

    public boolean loansEnabled() {
        return plugin.getConfig().getBoolean("money.loan.enabled", true);
    }

    public long loanMax() {
        return plugin.getConfig().getLong("money.loan.max", 500);
    }

    public int loanInterest() {
        return plugin.getConfig().getInt("money.loan.interest-percent", 20);
    }

    public int loanRounds() {
        return Math.max(1, plugin.getConfig().getInt("money.loan.rounds", 5));
    }

    public long loanRepay(long amount) {
        return amount + amount * loanInterest() / 100;
    }

    public void takeLoan(Player p, long amount) {
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp == null || !mayManage(p) || !loansEnabled()) return;
        Account a = gp.account;
        if (a.loan > 0) {
            Msg.send(p, "<bad>Du hast schon einen Kredit offen.");
            return;
        }
        amount = Math.max(0, Math.min(amount, loanMax()));
        if (amount <= 0) return;
        a.loan = loanRepay(amount);
        a.loanDue = round + loanRounds();
        a.money += amount;
        broadcast(gp.display() + " <mut>nimmt einen <acc>Bankkredit <mut>über <ok>" + Msg.money(amount) + " <mut>auf (zurück: <txt>"
                + Msg.money(a.loan) + " <mut>in Runde <txt>" + a.loanDue + "<mut>).");
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        refreshLabels();
    }

    public void repayLoan(Player p) {
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp == null || !mayManage(p)) return;
        Account a = gp.account;
        if (a.loan <= 0) return;
        if (a.money < a.loan) {
            Msg.send(p, "<bad>Zum Zurückzahlen brauchst du " + Msg.money(a.loan) + ".");
            return;
        }
        a.money -= a.loan;
        broadcast(gp.display() + " <ok>zahlt den Bankkredit zurück <mut>(" + Msg.money(a.loan) + ").");
        a.loan = 0;
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
    }

    // ══════════════════════════════════════════════════════════════
    //  Zuschauer-Wetten (Netzwerk-Coins)
    // ══════════════════════════════════════════════════════════════

    public record Bet(int account, long amount) {
    }

    private final Map<UUID, Bet> bets = new HashMap<>();

    public int betsUntil() {
        return plugin.getConfig().getInt("betting.until-round", 3);
    }

    public boolean betsOpen() {
        return plugin.getConfig().getBoolean("betting.enabled", true) && phase != Phase.OVER && round <= betsUntil();
    }

    public Bet bet(UUID id) {
        return bets.get(id);
    }

    /** Summe aller Wetten (auf ein Konto oder alle bei null) */
    public long betPool(Account a) {
        long n = 0;
        for (Bet b : bets.values()) if (a == null || b.account() == a.id) n += b.amount();
        return n;
    }

    public void placeBet(Player p, Account a, long amount) {
        UUID id = p.getUniqueId();
        if (!betsOpen()) {
            Msg.send(p, "<bad>Wetten sind nur bis Runde " + betsUntil() + " möglich.");
            return;
        }
        GamePlayer gp = byId.get(id);
        if (gp != null && !gp.account.bankrupt) {
            Msg.send(p, "<bad>Mitspieler können nicht wetten.");
            return;
        }
        if (a.bankrupt || (gp != null && gp.account == a)) {
            Msg.send(p, "<bad>Darauf kannst du nicht wetten.");
            return;
        }
        Bet old = bets.get(id);
        if (old != null && old.account() != a.id) {
            Msg.send(p, "<bad>Du hast schon auf ein anderes Konto gewettet.");
            return;
        }
        long max = plugin.getConfig().getLong("betting.max", 500);
        long now = old == null ? 0 : old.amount();
        long add = Math.min(amount, max - now);
        if (add <= 0) {
            Msg.send(p, "<bad>Höchsteinsatz: " + max + " Coins.");
            return;
        }
        plugin.coins().spend(id, add, "Monopoly-Wette", ok -> {
            if (!ok) {
                Msg.send(p, "<bad>Dafür reichen deine Coins nicht.");
                return;
            }
            if (!betsOpen()) {
                plugin.coins().add(id, add, "Monopoly-Wette zurück");
                Msg.send(p, "<bad>Wetten sind schon geschlossen – Coins zurück.");
                return;
            }
            Bet cur = bets.get(id);
            bets.put(id, new Bet(a.id, (cur == null ? 0 : cur.amount()) + add));
            broadcast("<txt>" + Msg.esc(p.getName()) + " <mut>wettet <acc>" + add + " Coins <mut>auf " + a.display() + "<mut>.");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.4f);
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof de.crafterteam.monopoly.util.Gui g && "bets".equals(g.kind()))
                Menus.bets(p, this);
        });
    }

    /** Topf aufteilen: wer auf den Sieger gesetzt hat, teilt den Topf (mindestens 1,5× Einsatz) */
    private void payBets(Account winner) {
        if (bets.isEmpty()) return;
        long pool = betPool(null), onWinner = winner == null ? 0 : betPool(winner);
        for (Map.Entry<UUID, Bet> e : bets.entrySet()) {
            UUID id = e.getKey();
            Bet b = e.getValue();
            Player p = Bukkit.getPlayer(id);
            if (winner == null || onWinner == 0) {
                plugin.coins().add(id, b.amount(), "Monopoly-Wette zurück");
                if (p != null) Msg.send(p, "<mut>Niemand hat richtig getippt – deine <txt>" + b.amount() + " Coins <mut>kommen zurück.");
            } else if (b.account() == winner.id) {
                long win = Math.max(b.amount() * pool / onWinner, b.amount() * 3 / 2);
                plugin.coins().add(id, win, "Monopoly-Wette gewonnen");
                if (p != null) Msg.send(p, "<ok><bold>Wette gewonnen!</bold> <acc>+" + win + " Coins");
            } else if (p != null) Msg.send(p, "<bad>Wette verloren <mut>(" + b.amount() + " Coins).");
        }
        bets.clear();
    }

    /** Server-Stopp: Wetten zurückzahlen */
    private void refundBets() {
        for (Map.Entry<UUID, Bet> e : bets.entrySet()) plugin.coins().add(e.getKey(), e.getValue().amount(), "Monopoly-Wette zurück");
        bets.clear();
    }

    // ══════════════════════════════════════════════════════════════
    //  Handelsangebote von Bots
    // ══════════════════════════════════════════════════════════════

    void botPropose(Trade t) {
        if (offer != null || t.validate(this) != null) return;
        Player target = null;
        for (GamePlayer gp : t.to.members) if (gp.online() && !gp.bot) target = gp.player();
        if (target == null) return;
        offer = t;
        Player tp = target;
        broadcast(t.from.display() + " <mut>macht " + t.to.display() + " <mut>ein Handelsangebot.");
        Msg.title(tp, "<acc><bold>Handelsangebot", "<txt>von " + t.from.display(), 40);
        tp.playSound(tp.getLocation(), Sound.ENTITY_VILLAGER_TRADE, 1f, 1f);
        Menus.review(tp, this, t);
        refreshHotbars();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (offer == t) cancelOffer();
        }, 20L * 30);
    }

    /** Offenes Angebot zurückziehen (Zugwechsel/Ablauf) */
    private void cancelOffer() {
        Trade t = offer;
        if (t == null) return;
        offer = null;
        for (GamePlayer gp : t.to.members) {
            Player tp = gp.player();
            if (tp == null) continue;
            if (tp.getOpenInventory().getTopInventory().getHolder() instanceof de.crafterteam.monopoly.util.Gui g && "review".equals(g.kind()))
                tp.closeInventory();
            Msg.send(tp, "<mut>Das Handelsangebot von " + t.from.display() + " <mut>ist abgelaufen.");
        }
        broadcastTo(t.from, "<mut>Dein Angebot ist abgelaufen.");
        refreshHotbars();
    }

    /** Kamera fliegt mit der eigenen Figur (Profil-Einstellung); zurück an den alten Platz danach */
    private Runnable camera(GamePlayer gp) {
        Player p = gp.player();
        if (p == null || gp.bot || gp.afk || !plugin.profiles().get(p).camera) return () -> {
        };
        org.bukkit.entity.Entity e = view.tokenEntity(gp.id);
        if (e == null) return () -> {
        };
        Location back = p.getLocation();
        p.closeInventory();
        p.setGameMode(org.bukkit.GameMode.SPECTATOR);
        p.setSpectatorTarget(e);
        return () -> {
            if (!p.isOnline()) return;
            p.setSpectatorTarget(null);
            p.setGameMode(org.bukkit.GameMode.ADVENTURE);
            p.teleport(back);
            p.setAllowFlight(true);
        };
    }

    private void ev(GamePlayer gp, Ev e, long n) {
        plugin.progress().event(this, gp, e, n);
    }

    /** Polizeisirene beim Gang ins Gefängnis */
    private void siren(GamePlayer gp) {
        Location l = view.tokenLocation(gp.id);
        if (l == null) return;
        for (int k = 0; k < 6; k++) {
            float pitch = k % 2 == 0 ? 1.8f : 1.2f;
            Bukkit.getScheduler().runTaskLater(plugin, () -> view.world().playSound(l, Sound.BLOCK_NOTE_BLOCK_PLING, 1.2f, pitch), k * 5L);
        }
    }

    /** Hotel/Wolkenkratzer: Feuerwerk + Applaus */
    private void celebrate(Field f) {
        Location l = view.fieldCenter(f.index(), 2);
        firework(l, Color.RED);
        view.world().playSound(l, Sound.ENTITY_PLAYER_LEVELUP, 1.2f, 1f);
        view.world().playSound(l, Sound.ENTITY_VILLAGER_CELEBRATE, 1.2f, 1f);
    }

    private void firework(Location l, Color c) {
        for (int k = 0; k < 3; k++)
            Bukkit.getScheduler().runTaskLater(plugin, () -> l.getWorld().spawn(l, Firework.class, fw -> {
                FireworkMeta m = fw.getFireworkMeta();
                m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE).withColor(c, Color.YELLOW).withFlicker().build());
                m.setPower(1);
                fw.setFireworkMeta(m);
            }), k * 12L);
    }

    /** Spieler verlässt die Partie endgültig */
    public void quit(UUID id) {
        GamePlayer gp = byId.get(id);
        if (gp == null || phase == Phase.OVER) return;
        Player p = gp.player();
        if (p != null) p.hideBossBar(bar);
        gp.offlineSince = System.currentTimeMillis() - 1_000_000L;
        Account a = gp.account;
        boolean anyLeft = false;
        for (GamePlayer m : a.members) if (m != gp && m.online()) anyLeft = true;
        if (!a.bankrupt && !anyLeft) {
            broadcast(gp.display() + " <mut>hat die Partie verlassen.");
            boolean wasTurn = current() != null && current().account == a;
            if (auction != null) auction.drop(a);
            bankrupt(a, null);
            if (wasTurn && phase != Phase.OVER && (phase == Phase.ROLL || phase == Phase.END || phase == Phase.DECIDE || phase == Phase.DEBT)) {
                debt = null;
                closeDecision();
                nextTurn();
            }
        } else if (!a.bankrupt) {
            broadcast(gp.display() + " <mut>hat die Partie verlassen – " + a.display() + " <mut>spielt weiter.");
            view.removeToken(gp.id);
        }
    }

    public void onDisconnect(UUID id) {
        GamePlayer gp = byId.get(id);
        if (gp == null || phase == Phase.OVER) return;
        gp.offlineSince = System.currentTimeMillis();
        broadcast(gp.display() + " <mut>hat die Verbindung verloren – seine Züge laufen automatisch.");
        if (current() == gp) timer = Math.min(timer, 3);
    }

    public void onReconnect(Player p) {
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp == null) return;
        gp.offlineSince = 0;
        p.showBossBar(bar);
        p.teleport(view.spawn());
        broadcast(gp.display() + " <ok>ist wieder da.");
        refreshHotbars();
    }

    // ══════════════════════════════════════════════════════════════
    //  Chaos-Ereignisse
    // ══════════════════════════════════════════════════════════════

    private void rollEvent(Runnable then) {
        ChaosEvent[] all = ChaosEvent.values();
        event = all[ThreadLocalRandom.current().nextInt(all.length)];
        for (GamePlayer gp : order) {
            Player p = gp.player();
            if (p == null) continue;
            Msg.title(p, "<bad><bold>⚡ " + event.label, "<txt>" + event.text, 60);
            p.playSound(p.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5f, 1.4f);
        }
        broadcast("<bad><bold>Chaos-Ereignis:</bold> <txt>" + event.label + " <mut>– " + event.text);
        List<Account> alive = new ArrayList<>();
        for (Account a : accounts) if (!a.bankrupt) alive.add(a);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        switch (event) {
            case TAX_RAIN -> {
                for (Account a : alive) {
                    long t = a.money / 10;
                    a.money -= t;
                    pot += t;
                }
                updatePot();
            }
            case LOTTO -> {
                if (!alive.isEmpty()) {
                    Account a = alive.get(r.nextInt(alive.size()));
                    a.money += 300;
                    broadcast(a.display() + " <ok>gewinnt den Lotto-Jackpot!");
                }
            }
            case ROBIN_HOOD -> {
                if (alive.size() >= 2) {
                    alive.sort(Comparator.comparingLong(a -> a.money));
                    Account poor = alive.get(0), rich = alive.get(alive.size() - 1);
                    long amount = Math.min(200, rich.money);
                    rich.money -= amount;
                    poor.money += amount;
                    broadcast(rich.display() + " <mut>gibt " + poor.display() + " <ok>" + Msg.money(amount) + "<mut>.");
                }
            }
            case SHUFFLE -> {
                for (GamePlayer gp : order) {
                    if (gp.account.bankrupt || gp.jailed) continue;
                    int to;
                    do to = r.nextInt(BoardData.SIZE); while (to == BoardData.GO_TO_JAIL);
                    gp.position = to;
                    view.jump(gp.id, to, gp.slot, false, () -> {
                    });
                }
            }
            case EARTHQUAKE -> {
                List<Integer> built = new ArrayList<>();
                for (int i = 0; i < BoardData.SIZE; i++) if (houses[i] > 0) built.add(i);
                if (!built.isEmpty()) {
                    int i = built.get(r.nextInt(built.size()));
                    dropLevel(i);
                    broadcast("<bad>Das Erdbeben trifft " + BoardData.get(i).display() + "<bad>!");
                }
            }
            case LUCKY -> {
                for (Account a : alive) a.money += 100;
            }
            default -> {
            }
        }
        refreshLabels();
        Bukkit.getScheduler().runTaskLater(plugin, then, 60L);
    }

    // ══════════════════════════════════════════════════════════════
    //  Minigames
    // ══════════════════════════════════════════════════════════════

    private void startMinigame(Runnable then) {
        List<GamePlayer> ps = new ArrayList<>();
        for (GamePlayer gp : order) if (!gp.account.bankrupt && gp.online() && !gp.bot) ps.add(gp);
        if (ps.size() < 2) {
            then.run();
            return;
        }
        phase = Phase.MINIGAME;
        closeDecision();
        refreshHotbars();
        minigame = Minigames.random(this, ps, ranking -> {
            minigame = null;
            rewardMinigame(ranking);
            phase = Phase.MOVING;
            for (GamePlayer gp : ps) {
                Player p = gp.player();
                if (p != null && arena.contains(p)) {
                    p.closeInventory();
                    p.teleport(view.spawn());
                }
            }
            refreshHotbars();
            Bukkit.getScheduler().runTaskLater(plugin, then, 40L);
        });
        minigame.begin();
    }

    private void rewardMinigame(List<GamePlayer> ranking) {
        List<Integer> rewards = cfg == null ? List.of(300, 150, 75) : cfg.getIntegerList("minigame-rewards");
        if (rewards.isEmpty()) rewards = List.of(300, 150, 75);
        if (ranking.isEmpty()) {
            broadcast("<mut>Niemand hat das Minigame gewonnen.");
            return;
        }
        for (int k = 0; k < ranking.size() && k < rewards.size(); k++) {
            GamePlayer gp = ranking.get(k);
            int amount = rewards.get(k);
            gp.account.money += amount;
            if (k == 0) {
                gp.minigamesWon++;
            ev(gp, Ev.MINIGAME_WIN, 1);
                Player p = gp.player();
                if (p != null) {
                    Msg.title(p, "<acc><bold>Gewonnen!", "<ok>+" + Msg.money(amount), 50);
                    p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.2f);
                }
            }
            broadcast("<acc>#" + (k + 1) + " " + gp.display() + " <ok>+" + Msg.money(amount));
        }
    }

    // ══════════════════════════════════════════════════════════════
    //  Entscheidungen, Timer, Anzeige
    // ══════════════════════════════════════════════════════════════

    private void decide(Consumer<Player> menu, Runnable timeout) {
        decision = new Decision(menu, timeout);
        refreshHotbars();
    }

    private void closeDecision() {
        decision = null;
    }

    /** Entscheidungs-Menü erneut öffnen (Hotbar) */
    public void reopen(Player p) {
        if (auction != null && auction.bidder(p) != null) {
            auction.open(p);
            return;
        }
        if (offer != null) {
            GamePlayer gp = byId.get(p.getUniqueId());
            if (gp != null && gp.account == offer.to) {
                Menus.review(p, this, offer);
                return;
            }
        }
        if (minigame != null) {
            minigame.reopen(p);
            return;
        }
        if (decision != null && isTurn(p)) decision.menu().accept(p);
        else if (debt != null && accountTurn(p)) Menus.debt(p, this);
    }

    /** Kann p gerade etwas entscheiden (für das Hotbar-Item)? */
    public boolean hasPending(Player p) {
        GamePlayer gp = byId.get(p.getUniqueId());
        if (gp == null) return false;
        if (auction != null && auction.bidder(p) != null) return true;
        if (offer != null && gp.account == offer.to) return true;
        if (minigame != null && minigame.hasMenu()) return true;
        return (decision != null && isTurn(p)) || (debt != null && accountTurn(p));
    }

    private void tick() {
        if (phase == Phase.OVER) return;
        // Zeitlimit
        int maxMin = cfgInt("max-minutes", 0);
        if (maxMin > 0 && System.currentTimeMillis() - startedAt > maxMin * 60_000L && phase != Phase.MINIGAME && phase != Phase.AUCTION
                && phase != Phase.MOVING) {
            finishByWorth("Zeitlimit erreicht");
            return;
        }
        // Dauerhaft weg → raus
        long now = System.currentTimeMillis();
        int grace = plugin.getConfig().getInt("players.reconnect-seconds", 120);
        for (GamePlayer gp : new ArrayList<>(order))
            if (gp.offlineSince > 0 && now - gp.offlineSince > grace * 1000L && !gp.account.bankrupt) {
                boolean all = true;
                for (GamePlayer m : gp.account.members) if (m.online()) all = false;
                if (all) quit(gp.id);
                if (phase == Phase.OVER) return;
            }
        GamePlayer c = current();
        if (auction != null) BotBrain.auction(this, auction);
        if (winter && ++snowTick % 2 == 0) view.snow();
        if (c != null && (c.bot || autopilot(c)) && (phase == Phase.ROLL || phase == Phase.END || phase == Phase.DECIDE || phase == Phase.DEBT) && --botWait <= 0) {
            botWait = 2;
            BotBrain.turn(this, c);
            if (phase == Phase.OVER) return;
        }
        if (c != null && (phase == Phase.ROLL || phase == Phase.END || phase == Phase.DECIDE || phase == Phase.DEBT)) {
            if (!c.online()) timer = Math.min(timer, 2);
            timer--;
            if (timer <= 0) timeout(c);
            else if (timer <= 5) {
                Player p = c.player();
                if (p != null) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 2f);
            }
        }
        if (phase == Phase.OVER) return;
        updateBar();
        updateSidebars();
    }

    private void timeout(GamePlayer c) {
        Player p = c.player();
        // nur wer gar nicht gewürfelt hat, gilt als AFK (Zugende vergessen ist normal)
        if (phase == Phase.ROLL && !c.bot && !c.afk && c.online() && plugin.getConfig().getBoolean("players.afk-bot", true)) {
            c.afk = true;
            broadcast(c.display() + " <mut>scheint AFK zu sein – <info>ein Bot spielt weiter<mut>, bis er zurück ist.");
            if (p != null) Msg.title(p, "<bad><bold>AFK?", "<mut>Ein Bot spielt für dich – klick ein Item, um zu übernehmen", 80);
        }
        if (p != null && p.getOpenInventory().getTopInventory().getHolder() instanceof de.crafterteam.monopoly.util.Gui) p.closeInventory();
        switch (phase) {
            case ROLL -> roll(c);
            case END -> nextTurn();
            case DECIDE -> {
                Decision d = decision;
                closeDecision();
                if (d != null) d.timeout().run();
                else proceed();
            }
            case DEBT -> autoDebt();
            default -> {
            }
        }
    }

    private void updateBar() {
        GamePlayer c = current();
        String what = switch (phase) {
            case ROLL -> "würfelt";
            case MOVING -> "zieht";
            case DECIDE -> "entscheidet";
            case AUCTION -> "Auktion läuft";
            case DEBT -> "<bad>muss Schulden begleichen";
            case END -> "beendet den Zug";
            case MINIGAME -> "Minigame";
            case OVER -> "";
        };
        boolean timed = phase == Phase.ROLL || phase == Phase.END || phase == Phase.DECIDE || phase == Phase.DEBT;
        String name = c == null ? "" : c.display();
        bar.name(Msg.mm(phase == Phase.MINIGAME ? "<acc><bold>Minigame</bold> <mut>" + (minigame == null ? "" : minigame.name())
                : phase == Phase.AUCTION && auction != null ? "<acc>Auktion: " + auction.field().display() + " <mut>– " + Msg.money(auction.highest()) + " <txt>" + auction.timer() + "s"
                : name + " <mut>" + what + (timed ? " <txt>" + timer + "s" : "") + (event != null ? " <dim>| <bad>⚡ " + event.label : "")));
        bar.progress(timed ? Math.max(0f, Math.min(1f, timer / (float) Math.max(turnSeconds, phase == Phase.DEBT ? 45 : 1))) : 1f);
        bar.color(c == null ? BossBar.Color.WHITE : switch (c.account.color) {
            case RED -> BossBar.Color.RED;
            case BLUE -> BossBar.Color.BLUE;
            case LIME -> BossBar.Color.GREEN;
            case YELLOW, ORANGE -> BossBar.Color.YELLOW;
            case PURPLE -> BossBar.Color.PURPLE;
        });
    }

    private void updateStatus() {
        GamePlayer c = current();
        if (c == null) return;
        view.status(c.display() + "\n<mut>ist am Zug  <dim>| <mut>Runde <txt>" + round);
    }

    private void updatePot() {
        if (potActive()) view.pot("<ok><bold>Topf</bold>\n<txt>" + Msg.money(pot));
    }

    public void refreshLabels() {
        for (Field f : BoardData.FIELDS) {
            String line;
            Account o = owner[f.index()];
            if (f.type().ownable()) {
                if (o == null) line = f.display() + "\n<acc>" + Msg.money(f.price());
                else if (mortgaged[f.index()]) line = f.display() + "\n" + o.display() + " <bad>(belastet)";
                else {
                    int h = houses[f.index()];
                    String b = h == 0 ? "" : h >= 6 ? " <#C084FC>🏙" : h >= 5 ? " <bad>🏨" : " <ok>" + "⌂".repeat(h);
                    line = f.display() + b + "\n" + o.display() + " <mut>Miete <txt>" + (f.type() == FieldType.UTILITY
                            ? (countOwned(o, ColorGroup.UTILITY) >= 2 ? "10" : "4") + "× Wurf" : Msg.money(baseRent(f)));
                }
            } else if (f.type() == FieldType.TAX) line = f.display() + "\n<bad>" + Msg.money(f.price());
            else if (f.type() == FieldType.GO) line = f.display() + " ➜\n<ok>+" + Msg.money(plugin.getConfig().getLong("money.go-salary", 200));
            else if (f.type() == FieldType.CHANCE) line = "<#FB923C><bold>?</bold>\n" + f.display();
            else line = f.display();
            view.label(f.index(), line);
        }
        updatePot();
    }

    public void refreshHotbars() {
        for (GamePlayer gp : order) {
            Player p = gp.player();
            if (p != null && arena.contains(p)) Hotbar.game(p, this);
        }
    }

    private void updateSidebars() {
        long left = 0;
        int maxMin = cfgInt("max-minutes", 0);
        if (maxMin > 0) left = Math.max(0, (startedAt + maxMin * 60_000L - System.currentTimeMillis()) / 1000);
        GamePlayer c = current();
        List<String> base = new ArrayList<>();
        base.add("<dim>" + "─".repeat(18));
        base.add("<mut>Modus <txt>" + mode.display());
        base.add("<mut>Runde <txt>" + round + (mode == Mode.SPEED && cfgInt("max-rounds", 0) > 0 ? "<dim>/" + cfgInt("max-rounds", 0) : "")
                + (maxMin > 0 ? "  <mut>⏱ <txt>" + Msg.time((int) left) : ""));
        base.add(" ");
        base.add("<mut>Am Zug: " + (c == null ? "<dim>–" : c.display()));
        base.add("  ");
        List<Account> sorted = new ArrayList<>(accounts);
        sorted.sort(Comparator.comparing((Account a) -> a.bankrupt).thenComparing(Comparator.comparingLong(this::worth).reversed()));
        for (Account a : sorted) {
            if (base.size() >= 13) break;
            base.add(a.bankrupt ? "<dim><st>" + Msg.esc(a.name) + "</st> <bad>✖" : a.color.tag() + "● <txt>" + Msg.esc(shorten(a.name)) + " <acc>" + Msg.money(a.money));
        }
        for (GamePlayer gp : order) {
            Player p = gp.player();
            if (p == null || !arena.contains(p)) continue;
            List<String> lines = new ArrayList<>(base);
            lines.add("   ");
            lines.add(gp.account.bankrupt ? "<bad>Bankrott – du schaust zu" : "<mut>Vermögen <ok>" + Msg.money(worth(gp.account)));
            Sidebar.show(p, lines);
        }
        for (Player p : arena.spectators()) {
            List<String> lines = new ArrayList<>(base);
            lines.add("   ");
            lines.add("<mut>Du schaust zu");
            Sidebar.show(p, lines);
        }
    }

    private static String shorten(String s) {
        return s.length() > 12 ? s.substring(0, 12) : s;
    }

    public void broadcast(String mm) {
        arena.broadcast(mm);
    }

    private void broadcastTo(Account a, String mm) {
        for (GamePlayer gp : a.members) {
            Player p = gp.player();
            if (p != null) Msg.send(p, mm);
        }
    }

    /** Server stoppt / Arena wird zurückgesetzt */
    public void shutdown() {
        if (phase != Phase.OVER) refundBets();
        phase = Phase.OVER;
        if (ticker != null) ticker.cancel();
        if (auction != null) auction.cancel();
        if (minigame != null) minigame.cancel();
        for (GamePlayer gp : order) {
            Player p = gp.player();
            if (p != null) p.hideBossBar(bar);
        }
        for (Player p : arena.spectators()) p.hideBossBar(bar);
    }

    public void showBar(Player p) {
        p.showBossBar(bar);
    }

    public void hideBar(Player p) {
        p.hideBossBar(bar);
    }
}
