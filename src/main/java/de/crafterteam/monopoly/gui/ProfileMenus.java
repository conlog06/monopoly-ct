package de.crafterteam.monopoly.gui;

import de.crafterteam.monopoly.Monopoly;
import de.crafterteam.monopoly.game.Token;
import de.crafterteam.monopoly.profile.Achievement;
import de.crafterteam.monopoly.profile.Cosmetic;
import de.crafterteam.monopoly.profile.Profile;
import de.crafterteam.monopoly.profile.Quest;
import de.crafterteam.monopoly.util.Gui;
import de.crafterteam.monopoly.util.Items;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

/** Profil: Erfolge, Titel, Wochenaufgaben, Coin-Shop, Einstellungen. */
public final class ProfileMenus {

    private ProfileMenus() {
    }

    private static Monopoly plugin() {
        return Monopoly.getPlugin(Monopoly.class);
    }

    private static void click(Player p) {
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
    }

    public static void profile(Player p) {
        Monopoly pl = plugin();
        Profile pr = pl.profiles().get(p);
        Gui g = new Gui("profile", 3, "<acc><bold>Mein Monopoly-Profil");
        g.fill();
        Achievement title = Achievement.parse(pr.title);
        g.set(4, Items.head(p, null, "<txt><bold>" + Msg.esc(p.getName()), List.of(
                "<mut>Titel: " + (title != null ? "<acc>" + title.title : "<dim>keiner"),
                "<mut>Erfolge: <txt>" + pr.achievements.size() + "<dim>/" + Achievement.values().length,
                "<mut>Partien: <txt>" + pr.count(de.crafterteam.monopoly.profile.Ev.GAME) + " <dim>| <mut>Siege: <txt>" + pr.count(de.crafterteam.monopoly.profile.Ev.WIN))), null);
        g.set(10, Items.make(Material.GOLDEN_APPLE, null, "<acc><bold>Erfolge", "<mut>" + pr.achievements.size() + " von " + Achievement.values().length + " freigeschaltet"), q -> {
            click(q);
            achievements(q);
        });
        g.set(11, Items.make(Material.NAME_TAG, null, "<acc><bold>Titel wählen", "<mut>Erscheint im Chat und in der Tab-Liste"), q -> {
            click(q);
            titles(q);
        });
        g.set(13, Items.make(Material.WRITABLE_BOOK, null, "<ok><bold>Wochenaufgaben", "<mut>3 Aufgaben pro Woche – Coins als Belohnung"), q -> {
            click(q);
            quests(q);
        });
        g.set(15, Items.make(Material.EMERALD, null, "<pri><bold>Coin-Shop", "<mut>Figuren, Würfel, Sieges-Effekte"), q -> {
            click(q);
            shop(q, 0);
        });
        g.set(16, Items.glow(Items.make(pr.camera ? Material.ENDER_EYE : Material.ENDER_PEARL, null,
                "<info><bold>Kamera folgt Figur: " + (pr.camera ? "<ok>an" : "<bad>aus"),
                "<mut>Beim eigenen Zug fliegt die Kamera mit deiner Figur", "<dim>Klick zum Umschalten"), pr.camera), q -> {
            pr.camera = !pr.camera;
            pl.profiles().save(pr);
            click(q);
            profile(q);
        });
        g.set(22, Items.make(Material.BOOK, null, "<txt>Statistiken", "<dim>/mono stats"), q -> {
            q.closeInventory();
            q.performCommand("monopoly stats");
        });
        g.open(p);
    }

    public static void achievements(Player p) {
        Profile pr = plugin().profiles().get(p);
        Gui g = new Gui("achievements", 3, "<acc><bold>Erfolge");
        g.fill();
        int slot = 0;
        for (Achievement a : Achievement.values()) {
            boolean has = pr.achievements.contains(a.name());
            ItemStack it = Items.make(has ? a.icon : Material.GRAY_DYE, null, (has ? "<acc><bold>" : "<dim>") + a.title,
                    "<mut>" + a.description, "<mut>Belohnung: <acc>" + a.coins + " Coins <dim>+ Titel", has ? "<ok>✔ Freigeschaltet" : "<dim>Noch nicht erreicht");
            g.set(slot++, Items.glow(it, has), null);
        }
        g.set(26, Items.make(Material.ARROW, null, "<mut>Zurück"), ProfileMenus::profile);
        g.open(p);
    }

    public static void titles(Player p) {
        Monopoly pl = plugin();
        Profile pr = pl.profiles().get(p);
        Gui g = new Gui("titles", 3, "<acc><bold>Titel wählen");
        g.fill();
        int slot = 0;
        for (Achievement a : Achievement.values()) {
            if (!pr.achievements.contains(a.name())) continue;
            boolean sel = a.name().equals(pr.title);
            g.set(slot++, Items.glow(Items.make(Material.NAME_TAG, null, "<acc>" + a.title, sel ? "<ok>✔ Aktiv" : "<dim>Klick zum Auswählen"), sel), q -> {
                pr.title = a.name();
                pl.profiles().save(pr);
                pl.tab().update(q);
                click(q);
                titles(q);
            });
        }
        if (slot == 0) g.set(13, Items.make(Material.BARRIER, null, "<mut>Noch keine Titel", "<dim>Schalte Erfolge frei!"), null);
        g.set(22, Items.make(Material.BUCKET, null, "<mut>Kein Titel"), q -> {
            pr.title = null;
            pl.profiles().save(pr);
            pl.tab().update(q);
            click(q);
            titles(q);
        });
        g.set(18, Items.make(Material.ARROW, null, "<mut>Zurück"), ProfileMenus::profile);
        g.open(p);
    }

    public static void quests(Player p) {
        Monopoly pl = plugin();
        Profile pr = pl.profiles().get(p);
        Gui g = new Gui("quests", 3, "<ok><bold>Wochenaufgaben");
        g.fill();
        int[] slots = {11, 13, 15};
        List<Quest> qs = Quest.current();
        for (int i = 0; i < qs.size(); i++) {
            Quest q = qs.get(i);
            long v = pl.progress().quest(pr, q);
            boolean done = pl.progress().questDone(pr, q);
            g.set(slots[i], Items.glow(Items.make(done ? Material.LIME_DYE : q.icon, null, (done ? "<ok>✔ " : "<txt>") + q.describe(),
                    Msg.progress(v / (double) q.target, 20, done ? Msg.OK : Msg.ACCENT) + " <txt>" + v + "<dim>/" + q.target,
                    "<mut>Belohnung: <acc>" + q.coins + " Coins"), done), null);
        }
        LocalDate next = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        long days = ChronoUnit.DAYS.between(LocalDate.now(), next);
        g.set(22, Items.make(Material.CLOCK, null, "<mut>Neue Aufgaben in <txt>" + days + " Tag" + (days == 1 ? "" : "en"), "<dim>Jeden Montag"), null);
        g.set(18, Items.make(Material.ARROW, null, "<mut>Zurück"), ProfileMenus::profile);
        g.open(p);
    }

    /** tab 0 = Figuren, 1 = Würfel, 2 = Sieges-Effekte, 3 = Häuser, 4 = Spuren */
    public static void shop(Player p, int tab) {
        Monopoly pl = plugin();
        Profile pr = pl.profiles().get(p);
        Gui g = new Gui("shop", 5, "<pri><bold>Coin-Shop");
        g.fill();
        g.set(0, Items.glow(Items.make(Material.ARMOR_STAND, null, "<txt><bold>Figuren"), tab == 0), q -> shop(q, 0));
        g.set(2, Items.glow(Items.make(Material.WHITE_CONCRETE, null, "<txt><bold>Würfel"), tab == 1), q -> shop(q, 1));
        g.set(4, Items.glow(Items.make(Material.FIREWORK_ROCKET, null, "<txt><bold>Sieges-Effekte"), tab == 2), q -> shop(q, 2));
        g.set(6, Items.glow(Items.make(Material.BRICKS, null, "<txt><bold>Häuser-Skins", "<dim>So sehen deine Häuser & Hotels aus"), tab == 3), q -> shop(q, 3));
        g.set(8, Items.glow(Items.make(Material.BLAZE_POWDER, null, "<txt><bold>Lauf-Spuren", "<dim>Partikel, wenn deine Figur läuft"), tab == 4), q -> shop(q, 4));
        int slot = 19;
        if (tab == 0) {
            for (Token t : Token.values()) {
                if (t.price <= 0) continue;
                boolean has = pr.owned.contains("token:" + t.name());
                g.set(slot++, Items.glow(Items.make(t.item, null, "<txt><bold>" + t.label, has ? "<ok>✔ Gekauft" : "<acc>" + t.price + " Coins",
                        has ? "<dim>Im Wartebereich unter „Spielfigur“ wählbar" : "<dim>Klick zum Kaufen"), has), q -> {
                    if (!has) buy(q, "token:" + t.name(), t.label, t.price, () -> shop(q, 0));
                });
            }
        } else {
            Cosmetic.Kind kind = switch (tab) {
                case 1 -> Cosmetic.Kind.DICE;
                case 3 -> Cosmetic.Kind.HOUSE;
                case 4 -> Cosmetic.Kind.TRAIL;
                default -> Cosmetic.Kind.EFFECT;
            };
            String selected = switch (kind) {
                case DICE -> pr.dice;
                case HOUSE -> pr.house;
                case TRAIL -> pr.trail;
                default -> pr.effect;
            };
            for (Cosmetic c : Cosmetic.values()) {
                if (c.kind != kind) continue;
                boolean has = c.price == 0 || pr.owned.contains("cos:" + c.name());
                boolean sel = c.name().equals(selected);
                List<String> lore = new ArrayList<>();
                lore.add(sel ? "<ok>✔ Aktiv" : has ? "<dim>Klick zum Auswählen" : "<acc>" + c.price + " Coins <dim>– Klick zum Kaufen");
                g.set(slot++, Items.glow(Items.make(c.icon, null, "<txt><bold>" + c.label, lore), sel), q -> {
                    if (has) {
                        select(pr, c);
                        pl.profiles().save(pr);
                        click(q);
                        shop(q, tab);
                    } else buy(q, "cos:" + c.name(), c.label, c.price, () -> {
                        select(pr, c);
                        pl.profiles().save(pr);
                        shop(q, tab);
                    });
                });
            }
        }
        g.set(36, Items.make(Material.ARROW, null, "<mut>Zurück"), ProfileMenus::profile);
        pl.coins().balance(p, bal -> {
            g.set(40, Items.make(Material.SUNFLOWER, null, "<acc>Deine Coins: <txt>" + (bal < 0 ? "?" : bal)), null);
            g.open(p);
        });
    }

    private static void select(Profile pr, Cosmetic c) {
        switch (c.kind) {
            case DICE -> pr.dice = c.name();
            case HOUSE -> pr.house = c.name();
            case TRAIL -> pr.trail = c.name();
            default -> pr.effect = c.name();
        }
    }

    private static void buy(Player p, String key, String label, int price, Runnable after) {
        Monopoly pl = plugin();
        Profile pr = pl.profiles().get(p);
        if (pr.owned.contains(key)) return;
        pl.coins().spend(p.getUniqueId(), price, "Monopoly-Shop " + label, ok -> {
            if (!ok) {
                Msg.send(p, "<bad>Nicht genug Coins für " + label + " <dim>(" + price + ")");
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return;
            }
            pr.owned.add(key);
            pl.profiles().save(pr);
            Msg.send(p, "<ok>Gekauft: <txt>" + label + " <dim>(-" + price + " Coins)");
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.5f);
            after.run();
        });
    }
}
