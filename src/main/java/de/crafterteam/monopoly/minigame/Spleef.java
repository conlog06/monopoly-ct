package de.crafterteam.monopoly.minigame;

import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Items;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Spleef über dem Brett: Schnee unter den anderen wegschaufeln – wer zuletzt steht, gewinnt. */
final class Spleef extends Minigame {

    private final List<GamePlayer> out = new ArrayList<>();
    private final Set<Block> placed = new HashSet<>();
    private int y;

    Spleef(Game game, List<GamePlayer> players, Consumer<List<GamePlayer>> onEnd) {
        super(game, players, onEnd);
    }

    @Override
    public String name() {
        return "Spleef";
    }

    @Override
    public String description() {
        return "Schaufel den Schnee unter den anderen weg";
    }

    @Override
    public void begin() {
        World w = game.view().world();
        double[] c = game.view().layout().center();
        int[] b = game.view().layout().bounds();
        int r = Math.max(6, Math.min(12, (b[2] - b[0]) / 10));
        y = game.view().floorY() + 18;
        int cx = (int) Math.floor(c[0]), cz = (int) Math.floor(c[1]);
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) {
                if (x * x + z * z > r * r) continue;
                Block bl = w.getBlockAt(cx + x, y, cz + z);
                if (!bl.getType().isAir()) continue;
                bl.setType(Material.SNOW_BLOCK, false);
                placed.add(bl);
            }
        List<GamePlayer> ps = players;
        for (int i = 0; i < ps.size(); i++) {
            Player p = ps.get(i).player();
            if (p == null) continue;
            double a = Math.PI * 2 * i / ps.size();
            Location l = new Location(w, cx + 0.5 + Math.cos(a) * r * 0.6, y + 1, cz + 0.5 + Math.sin(a) * r * 0.6);
            l.setYaw((float) Math.toDegrees(Math.atan2(Math.cos(a), -Math.sin(a))) + 180f);
            p.setFlying(false);
            p.setAllowFlight(false);
            p.teleport(l);
            p.getInventory().clear();
        }
        super.begin();
    }

    @Override
    protected void start() {
        ItemStack shovel = Items.make(Material.DIAMOND_SHOVEL, "spleef", "<info><bold>Spleef-Schaufel");
        shovel.addUnsafeEnchantment(Enchantment.EFFICIENCY, 5);
        all(p -> {
            p.setGameMode(GameMode.SURVIVAL);
            p.getInventory().setItem(0, shovel);
            p.getInventory().setHeldItemSlot(0);
            Msg.title(p, "<ok><bold>LOS!", "<mut>Schaufeln!", 20);
        });
        later(this::end, 20L * 60);
    }

    @Override
    public boolean allowBreak(Player p, Block b) {
        if (!running || gp(p) == null || !placed.contains(b)) return false;
        GamePlayer gp = gp(p);
        return !out.contains(gp);
    }

    @Override
    public void onMove(Player p, Location to) {
        GamePlayer gp = gp(p);
        if (!running || gp == null || out.contains(gp) || to.getY() > y - 3) return;
        out.add(gp);
        p.setGameMode(GameMode.ADVENTURE);
        p.getInventory().clear();
        p.teleport(game.view().spawn());
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 1f, 1f);
        game.broadcast(gp.display() + " <bad>ist runtergefallen!");
        int left = 0;
        for (GamePlayer o : players) if (!out.contains(o) && o.online()) left++;
        if (left <= 1) end();
    }

    private void end() {
        List<GamePlayer> r = new ArrayList<>();
        for (GamePlayer o : players) if (!out.contains(o) && o.online()) r.add(o);
        for (int i = out.size() - 1; i >= 0; i--) r.add(out.get(i));
        finish(r);
    }

    @Override
    protected void cleanup() {
        for (Block b : placed) b.setType(Material.AIR, false);
        placed.clear();
        all(p -> {
            p.setGameMode(GameMode.ADVENTURE);
            p.setAllowFlight(true);
        });
    }
}
