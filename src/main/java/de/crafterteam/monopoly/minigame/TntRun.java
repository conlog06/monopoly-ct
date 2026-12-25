package de.crafterteam.monopoly.minigame;

import de.crafterteam.monopoly.game.Game;
import de.crafterteam.monopoly.game.GamePlayer;
import de.crafterteam.monopoly.util.Msg;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** TNT-Run über dem Brett: der Boden verschwindet unter den Füßen – wer zuletzt oben ist, gewinnt. */
final class TntRun extends Minigame {

    private static final Material[] LAYERS = {Material.RED_CONCRETE, Material.ORANGE_CONCRETE};
    private final List<GamePlayer> out = new ArrayList<>();
    private final Set<Block> placed = new HashSet<>();
    private final Set<Block> doomed = new HashSet<>();
    private int y;

    TntRun(Game game, List<GamePlayer> players, Consumer<List<GamePlayer>> onEnd) {
        super(game, players, onEnd);
    }

    @Override
    public String name() {
        return "TNT-Run";
    }

    @Override
    public String description() {
        return "Lauf! Der Boden verschwindet unter deinen Füßen";
    }

    @Override
    public void begin() {
        World w = game.view().world();
        double[] c = game.view().layout().center();
        int[] b = game.view().layout().bounds();
        int r = Math.max(6, Math.min(11, (b[2] - b[0]) / 10));
        y = game.view().floorY() + 18;
        int cx = (int) Math.floor(c[0]), cz = (int) Math.floor(c[1]);
        // zwei Ebenen mit Abstand
        for (int layer = 0; layer < 2; layer++) {
            int ly = y - layer * 5;
            for (int x = -r; x <= r; x++)
                for (int z = -r; z <= r; z++) {
                    if (x * x + z * z > r * r) continue;
                    Block bl = w.getBlockAt(cx + x, ly, cz + z);
                    if (!bl.getType().isAir()) continue;
                    bl.setType(LAYERS[layer], false);
                    placed.add(bl);
                }
        }
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i).player();
            if (p == null) continue;
            double a = Math.PI * 2 * i / players.size();
            Location l = new Location(w, cx + 0.5 + Math.cos(a) * r * 0.5, y + 1, cz + 0.5 + Math.sin(a) * r * 0.5);
            p.setFlying(false);
            p.setAllowFlight(false);
            p.teleport(l);
            p.getInventory().clear();
        }
        super.begin();
    }

    @Override
    protected void start() {
        all(p -> Msg.title(p, "<ok><bold>LAUF!", "<mut>Nicht stehen bleiben", 20));
        // auch wer stillsteht, verliert den Boden
        every(() -> all(p -> crumble(p.getLocation())), 5L);
        later(this::end, 20L * 75);
    }

    @Override
    public void onMove(Player p, Location to) {
        GamePlayer gp = gp(p);
        if (!running || gp == null || out.contains(gp)) return;
        if (to.getY() < y - 8) {
            out.add(gp);
            p.setAllowFlight(true);
            p.teleport(game.view().spawn());
            p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 1.4f);
            game.broadcast(gp.display() + " <bad>ist durchgefallen!");
            int left = 0;
            for (GamePlayer o : players) if (!out.contains(o) && o.online()) left++;
            if (left <= 1) end();
            return;
        }
        crumble(to);
    }

    /** Block unter den Füßen nach kurzer Zeit entfernen */
    private void crumble(Location l) {
        Block under = l.clone().subtract(0, 0.2, 0).getBlock();
        if (!placed.contains(under) || !doomed.add(under)) return;
        later(() -> {
            if (!placed.contains(under)) return;
            under.getWorld().spawnParticle(Particle.SMOKE, under.getLocation().add(0.5, 1, 0.5), 3, 0.2, 0.1, 0.2, 0);
            under.setType(Material.AIR, false);
            placed.remove(under);
        }, 7L);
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
        doomed.clear();
        all(p -> p.setAllowFlight(true));
    }
}
