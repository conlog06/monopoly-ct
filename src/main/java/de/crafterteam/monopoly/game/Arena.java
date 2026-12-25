package de.crafterteam.monopoly.game;

import de.crafterteam.monopoly.Monopoly;
import de.crafterteam.monopoly.board.BoardView;
import de.crafterteam.monopoly.gui.Hotbar;
import de.crafterteam.monopoly.util.Msg;
import de.crafterteam.monopoly.util.Sidebar;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Ein Brett mit Wartebereich, Countdown und laufender Partie. */
public final class Arena {

    public enum State {
        WAITING("<ok>Wartet", "WAITING"),
        COUNTDOWN("<acc>Startet", "COUNTDOWN"),
        INGAME("<info>Läuft", "INGAME"),
        ENDING("<mut>Ende", "ENDING");

        public final String label;
        public final String network;

        State(String label, String network) {
            this.label = label;
            this.network = network;
        }

        public boolean joinable() {
            return this == WAITING || this == COUNTDOWN;
        }
    }

    private final Monopoly plugin;
    private final int id;
    private final BoardView view;
    private final Set<UUID> players = new LinkedHashSet<>();
    private final Set<UUID> spectators = new LinkedHashSet<>();
    private final Map<UUID, Mode> votes = new HashMap<>();
    private final Map<UUID, Token> tokens = new HashMap<>();
    private final Map<UUID, Integer> teams = new HashMap<>();
    private final Set<UUID> botVotes = new java.util.HashSet<>();
    private final Map<UUID, Set<Rule>> ruleVotes = new HashMap<>();
    private final Set<UUID> pauseVotes = new java.util.HashSet<>();
    /** Gespeicherter Spielstand, der auf Fortsetzung wartet */
    private org.bukkit.configuration.file.YamlConfiguration saved;
    private boolean autoResume;
    private String privateCode;
    private UUID host;
    /** Admin: null = automatisch (Solo/Abstimmung), 0 = Bots aus, sonst auf so viele Teilnehmer auffüllen */
    private Integer adminBots;
    private boolean solo;
    private State state = State.WAITING;
    private int countdown = -1;
    private Game game;
    private Mode lastMode;

    public Arena(Monopoly plugin, int id, BoardView view) {
        this.plugin = plugin;
        this.id = id;
        this.view = view;
    }

    public int id() {
        return id;
    }

    public BoardView view() {
        return view;
    }

    public State state() {
        return state;
    }

    public Game game() {
        return game;
    }

    public int minPlayers() {
        return Math.max(2, plugin.getConfig().getInt("players.min", 2));
    }

    public int maxPlayers() {
        return Math.min(6, Math.max(2, plugin.getConfig().getInt("players.max", 6)));
    }

    public int playerCount() {
        return players.size();
    }

    public boolean hasRoom() {
        return players.size() < maxPlayers();
    }

    public boolean contains(Player p) {
        return players.contains(p.getUniqueId()) || spectators.contains(p.getUniqueId());
    }

    public boolean isPlayer(UUID id) {
        return players.contains(id);
    }

    public Set<UUID> playerIds() {
        return players;
    }

    public List<Player> online() {
        List<Player> l = new ArrayList<>();
        for (UUID u : players) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) l.add(p);
        }
        return l;
    }

    public List<Player> spectators() {
        List<Player> l = new ArrayList<>();
        for (UUID u : spectators) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) l.add(p);
        }
        return l;
    }

    public Mode fixedMode() {
        return Mode.parse(plugin.getConfig().getString("fixed-modes." + id));
    }

    public Monopoly plugin() {
        return plugin;
    }

    /** Anzeigename in der Lobby-Auswahl */
    public String mapName() {
        Mode m = game != null ? game.mode() : fixedMode();
        if (privateCode != null) return view.layout().name + " #" + id + " · Privat";
        return view.layout().name + " #" + id + (m != null ? " · " + m.label : "");
    }

    // ══════════════════════════════════════════════════════════════
    //  Beitreten & Verlassen
    // ══════════════════════════════════════════════════════════════

    public boolean join(Player p) {
        return join(p, false);
    }

    /** @param invited mit Code einer privaten Runde */
    public boolean join(Player p, boolean invited) {
        if (contains(p)) return true;
        if (!state.joinable() || !hasRoom()) return false;
        if (privateCode != null && !invited && !p.getUniqueId().equals(host)) return false;
        if (saved != null && !savedHumans().contains(p.getUniqueId())) return false;
        players.add(p.getUniqueId());
        prepare(p);
        p.teleport(view.spawn());
        Hotbar.waiting(p, this);
        broadcast("<txt>" + Msg.esc(p.getName()) + " <mut>ist beigetreten <dim>(" + players.size() + "/" + maxPlayers() + ")");
        // Party-Mitglieder automatisch ins gleiche Team
        String party = plugin.db().party(p.getUniqueId());
        if (party != null)
            for (UUID o : players) {
                if (o.equals(p.getUniqueId()) || !party.equals(plugin.db().party(o))) continue;
                Integer t = teams.get(o);
                if (t != null && teamMembers(t).size() < Math.max(2, plugin.getConfig().getInt("modes.TEAMS.team-size", 2))) teams.put(p.getUniqueId(), t);
            }
        checkStart();
        refreshWaitingHotbars();
        return true;
    }

    public void spectate(Player p) {
        if (contains(p)) return;
        spectators.add(p.getUniqueId());
        prepare(p);
        p.teleport(view.spawn());
        Hotbar.spectator(p);
        if (game != null) game.showBar(p);
        Msg.send(p, "<mut>Du schaust bei <txt>Brett " + id + " <mut>zu.");
    }

    private void prepare(Player p) {
        p.setGameMode(GameMode.ADVENTURE);
        var hp = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(hp == null ? 20 : hp.getValue());
        p.setFoodLevel(20);
        p.setSaturation(20);
        p.setExp(0);
        p.setLevel(0);
        p.setFireTicks(0);
        p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
        p.getInventory().clear();
        p.setAllowFlight(true);
        p.setFlying(false);
    }

    /** Spieler verlässt freiwillig (Item/Befehl) oder Server */
    public void leave(Player p, boolean quit) {
        UUID u = p.getUniqueId();
        boolean was = players.remove(u) | spectators.remove(u);
        if (!was) return;
        votes.remove(u);
        tokens.remove(u);
        teams.remove(u);
        botVotes.remove(u);
        ruleVotes.remove(u);
        if (players.size() != 1) solo = false;
        if (players.isEmpty() && state.joinable()) {
            privateCode = null;
            host = null;
        }
        if (game != null) {
            GamePlayer gp = game.player(u);
            if (quit && gp != null && !gp.account.bankrupt && state == State.INGAME) {
                // Verbindung weg: Platz bleibt kurz frei (Wiederverbinden möglich)
                players.add(u);
                game.onDisconnect(u);
                return;
            }
            game.quit(u);
            game.hideBar(p);
        }
        Sidebar.remove(p);
        if (!quit) {
            p.getInventory().clear();
            p.setAllowFlight(false);
        }
        if (state.joinable()) broadcast("<txt>" + Msg.esc(p.getName()) + " <mut>hat verlassen <dim>(" + players.size() + "/" + maxPlayers() + ")");
        if (state == State.COUNTDOWN && players.size() < startMin()) {
            countdown = -1;
            state = State.WAITING;
            broadcast("<bad>Zu wenige Spieler – Countdown abgebrochen.");
        }
        refreshWaitingHotbars();
        if (state == State.INGAME && players.isEmpty()) reset();
    }

    /** Spieler kommt zurück auf den Server, während seine Partie läuft */
    public boolean rejoin(Player p) {
        if (game == null || state != State.INGAME) return false;
        GamePlayer gp = game.player(p.getUniqueId());
        if (gp == null || gp.account.bankrupt || !players.contains(p.getUniqueId())) return false;
        prepare(p);
        game.onReconnect(p);
        return true;
    }

    // ══════════════════════════════════════════════════════════════
    //  Auswahl im Wartebereich
    // ══════════════════════════════════════════════════════════════

    public Mode vote(Player p) {
        return votes.get(p.getUniqueId());
    }

    public void vote(Player p, Mode m) {
        if (!state.joinable()) return;
        votes.put(p.getUniqueId(), m);
        broadcast("<txt>" + Msg.esc(p.getName()) + " <mut>stimmt für " + m.display() + " <dim>(" + votes(m) + ")");
    }

    public int votes(Mode m) {
        int n = 0;
        for (Mode v : votes.values()) if (v == m) n++;
        return n;
    }

    public Token token(Player p) {
        return tokens.getOrDefault(p.getUniqueId(), Token.KOPF);
    }

    public boolean tokenTaken(Token t, Player except) {
        for (Map.Entry<UUID, Token> e : tokens.entrySet()) if (e.getValue() == t && !e.getKey().equals(except.getUniqueId())) return true;
        return false;
    }

    public boolean token(Player p, Token t) {
        if (!state.joinable() || (t.unique() && tokenTaken(t, p))) return false;
        if (t.price > 0 && !plugin.profiles().get(p).owned.contains("token:" + t.name())) return false;
        if (t.winter && !de.crafterteam.monopoly.util.Season.winter(plugin)) return false;
        tokens.put(p.getUniqueId(), t);
        return true;
    }

    public Integer team(Player p) {
        return teams.get(p.getUniqueId());
    }

    public boolean team(Player p, int t) {
        if (!state.joinable()) return false;
        if (t < 0) {
            teams.remove(p.getUniqueId());
            return true;
        }
        int size = Math.max(2, plugin.getConfig().getInt("modes.TEAMS.team-size", 2));
        if (teamMembers(t).size() >= size && !Integer.valueOf(t).equals(teams.get(p.getUniqueId()))) return false;
        teams.put(p.getUniqueId(), t);
        return true;
    }

    public List<String> teamMembers(int t) {
        List<String> l = new ArrayList<>();
        for (Map.Entry<UUID, Integer> e : teams.entrySet())
            if (e.getValue() == t) {
                Player p = Bukkit.getPlayer(e.getKey());
                if (p != null) l.add(p.getName());
            }
        return l;
    }

    // ══════════════════════════════════════════════════════════════
    //  Hausregeln
    // ══════════════════════════════════════════════════════════════

    public int ruleVotes(Rule r) {
        int n = 0;
        for (Set<Rule> s : ruleVotes.values()) if (s.contains(r)) n++;
        return n;
    }

    public boolean ruleVote(Player p, Rule r) {
        Set<Rule> s = ruleVotes.get(p.getUniqueId());
        return s != null && s.contains(r);
    }

    /** Immer aktiv (Config) oder Mehrheit der Spieler im Wartebereich */
    public Set<Rule> activeRules() {
        Set<Rule> out = java.util.EnumSet.noneOf(Rule.class);
        for (String s : plugin.getConfig().getStringList("rules.always")) {
            try {
                out.add(Rule.valueOf(s.toUpperCase(java.util.Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        int n = Math.max(1, players.size());
        for (Rule r : Rule.values()) if (ruleVotes(r) * 2 > n) out.add(r);
        return out;
    }

    public void toggleRule(Player p, Rule r) {
        if (!state.joinable()) return;
        Set<Rule> s = ruleVotes.computeIfAbsent(p.getUniqueId(), k -> java.util.EnumSet.noneOf(Rule.class));
        boolean yes = s.add(r);
        if (!yes) s.remove(r);
        boolean active = activeRules().contains(r);
        broadcast("<txt>" + Msg.esc(p.getName()) + " <mut>stimmt " + (yes ? "<ok>für" : "<bad>gegen") + " <txt>" + r.label
                + " <dim>(" + ruleVotes(r) + "/" + players.size() + ")" + (active ? " <ok>✔ aktiv" : ""));
    }

    // ══════════════════════════════════════════════════════════════
    //  Bots
    // ══════════════════════════════════════════════════════════════

    public boolean botsAllowed() {
        return plugin.getConfig().getBoolean("bots.enabled", true) && (adminBots == null || adminBots > 0);
    }

    public Integer adminBots() {
        return adminBots;
    }

    /** Admin: null = automatisch, 0 = aus, n = auf n Teilnehmer auffüllen */
    public void adminBots(Integer n) {
        adminBots = n;
        if (n != null && n == 0) {
            solo = false;
            botVotes.clear();
        }
        refreshWaitingHotbars();
        checkStart();
    }

    /** Wie viele Bots kämen beim Start dazu? */
    public int botCount() {
        if (!plugin.getConfig().getBoolean("bots.enabled", true)) return 0;
        int real = players.size(), max = maxPlayers();
        if (real <= 0) return 0;
        if (adminBots != null) return adminBots <= 0 ? 0 : Math.max(0, Math.min(max, adminBots) - real);
        if (solo && real == 1) return Math.max(1, Math.min(max - 1, plugin.getConfig().getInt("bots.solo-count", 3)));
        if (botVotes.size() * 2 > real) return Math.max(0, Math.min(max, plugin.getConfig().getInt("bots.fill-to", 4)) - real);
        return 0;
    }

    /** Mindestzahl echter Spieler für den Start */
    private int startMin() {
        if (saved != null) return 1;
        return botCount() > 0 ? 1 : minPlayers();
    }

    // ══════════════════════════════════════════════════════════════
    //  Speichern, Pause, Fortsetzen
    // ══════════════════════════════════════════════════════════════

    private java.io.File saveFile() {
        return new java.io.File(plugin.getDataFolder(), "saves/arena-" + id + ".yml");
    }

    public boolean hasSave() {
        return saved != null;
    }

    public void loadSave() {
        java.io.File f = saveFile();
        if (!f.isFile()) return;
        saved = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(f);
        autoResume = true;
        view.status("<acc>Pausierte Partie\n<mut>wartet auf ihre Spieler");
    }

    /** Echte Spieler des gespeicherten Spielstands */
    public Set<UUID> savedHumans() {
        Set<UUID> s = new java.util.LinkedHashSet<>();
        if (saved == null) return s;
        var ps = saved.getConfigurationSection("players");
        if (ps == null) return s;
        for (String k : ps.getKeys(false)) {
            if (ps.getBoolean(k + ".bot")) continue;
            String u = ps.getString(k + ".uuid");
            if (u != null && !ps.getBoolean(k + ".gone")) s.add(UUID.fromString(u));
        }
        return s;
    }

    private int savedPresent() {
        int n = 0;
        for (UUID u : savedHumans()) if (players.contains(u)) n++;
        return n;
    }

    /** Laufende Partie auf die Platte schreiben (Server-Stopp) */
    public boolean saveGame() {
        if (game == null || state != State.INGAME || game.phase() == Game.Phase.OVER) return false;
        try {
            java.io.File f = saveFile();
            f.getParentFile().mkdirs();
            game.snapshot().save(f);
            return true;
        } catch (java.io.IOException e) {
            plugin.getLogger().warning("Spielstand Brett " + id + " nicht gespeichert: " + e.getMessage());
            return false;
        }
    }

    /** Partie pausieren: Spielstand speichern, alle bleiben im Wartebereich */
    public void pause(String reason) {
        if (!saveGame()) return;
        saved = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(saveFile());
        autoResume = false;
        game.shutdown();
        game = null;
        pauseVotes.clear();
        view.resetGame();
        view.status("<acc>Pausierte Partie\n<mut>wartet auf ihre Spieler");
        state = State.WAITING;
        countdown = -1;
        spectators.removeIf(u -> {
            Player p = Bukkit.getPlayer(u);
            if (p != null) {
                Sidebar.remove(p);
                plugin.arenas().afterRound(p);
            }
            return true;
        });
        for (Player p : online()) {
            p.setGameMode(GameMode.ADVENTURE);
            p.teleport(view.spawn());
            Hotbar.waiting(p, this);
            Msg.title(p, "<acc><bold>Pause", "<mut>" + reason, 60);
        }
        broadcast("<acc>Partie pausiert <mut>(" + reason + "). Fortsetzen über das Item im Wartebereich – auch nach einem Neustart.");
    }

    public void togglePause(Player p) {
        if (game == null || state != State.INGAME) return;
        GamePlayer gp = game.player(p.getUniqueId());
        if (gp == null || gp.bot || gp.account.bankrupt) return;
        if (!pauseVotes.add(p.getUniqueId())) pauseVotes.remove(p.getUniqueId());
        int humans = 0;
        for (GamePlayer o : game.players()) if (!o.bot && !o.account.bankrupt && o.online()) humans++;
        pauseVotes.removeIf(u -> game.player(u) == null || !game.player(u).online());
        broadcast("<txt>" + Msg.esc(p.getName()) + " <mut>möchte pausieren <dim>(" + pauseVotes.size() + "/" + humans + ", Mehrheit nötig)");
        if (pauseVotes.size() * 2 > humans) pause("Abstimmung");
    }

    /** Fortsetzen anstoßen (genug Spieler da oder Admin) */
    public boolean resumeNow(boolean force) {
        if (saved == null || !state.joinable() || players.isEmpty()) return false;
        int total = savedHumans().size(), here = savedPresent();
        if (!force && here * 2 < total) return false;
        state = State.COUNTDOWN;
        countdown = Math.min(countdown < 0 ? 10 : countdown, 10);
        broadcast("<ok>Fortsetzung in 10 Sekunden" + (here < total ? " <mut>– fehlende Spieler werden automatisch gespielt." : "."));
        return true;
    }

    public void discardSave() {
        saved = null;
        saveFile().delete();
        if (state.joinable() && game == null) view.status("<ok>Wartet auf Spieler\n<mut>Brett " + id);
        refreshWaitingHotbars();
    }

    // ══════════════════════════════════════════════════════════════
    //  Private Runden
    // ══════════════════════════════════════════════════════════════

    public String privateCode() {
        return privateCode;
    }

    public boolean isHost(Player p) {
        return host != null && host.equals(p.getUniqueId());
    }

    /** Frei & leer? Dann privat machen */
    public boolean makePrivate(Player p) {
        if (!state.joinable() || !players.isEmpty() || saved != null) return false;
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder();
        java.util.Random r = new java.util.Random();
        for (int i = 0; i < 5; i++) sb.append(chars.charAt(r.nextInt(chars.length())));
        privateCode = sb.toString();
        host = p.getUniqueId();
        return true;
    }

    /** Für die Lobby-Auswahl: private/pausierte Bretter nicht anbieten */
    public String networkState() {
        return privateCode != null || saved != null ? State.INGAME.network : state.network;
    }

    public boolean botVote(Player p) {
        return botVotes.contains(p.getUniqueId());
    }

    public int botVotes() {
        return botVotes.size();
    }

    public void toggleBotVote(Player p) {
        if (!state.joinable() || !botsAllowed()) return;
        boolean yes = botVotes.add(p.getUniqueId());
        if (!yes) botVotes.remove(p.getUniqueId());
        broadcast("<txt>" + Msg.esc(p.getName()) + " <mut>stimmt " + (yes ? "<ok>für" : "<bad>gegen") + " <mut>Bots <dim>(" + botVotes.size() + "/" + players.size() + ")"
                + (botCount() > 0 ? " <ok>→ Bots spielen mit" : ""));
        refreshWaitingHotbars();
        checkStart();
    }

    /** Allein im Wartebereich: gegen Bots spielen */
    public void solo(Player p) {
        if (!state.joinable() || !botsAllowed() || players.size() != 1 || !players.contains(p.getUniqueId())) return;
        solo = true;
        state = State.COUNTDOWN;
        countdown = Math.min(countdown < 0 ? 10 : countdown, 10);
        broadcast("<ok>Solo-Runde gegen " + botCount() + " Bots startet gleich!");
        refreshWaitingHotbars();
    }

    private void refreshWaitingHotbars() {
        if (!state.joinable()) return;
        for (Player o : online()) Hotbar.waiting(o, this);
    }

    private List<GamePlayer> makeBots(int count, int slot, Set<Token> used) {
        List<String> names = plugin.getConfig().getStringList("bots.names");
        if (names.isEmpty()) names = List.of("Anton", "Berta", "Carl", "Dora", "Emil", "Frieda");
        List<Token> free = new ArrayList<>();
        for (Token t : Token.values()) if (t.unique() && t.price == 0 && !used.contains(t)) free.add(t);
        java.util.Collections.shuffle(free);
        List<GamePlayer> l = new ArrayList<>();
        for (int k = 0; k < count; k++) {
            Token t = k < free.size() ? free.get(k) : Token.KOPF;
            used.add(t);
            String name = "Bot " + names.get(k % names.size());
            UUID id = UUID.nameUUIDFromBytes(("monopoly-bot-" + this.id + "-" + k).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            l.add(new GamePlayer(id, name, t, slot + k, true));
        }
        return l;
    }

    // ══════════════════════════════════════════════════════════════
    //  Countdown & Start
    // ══════════════════════════════════════════════════════════════

    private void checkStart() {
        if (state == State.COUNTDOWN && players.size() < startMin()) {
            state = State.WAITING;
            countdown = -1;
        }
        if (state == State.WAITING && players.size() >= startMin()) {
            state = State.COUNTDOWN;
            countdown = plugin.getConfig().getInt("countdown.seconds", 60);
        }
        if (state == State.COUNTDOWN && players.size() >= maxPlayers())
            countdown = Math.min(countdown, plugin.getConfig().getInt("countdown.full", 10));
    }

    /** VIP/Admin: Countdown verkürzen */
    public boolean quickStart() {
        if (!state.joinable() || players.size() < startMin()) return false;
        state = State.COUNTDOWN;
        countdown = Math.min(countdown < 0 ? 10 : countdown, 10);
        return true;
    }

    /** jede Sekunde */
    public void tick() {
        if (state == State.WAITING && saved != null && autoResume && !players.isEmpty() && savedPresent() >= savedHumans().size()) resumeNow(true);
        if (state == State.WAITING) {
            for (Player p : online()) {
                Msg.bar(p, "<mut>Warte auf Spieler <txt>" + players.size() + "<dim>/" + maxPlayers() + " <dim>| <mut>mindestens <txt>" + minPlayers());
                waitingSidebar(p);
            }
            return;
        }
        if (state != State.COUNTDOWN) return;
        if (players.size() < startMin()) {
            state = State.WAITING;
            countdown = -1;
            return;
        }
        for (Player p : online()) {
            Msg.bar(p, "<acc>Start in <txt>" + countdown + "s <dim>| <mut>Modus: " + leadingMode().display());
            p.setLevel(countdown);
            waitingSidebar(p);
            if (countdown <= 5 || countdown == 10 || countdown == 30) {
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, countdown <= 5 ? 1.6f : 1f);
                if (countdown <= 5) Msg.title(p, "<acc><bold>" + countdown, "<mut>" + leadingMode().display(), 22);
            }
        }
        if (countdown-- <= 0) startGame();
    }

    private void waitingSidebar(Player p) {
        List<String> l = new ArrayList<>();
        l.add("<dim>" + "─".repeat(18));
        l.add("<mut>Brett <txt>" + id);
        l.add("<mut>Spieler <txt>" + players.size() + "<dim>/" + maxPlayers());
        l.add(" ");
        Mode fixed = fixedMode();
        if (fixed != null) l.add("<mut>Modus " + fixed.display());
        else for (Mode m : Mode.values()) l.add(m.color + "● <txt>" + m.label + " <dim>" + votes(m));
        l.add("  ");
        l.add("<mut>Figur <txt>" + token(p).label);
        if (saved != null) l.add("<acc>Fortsetzung <txt>" + savedPresent() + "<dim>/" + savedHumans().size() + " da");
        if (privateCode != null) l.add("<pri>Privat <dim>| <txt>Code " + privateCode);
        int b = botCount();
        int rc = activeRules().size();
        if (rc > 0) l.add("<mut>Hausregeln <acc>" + rc);
        if (b > 0) l.add("<mut>Bots <ok>+" + b);
        else if (botsAllowed() && adminBots == null && players.size() > 1) l.add("<mut>Bots <dim>" + botVotes.size() + "/" + players.size() + " Stimmen");
        l.add(state == State.COUNTDOWN ? "<acc>Start in " + countdown + "s" : "<mut>Warte auf Spieler …");
        Sidebar.show(p, l);
    }

    private Mode leadingMode() {
        Mode fixed = fixedMode();
        if (fixed != null) return fixed;
        Mode best = null;
        int max = 0;
        List<Mode> tied = new ArrayList<>();
        for (Mode m : Mode.values()) {
            int v = votes(m);
            if (v > max) {
                max = v;
                tied.clear();
                tied.add(m);
            } else if (v == max && v > 0) tied.add(m);
        }
        if (!tied.isEmpty()) best = tied.get(0);
        return best == null ? Mode.KLASSISCH : best;
    }

    private Mode chooseMode() {
        Mode fixed = fixedMode();
        if (fixed != null) return fixed;
        int max = 0;
        List<Mode> tied = new ArrayList<>();
        for (Mode m : Mode.values()) {
            int v = votes(m);
            if (v > max) {
                max = v;
                tied.clear();
                tied.add(m);
            } else if (v == max && v > 0) tied.add(m);
        }
        if (tied.isEmpty()) return Mode.KLASSISCH;
        return tied.get(ThreadLocalRandom.current().nextInt(tied.size()));
    }

    public void startGame() {
        if (saved != null) {
            Game g = Game.restore(plugin, this, saved);
            discardSave();
            if (g != null) {
                state = State.INGAME;
                countdown = -1;
                game = g;
                // fehlende Spieler können später wieder einsteigen
                for (GamePlayer gp : g.players()) if (!gp.bot && !gp.account.bankrupt) players.add(gp.id);
                g.resume();
                g.refreshHotbars();
                return;
            }
            broadcast("<bad>Der Spielstand war beschädigt – neue Partie.");
        }
        List<Player> ps = online();
        if (ps.size() < startMin()) {
            state = State.WAITING;
            countdown = -1;
            return;
        }
        int bots = Math.min(maxPlayers() - ps.size(), botCount());
        Mode mode = chooseMode();
        if (mode == Mode.TEAMS && ps.size() + bots < 4) {
            broadcast("<mut>Für Teams braucht es mindestens 4 Spieler – es wird " + Mode.KLASSISCH.display() + " <mut>gespielt.");
            mode = Mode.KLASSISCH;
        }
        lastMode = mode;
        state = State.INGAME;
        countdown = -1;
        // Figuren: doppelte (z. B. durch Wechsel) auflösen
        Set<Token> used = new java.util.HashSet<>();
        List<GamePlayer> gps = new ArrayList<>();
        int slot = 0;
        for (Player p : ps) {
            Token t = token(p);
            if (t.unique() && !used.add(t)) t = Token.KOPF;
            gps.add(new GamePlayer(p.getUniqueId(), p.getName(), t, slot++));
            p.setLevel(0);
        }
        if (bots > 0) {
            gps.addAll(makeBots(bots, slot, used));
            broadcast("<mut>Mit dabei: <txt>" + bots + " Bot" + (bots == 1 ? "" : "s") + "<mut>.");
        }
        Set<Rule> rules = activeRules();
        game = new Game(plugin, this, mode, gps, new HashMap<>(teams), rules);
        if (!rules.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (Rule r : rules) sb.append(sb.isEmpty() ? "" : "<mut>, ").append("<txt>").append(r.label);
            broadcast("<mut>Hausregeln: " + sb);
        }
        for (Player p : ps) Msg.title(p, "<acc><bold>Monopoly", mode.display(), 50);
        game.start();
        game.refreshHotbars();
    }

    /** Vom Spiel nach dem Ende aufgerufen */
    void finished(Game g, Account winner, Map<Account, Long> worth) {
        state = State.ENDING;
        // Turnier-System: Platzierung des Kontos, gewonnene Minigames als Ziel
        if (de.crafterteam.monopoly.util.TurnierHook.active()) {
            de.crafterteam.monopoly.util.TurnierHook.Result report = de.crafterteam.monopoly.util.TurnierHook.result("monopoly");
            int last = g.accounts().size();
            for (Account a : g.accounts()) {
                for (GamePlayer gp : a.members) {
                    if (!gp.bot) report.add(gp.id, gp.name, a.place > 0 ? a.place : last, 0, gp.minigamesWon);
                }
            }
            report.send();
        }
        plugin.rewards().gameOver(this, g, winner, worth);
        Bukkit.getScheduler().runTaskLater(plugin, plugin.arenas()::updateLeaderboards, 60L);
        for (Player p : online()) de.crafterteam.monopoly.gui.Hotbar.spectator(p);
        org.bukkit.inventory.ItemStack chart = g.chartItem();
        if (chart != null)
            for (Player p : online()) {
                p.getInventory().setItem(0, chart.clone());
                p.getInventory().setHeldItemSlot(0);
            }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            boolean lobby = plugin.bungee().lobbyConfigured();
            for (Player p : new ArrayList<>(online())) {
                leave(p, false);
                if (!lobby || !plugin.bungee().toLobby(p)) plugin.arenas().afterRound(p);
            }
            for (Player p : new ArrayList<>(spectators())) {
                leave(p, false);
                if (!lobby || !plugin.bungee().toLobby(p)) plugin.arenas().afterRound(p);
            }
            reset();
        }, 20L * 12);
    }

    public void reset() {
        if (game != null) game.shutdown();
        game = null;
        players.clear();
        spectators.clear();
        votes.clear();
        tokens.clear();
        teams.clear();
        botVotes.clear();
        ruleVotes.clear();
        pauseVotes.clear();
        privateCode = null;
        host = null;
        solo = false;
        countdown = -1;
        view.resetGame();
        view.status(saved != null ? "<acc>Pausierte Partie\n<mut>wartet auf ihre Spieler" : "<ok>Wartet auf Spieler\n<mut>Brett " + id);
        view.diceText("<mut>Würfel");
        state = State.WAITING;
    }

    /** Admin: Partie abbrechen */
    public void stop() {
        if (game == null) return;
        broadcast("<bad>Die Partie wurde von einem Admin beendet.");
        game.shutdown();
        for (Player p : new ArrayList<>(online())) {
            leave(p, false);
            plugin.arenas().afterRound(p);
        }
        reset();
    }

    public void broadcast(String mm) {
        for (Player p : online()) if (mm.isEmpty()) p.sendMessage(Msg.mm(" ")); else Msg.send(p, mm);
        for (Player p : spectators()) if (!mm.isEmpty()) Msg.send(p, mm);
    }

    public Mode lastMode() {
        return lastMode;
    }
}
