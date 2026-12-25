package de.crafterteam.monopoly;

import de.crafterteam.monopoly.bridge.BungeeBridge;
import de.crafterteam.monopoly.bridge.Coins;
import de.crafterteam.monopoly.bridge.LobbyBridge;
import de.crafterteam.monopoly.bridge.NetworkDb;
import de.crafterteam.monopoly.command.MonopolyCommand;
import de.crafterteam.monopoly.game.ArenaManager;
import de.crafterteam.monopoly.game.GameListener;
import de.crafterteam.monopoly.profile.Profiles;
import de.crafterteam.monopoly.profile.Progress;
import de.crafterteam.monopoly.rank.Ranks;
import de.crafterteam.monopoly.rank.TabList;
import de.crafterteam.monopoly.stats.Rewards;
import de.crafterteam.monopoly.stats.Stats;
import de.crafterteam.monopoly.util.Items;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/** Monopoly für das CrafterTeam-Netzwerk. */
public final class Monopoly extends JavaPlugin {

    private NetworkDb db;
    private BungeeBridge bungee;
    private LobbyBridge lobby;
    private Coins coins;
    private Stats stats;
    private Rewards rewards;
    private ArenaManager arenas;
    private Ranks ranks;
    private TabList tab;
    private Profiles profiles;
    private Progress progress;
    private de.crafterteam.monopoly.stats.Ranked ranked;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        // gemeinsamer Server: MySQL-Zugangsdaten aus der Turnier-Config übernehmen (stehen dann nur an einer Stelle)
        if (de.crafterteam.monopoly.util.TurnierHook.mysql(getConfig(), "mysql")) getConfig().set("mysql.enabled", true);
        Items.init(this);
        Msg.symbol(getConfig().getString("money.symbol", "M"));
        db = new NetworkDb(this);
        bungee = new BungeeBridge(this);
        lobby = new LobbyBridge(this);
        coins = new Coins(this);
        stats = new Stats(this);
        rewards = new Rewards(this);
        arenas = new ArenaManager(this);
        ranks = new Ranks(this);
        tab = new TabList(this);
        profiles = new Profiles(this);
        progress = new Progress(this);
        ranked = new de.crafterteam.monopoly.stats.Ranked(this);

        db.start();
        bungee.start();
        stats.start();
        arenas.start();
        ranks.start();
        tab.start();
        profiles.start();
        progress.start();
        ranked.start();

        getServer().getPluginManager().registerEvents(new GameListener(this), this);
        getServer().getPluginManager().registerEvents(tab, this);
        MonopolyCommand cmd = new MonopolyCommand(this);
        PluginCommand pc = getCommand("monopoly");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }
        // LobbySystem erst nach dessen Start ansprechen
        getServer().getScheduler().runTaskLater(this, lobby::init, 40L);
        // Spieler, die bei /reload schon online sind
        getServer().getScheduler().runTaskLater(this, () -> getServer().getOnlinePlayers().forEach(p -> {
            profiles.load(p);
            arenas.onJoin(p);
        }), 20L);
        getLogger().info("Monopoly " + getPluginMeta().getVersion() + " aktiv.");
    }

    @Override
    public void onDisable() {
        if (arenas != null) arenas.shutdown();
        if (progress != null) progress.flush();
        if (profiles != null) profiles.saveAll();
        if (stats != null) stats.flush();
        if (db != null) db.stop();
    }

    public void reload() {
        reloadConfig();
        Msg.symbol(getConfig().getString("money.symbol", "M"));
    }

    public de.crafterteam.monopoly.stats.Ranked ranked() {
        return ranked;
    }

    public NetworkDb db() {
        return db;
    }

    public BungeeBridge bungee() {
        return bungee;
    }

    public LobbyBridge lobby() {
        return lobby;
    }

    public Coins coins() {
        return coins;
    }

    public Stats stats() {
        return stats;
    }

    public Rewards rewards() {
        return rewards;
    }

    public Ranks ranks() {
        return ranks;
    }

    public Profiles profiles() {
        return profiles;
    }

    public Progress progress() {
        return progress;
    }

    public TabList tab() {
        return tab;
    }

    public ArenaManager arenas() {
        return arenas;
    }
}
