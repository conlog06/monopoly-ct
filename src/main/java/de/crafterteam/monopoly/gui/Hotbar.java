package de.crafterteam.monopoly.gui;

import de.crafterteam.monopoly.game.Arena;
import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.game.Mode;
import de.crafterteam.monopoly.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.PlayerInventory;

/** Hotbar-Items im Wartebereich und im Spiel. Erkannt werden sie am Tag (siehe Items.tag). */
public final class Hotbar {

    private Hotbar() {
    }

    public static void waiting(Player p, Arena a) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        Mode fixed = a.fixedMode();
        if (a.hasSave()) {
            inv.setItem(0, Items.glow(Items.make(Material.CLOCK, "resume", "<ok><bold>Partie fortsetzen", "<mut>Startet, wenn mindestens die Hälfte da ist",
                    "<dim>Fehlende Spieler werden automatisch gespielt"), true));
            inv.setItem(8, Items.make(Material.RED_BED, "leave", "<bad><bold>Zur Lobby"));
            return;
        }
        if (a.isHost(p)) inv.setItem(7, Items.glow(Items.make(Material.LIME_CONCRETE, "hoststart", "<ok><bold>Runde starten", "<mut>Private Runde: Start in 10 Sekunden"), true));
        if (fixed == null) inv.setItem(0, Items.make(Material.NETHER_STAR, "vote", "<acc><bold>Modus wählen", "<mut>Klassisch, Speed, Teams oder Chaos"));
        else inv.setItem(0, Items.make(fixed.icon, null, "<mut>Modus: " + fixed.display()));
        inv.setItem(1, Items.make(Material.ARMOR_STAND, "token", "<pri><bold>Spielfigur wählen", "<mut>Deine Figur auf dem Brett"));
        if (fixed == null || fixed == Mode.TEAMS)
            inv.setItem(2, Items.make(Material.WHITE_BANNER, "team", "<info><bold>Team wählen", "<mut>Nur im Modus Teams"));
        if (a.botsAllowed() && a.adminBots() == null) {
            if (a.playerCount() <= 1)
                inv.setItem(3, Items.make(Material.COMMAND_BLOCK, "solo", "<ok><bold>Solo gegen Bots", "<mut>Sofort gegen Computergegner spielen"));
            else {
                boolean mine = a.botVote(p);
                inv.setItem(3, Items.glow(Items.make(mine ? Material.LIME_DYE : Material.COMMAND_BLOCK, "botvote",
                        "<acc><bold>Bots auffüllen? <dim>(" + a.botVotes() + "/" + a.playerCount() + ")",
                        mine ? "<ok>✔ Du bist dafür – Klick zum Zurücknehmen" : "<mut>Klick: für Bots stimmen", "<dim>Mehrheit → freie Plätze werden mit Bots gefüllt"), mine));
            }
        } else if (a.adminBots() != null && a.adminBots() > 0)
            inv.setItem(3, Items.make(Material.COMMAND_BLOCK, null, "<ok>Bots aktiv", "<mut>Ein Admin hat Bots für dieses Brett eingeschaltet"));
        inv.setItem(4, Items.make(Material.BOOK, "rules", "<txt><bold>Spielregeln"));
        inv.setItem(5, Items.make(Material.KNOWLEDGE_BOOK, "houserules", "<pri><bold>Hausregeln", "<mut>Abstimmen: Frei-Parken-Topf, keine Auktionen …"));
        inv.setItem(6, Items.make(Material.PLAYER_HEAD, "profile", "<acc><bold>Profil", "<mut>Erfolge, Titel, Aufgaben, Shop"));
        inv.setItem(8, Items.make(Material.RED_BED, "leave", "<bad><bold>Zur Lobby"));
        inv.setHeldItemSlot(0);
    }

    public static void spectator(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setItem(2, Items.make(Material.GOLD_NUGGET, "bet", "<acc><bold>Wetten", "<mut>Coins auf den Sieger setzen"));
        inv.setItem(6, Items.make(Material.ENDER_EYE, "follow", "<info><bold>Kamera", "<mut>Dem Spieler am Zug folgen", "<dim>Schleichen beendet"));
        inv.setItem(4, Items.make(Material.FILLED_MAP, "board", "<acc><bold>Brett-Übersicht"));
        inv.setItem(8, Items.make(Material.RED_BED, "leave", "<bad><bold>Zur Lobby"));
    }

    public static void game(Player p, Game g) {
        GamePlayer gp = g.player(p.getUniqueId());
        if (gp == null || gp.account.bankrupt) {
            spectator(p);
            return;
        }
        PlayerInventory inv = p.getInventory();
        int held = inv.getHeldItemSlot();
        inv.clear();
        boolean turn = g.isTurn(p);
        boolean canRoll = turn && g.phase() == Game.Phase.ROLL;
        boolean canEnd = turn && g.phase() == Game.Phase.END;
        inv.setItem(0, canRoll ? Items.glow(Items.make(Material.LIME_DYE, "roll", "<ok><bold>Würfeln", "<mut>Rechtsklick"), true)
                : Items.make(Material.GRAY_DYE, "roll", "<dim>Würfeln", "<dim>Gerade nicht möglich"));
        inv.setItem(1, Items.make(Material.CHEST, "manage", "<acc><bold>Mein Besitz", "<mut>Bauen, verkaufen, Hypotheken"));
        inv.setItem(2, Items.make(Material.EMERALD, "trade", "<pri><bold>Handeln", "<mut>Straßen & Geld tauschen"));
        if (g.hasPending(p))
            inv.setItem(3, Items.glow(Items.make(Material.WRITABLE_BOOK, "decide", "<acc><bold>Entscheidung", "<mut>Menü wieder öffnen"), true));
        inv.setItem(4, Items.make(Material.FILLED_MAP, "board", "<acc><bold>Brett-Übersicht"));
        inv.setItem(5, Items.make(Material.PLAYER_HEAD, "profile", "<acc><bold>Profil", "<mut>Erfolge, Titel, Aufgaben"));
        inv.setItem(6, Items.make(Material.ENDER_PEARL, "tp", "<info><bold>Zu meiner Figur"));
        inv.setItem(7, canEnd ? Items.glow(Items.make(Material.LIME_CONCRETE, "end", "<ok><bold>Zug beenden"), true)
                : Items.make(Material.GRAY_CONCRETE, "end", "<dim>Zug beenden"));
        inv.setItem(8, Items.make(Material.RED_BED, "leave", "<bad><bold>Aufgeben & verlassen"));
        if (canRoll) inv.setHeldItemSlot(0);
        else if (canEnd) inv.setHeldItemSlot(7);
        else inv.setHeldItemSlot(held);
    }
}
