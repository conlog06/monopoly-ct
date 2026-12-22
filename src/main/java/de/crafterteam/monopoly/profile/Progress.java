package de.crafterteam.monopoly.profile;

import de.crafterteam.monopoly.Monopoly;
import de.crafterteam.monopoly.board.ColorGroup;
import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Verarbeitet Spielereignisse: Zähler, Erfolge (mit Titeln) und Wochenaufgaben. */
public final class Progress {

    private final Monopoly plugin;
    private final Set<UUID> dirty = new HashSet<>();

    public Progress(Monopoly plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::flush, 1200L, 1200L);
    }

    public void flush() {
        for (UUID id : dirty) {
            Profile p = plugin.profiles().get(id, null);
            if (p.loaded) plugin.profiles().save(p);
        }
        dirty.clear();
    }

    /** Zählen Ereignisse in dieser Partie? (Bot-Runden nur, wenn bots.rewards an ist) */
    public boolean enabled(Game g) {
        if (plugin.getConfig().getBoolean("bots.rewards", false)) return true;
        for (GamePlayer gp : g.players()) if (gp.bot) return false;
        return true;
    }

    public void event(Game g, GamePlayer gp, Ev e, long amount) {
        if (gp == null || gp.bot || amount <= 0) return;
        gp.session.merge(e, amount, Long::sum);
        if (!enabled(g)) return;
        Profile pr = plugin.profiles().get(gp.id, gp.name);
        pr.counters.merge(e, amount, Long::sum);
        dirty.add(gp.id);
        quests(pr, e, amount, gp.player());
        check(g, gp, pr);
    }

    /** Zustandsabhängige Erfolge (Besitz, Vermögen) prüfen */
    public void check(Game g, GamePlayer gp) {
        if (gp == null || gp.bot || !enabled(g)) return;
        check(g, gp, plugin.profiles().get(gp.id, gp.name));
    }

    private void check(Game g, GamePlayer gp, Profile pr) {
        var acc = gp.account;
        long s;
        for (Achievement a : Achievement.values()) {
            if (pr.achievements.contains(a.name())) continue;
            boolean ok = switch (a) {
                case ERSTER_SIEG -> pr.count(Ev.WIN) >= 1;
                case MONOPOLIST -> pr.count(Ev.WIN) >= 10;
                case LEGENDE -> pr.count(Ev.WIN) >= 50;
                case SCHLOSSALLEE -> g.owner(37) == acc && g.owner(39) == acc;
                case HOTELKOENIG -> gp.session.getOrDefault(Ev.HOTEL, 0L) >= 3;
                case SKYLINE -> pr.count(Ev.SKYSCRAPER) >= 1;
                case BAHNMOGUL -> g.countOwned(acc, ColorGroup.RAILROAD) >= 4;
                case MIETHAI -> gp.session.getOrDefault(Ev.RENT_EARNED, 0L) >= 2000;
                case KROESUS -> !acc.bankrupt && g.worth(acc) >= 6000;
                case AUKTIONSHAI -> pr.count(Ev.AUCTION_WIN) >= 10;
                case DEALMAKER -> pr.count(Ev.TRADE) >= 10;
                case KNASTBRUDER -> gp.session.getOrDefault(Ev.JAIL, 0L) >= 3;
                case PLEITEGEIER -> pr.count(Ev.BANKRUPT) >= 5;
                case GLUECKSPILZ -> pr.count(Ev.DOUBLE) >= 25;
                case WELTENBUMMLER -> pr.count(Ev.PASS_GO) >= 100;
                case CHAMPION -> pr.count(Ev.MINIGAME_WIN) >= 10;
                case STAMMGAST -> pr.count(Ev.GAME) >= 25;
            };
            if (ok) unlock(g, gp, pr, a);
        }
    }

    private void unlock(Game g, GamePlayer gp, Profile pr, Achievement a) {
        pr.achievements.add(a.name());
        dirty.add(gp.id);
        plugin.coins().add(gp.id, a.coins, "Monopoly Erfolg " + a.title);
        Player p = gp.player();
        if (p != null) {
            Msg.title(p, "<acc><bold>Erfolg!", "<txt>" + a.title + " <ok>+" + a.coins + " Coins", 60);
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.2f);
            Msg.send(p, "<mut>Neuer Titel freigeschaltet: <acc>" + a.title + " <dim>(/mono profil)");
        }
        g.broadcast(gp.display() + " <mut>hat den Erfolg <acc>" + a.title + " <mut>erreicht!");
    }

    private void quests(Profile pr, Ev e, long amount, Player p) {
        int week = Quest.week();
        if (pr.questWeek != week) {
            pr.questWeek = week;
            pr.quests.clear();
            pr.questsDone.clear();
        }
        for (Quest q : Quest.current()) {
            if (q.ev != e || pr.questsDone.contains(q.name())) continue;
            long v = pr.quests.merge(q.name(), amount, Long::sum);
            if (v >= q.target) {
                pr.questsDone.add(q.name());
                plugin.coins().add(pr.id, q.coins, "Monopoly Wochenaufgabe");
                if (p != null) {
                    Msg.title(p, "<ok><bold>Aufgabe geschafft!", "<txt>" + q.describe() + " <acc>+" + q.coins + " Coins", 60);
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
                }
            }
        }
    }

    /** Fortschritt einer Aufgabe in dieser Woche */
    public long quest(Profile pr, Quest q) {
        if (pr.questWeek != Quest.week()) return 0;
        return Math.min(q.target, pr.quests.getOrDefault(q.name(), 0L));
    }

    public boolean questDone(Profile pr, Quest q) {
        return pr.questWeek == Quest.week() && pr.questsDone.contains(q.name());
    }

    /** Titel hinter dem Namen (Chat/Tab) – leer, wenn keiner gewählt */
    public Component title(Player p) {
        Profile pr = plugin.profiles().get(p);
        Achievement a = Achievement.parse(pr.title);
        if (a == null || !pr.achievements.contains(a.name())) return Component.empty();
        return Msg.mm(" <dark_gray>«<gold>" + Msg.esc(a.title) + "<dark_gray>»");
    }
}
