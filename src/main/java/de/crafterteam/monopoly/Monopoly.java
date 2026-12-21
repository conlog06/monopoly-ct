package de.crafterteam.monopoly;

import de.crafterteam.monopoly.bridge.BungeeBridge;
import de.crafterteam.monopoly.bridge.Coins;
import de.crafterteam.monopoly.bridge.LobbyBridge;
import de.crafterteam.monopoly.bridge.NetworkDb;
import de.crafterteam.monopoly.command.MonopolyCommand;
import de.crafterteam.monopoly.game.ArenaManager;
import de.crafterteam.monopoly.game.GameListener;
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

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Items.init(this);
        Msg.symbol(getConfig().getString("money.symbol", "M"));
        db = new NetworkDb(this);
        bungee = new BungeeBridge(this);
        lobby = new LobbyBridge(this);
        coins = new Coins(this);
        stats = new Stats(this);
        rewards = new Rewards(this);
        arenas = new ArenaManager(this);

        db.start();
        bungee.start();
        stats.start();
        arenas.start();

        getServer().getPluginManager().registerEvents(new GameListener(this), this);
        MonopolyCommand cmd = new MonopolyCommand(this);
        PluginCommand pc = getCommand("monopoly");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }
        // LobbySystem erst nach dessen Start ansprechen
        getServer().getScheduler().runTaskLater(this, lobby::init, 40L);
        // Spieler, die bei /reload schon online sind
        getServer().getScheduler().runTaskLater(this, () -> getServer().getOnlinePlayers().forEach(arenas::onJoin), 20L);
        getLogger().info("Monopoly " + getPluginMeta().getVersion() + " aktiv.");
    }

    @Override
    public void onDisable() {
        if (arenas != null) arenas.shutdown();
        if (stats != null) stats.flush();
        if (db != null) db.stop();
    }

    public void reload() {
        reloadConfig();
        Msg.symbol(getConfig().getString("money.symbol", "M"));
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

    public ArenaManager arenas() {
        return arenas;
    }
}
