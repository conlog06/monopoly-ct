package de.crafterteam.monopoly.game;

import de.crafterteam.monopoly.Monopoly;
import de.crafterteam.monopoly.gui.Menus;
import de.crafterteam.monopoly.minigame.Minigame;
import de.crafterteam.monopoly.util.Gui;
import de.crafterteam.monopoly.util.Items;
import de.crafterteam.monopoly.util.Msg;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Hotbar-Items, Menüs, Schutz der Bretter, Chat für Minigames, Join/Quit. */
public final class GameListener implements Listener {

    private final Monopoly plugin;
    private final Map<UUID, Long> leaveConfirm = new HashMap<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();

    public GameListener(Monopoly plugin) {
        this.plugin = plugin;
    }

    private boolean monoWorld(Player p) {
        return plugin.arenas().isGameWorld(p.getWorld());
    }

    /** Command-Blöcke in den Spielwelten bleiben stumm (Maps mit eigener Technik) */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onBlockCommand(org.bukkit.event.server.ServerCommandEvent e) {
        if (e.getSender() instanceof org.bukkit.command.BlockCommandSender b && plugin.arenas().isGameWorld(b.getBlock().getWorld()))
            e.setCancelled(true);
    }

    private boolean admin(Player p) {
        return p.getGameMode() == GameMode.CREATIVE && p.hasPermission("monopoly.admin") && plugin.arenas().arena(p) == null;
    }

    // ── Join / Quit ──────────────────────────────────────────────

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        boolean shared = de.crafterteam.monopoly.util.TurnierHook.shared();
        if (!shared) e.joinMessage(null);
        plugin.db().onJoin(p);
        plugin.profiles().load(p);
        if (!shared) sendPack(plugin, p);   // gemeinsamer Server: Pack erst beim Beitritt
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            plugin.arenas().onJoin(p);
            plugin.tab().update(p);
        }, 2L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) plugin.ranked().claim(p);
        }, 60L);
    }

    /** Netzwerk-Pack (gleiche ID wie das LobbySystem → ersetzt statt doppelt) */
    public static void sendPack(Monopoly plugin, Player p) {
        // gemeinsamer Server: das Turnier-Plugin liefert ein Paket für alle Spielmodi aus (auch die Monopoly-Würfel)
        if (de.crafterteam.monopoly.util.TurnierHook.sharedPack()) return;
        String url = plugin.getConfig().getString("resource-pack.url", "");
        if (url == null || url.isBlank()) return;
        String sha = plugin.getConfig().getString("resource-pack.sha1", "");
        byte[] hash;
        try {
            hash = sha == null || sha.isBlank() ? null : java.util.HexFormat.of().parseHex(sha.trim());
        } catch (IllegalArgumentException ex) {
            hash = null;
        }
        UUID id = UUID.nameUUIDFromBytes("lobbysystem-pack".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        p.setResourcePack(id, url, hash, Msg.mm(plugin.getConfig().getString("resource-pack.prompt", "<aqua>CrafterTeam-Pack <gray>– 3D-Würfel & mehr")),
                plugin.getConfig().getBoolean("resource-pack.required", false));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (!de.crafterteam.monopoly.util.TurnierHook.shared()) e.quitMessage(null);
        plugin.arenas().onQuit(p);
        plugin.db().onQuit(p);
        plugin.profiles().unload(p);
        plugin.bungee().forget(p.getUniqueId());
        leaveConfirm.remove(p.getUniqueId());
        cooldown.remove(p.getUniqueId());
        borderMsg.remove(p.getUniqueId());
    }

    // ── Hotbar ───────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (monoWorld(p) && !admin(p) && e.getAction() == Action.RIGHT_CLICK_BLOCK) e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        String tag = Items.tag(e.getItem());
        if (tag == null) return;
        e.setCancelled(true);
        long now = System.currentTimeMillis();
        Long last = cooldown.get(p.getUniqueId());
        if (last != null && now - last < 250) return;
        cooldown.put(p.getUniqueId(), now);
        Arena a = plugin.arenas().arena(p);
        if (a == null) return;
        Game g = a.game();
        if (g != null) g.active(p);
        switch (tag) {
            case "vote" -> {
                if (a.fixedMode() == null) Menus.vote(p, a);
            }
            case "token" -> Menus.token(p, a);
            case "team" -> Menus.team(p, a);
            case "solo" -> a.solo(p);
            case "botvote" -> a.toggleBotVote(p);
            case "rules" -> Menus.rules(p);
            case "profile" -> de.crafterteam.monopoly.gui.ProfileMenus.profile(p);
            case "houserules" -> Menus.houseRules(p, a);
            case "resume" -> {
                if (!a.resumeNow(false)) Msg.send(p, "<mut>Noch zu wenige Spieler der Partie da.");
            }
            case "hoststart" -> {
                if (a.isHost(p) && !a.quickStart()) Msg.send(p, "<bad>Zu wenige Spieler.");
            }
            case "leave" -> leave(p, a, g);
            case "roll" -> {
                if (g != null) {
                    if (g.isTurn(p) && g.phase() == Game.Phase.ROLL) g.roll(p);
                    else Msg.bar(p, "<mut>Gerade kannst du nicht würfeln.");
                }
            }
            case "end" -> {
                if (g != null) {
                    if (g.isTurn(p) && g.phase() == Game.Phase.END) g.endTurn(p);
                    else Msg.bar(p, "<mut>Du kannst den Zug gerade nicht beenden.");
                }
            }
            case "manage" -> {
                if (g != null) Menus.manage(p, g);
            }
            case "trade" -> {
                if (g != null) Menus.trade(p, g);
            }
            case "decide" -> {
                if (g != null) g.reopen(p);
            }
            case "follow" -> {
                if (g != null) g.toggleFollow(p);
                else Msg.bar(p, "<mut>Gerade läuft keine Partie.");
            }
            case "bet" -> {
                if (g != null) Menus.bets(p, g);
                else Msg.bar(p, "<mut>Gerade läuft keine Partie.");
            }
            case "board" -> {
                if (g != null) Menus.board(p, g);
            }
            case "tp" -> {
                if (g == null) return;
                Location l = g.view().tokenLocation(p.getUniqueId());
                if (l != null) p.teleport(l.clone().add(0, 0.2, 0));
            }
            case "buzzer" -> {
                if (g != null && g.minigame() != null) g.minigame().onBuzzer(p);
            }
            default -> {
            }
        }
    }

    private void leave(Player p, Arena a, Game g) {
        boolean playing = g != null && g.player(p.getUniqueId()) != null && !g.player(p.getUniqueId()).account.bankrupt;
        if (playing) {
            Long t = leaveConfirm.get(p.getUniqueId());
            if (t == null || System.currentTimeMillis() - t > 4000) {
                leaveConfirm.put(p.getUniqueId(), System.currentTimeMillis());
                Msg.send(p, "<bad>Nochmal klicken, um aufzugeben – dein Besitz geht an die Bank.");
                return;
            }
        }
        leaveConfirm.remove(p.getUniqueId());
        a.leave(p, false);
        if (!plugin.bungee().toLobby(p)) {
            Msg.send(p, "<mut>Kein Lobby-Server eingetragen – zurück in den Wartebereich.");
            plugin.arenas().afterRound(p);
        }
    }

    // ── Menüs ────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getView().getTopInventory().getHolder() instanceof Gui g) {
            e.setCancelled(true);
            if (e.getClickedInventory() != null && e.getClickedInventory().equals(e.getView().getTopInventory())) {
                Gui.right = e.isRightClick();
                g.click(p, e.getSlot());
                Gui.right = false;
            }
            return;
        }
        if (plugin.arenas().arena(p) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Gui) e.setCancelled(true);
        else if (e.getWhoClicked() instanceof Player p && plugin.arenas().arena(p) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (plugin.arenas().arena(e.getPlayer()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (plugin.arenas().arena(e.getPlayer()) != null) e.setCancelled(true);
    }

    // ── Schutz ───────────────────────────────────────────────────

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && monoWorld(p)) {
            e.setCancelled(true);
            if (e.getCause() == EntityDamageEvent.DamageCause.VOID) rescue(p);
        }
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && monoWorld(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        Arena a = plugin.arenas().arena(e.getPlayer());
        Minigame m = a == null || a.game() == null ? null : a.game().minigame();
        if (m != null && m.allowBreak(e.getPlayer(), e.getBlock())) {
            e.setDropItems(false);
            return;
        }
        if (monoWorld(e.getPlayer()) && !admin(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (monoWorld(e.getPlayer()) && !admin(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onEntity(PlayerInteractEntityEvent e) {
        if (monoWorld(e.getPlayer()) && !admin(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!monoWorld(p)) return;
        Location to = e.getTo();
        Arena here = plugin.arenas().arena(p);
        int floor = here != null ? here.view().floorY() : 64;
        if (here != null && to.getWorld().equals(here.view().world()) && to.getY() < floor - 25) {
            rescue(p);
            return;
        }
        // Grenze: nicht vom Brett weg (seitlich und nach oben)
        if (here != null && to.getWorld().equals(here.view().world()) && p.getGameMode() != GameMode.SPECTATOR) {
            int[] bd = here.view().layout().bounds();
            int m = plugin.getConfig().getInt("border.margin", 6);
            int maxY = floor + plugin.getConfig().getInt("border.height", 40);
            double x = clamp(to.getX(), bd[0] - m + 0.3, bd[2] + 1 + m - 0.3), z = clamp(to.getZ(), bd[1] - m + 0.3, bd[3] + 1 + m - 0.3);
            double y = Math.min(to.getY(), maxY);
            if (x != to.getX() || z != to.getZ() || y != to.getY()) {
                Location back = to.clone();
                back.setX(x);
                back.setY(y);
                back.setZ(z);
                e.setTo(back);
                if (y != to.getY() && p.isFlying()) p.setVelocity(new org.bukkit.util.Vector(0, -0.2, 0));
                Long last = borderMsg.get(p.getUniqueId());
                if (last == null || System.currentTimeMillis() - last > 2000) {
                    borderMsg.put(p.getUniqueId(), System.currentTimeMillis());
                    Msg.bar(p, "<bad>Hier ist das Spielfeld zu Ende.");
                }
                return;
            }
        }
        if (e.getFrom().getBlockX() == to.getBlockX() && e.getFrom().getBlockY() == to.getBlockY() && e.getFrom().getBlockZ() == to.getBlockZ()) return;
        Arena a = plugin.arenas().arena(p);
        if (a == null || a.game() == null) return;
        if (p.getGameMode() != GameMode.SPECTATOR) a.game().active(p);
        Minigame m = a.game().minigame();
        if (m != null) m.onMove(p, to);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(org.bukkit.event.player.PlayerTeleportEvent e) {
        if (e.getCause() == org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN
                || e.getCause() == org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.COMMAND) return;
        Arena a = plugin.arenas().arena(e.getPlayer());
        if (a == null || !e.getTo().getWorld().equals(a.view().world())) return;
        int[] bd = a.view().layout().bounds();
        int m = plugin.getConfig().getInt("border.margin", 6);
        Location to = e.getTo();
        if (to.getX() < bd[0] - m || to.getX() > bd[2] + 1 + m || to.getZ() < bd[1] - m || to.getZ() > bd[3] + 1 + m) e.setCancelled(true);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private final Map<UUID, Long> borderMsg = new HashMap<>();

    private void rescue(Player p) {
        Arena a = plugin.arenas().arena(p);
        Location to = a != null ? a.view().spawn() : plugin.arenas().world().getSpawnLocation();
        Bukkit.getScheduler().runTask(plugin, () -> p.teleport(to));
    }

    /** Zuschauer-Kamera: Schleichen löst die Kamera → wieder normal zuschauen */
    @EventHandler
    public void onStopSpectating(com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent e) {
        Player p = e.getPlayer();
        Arena a = plugin.arenas().arena(p);
        Game g = a == null ? null : a.game();
        if (g == null || g.retargeting() || !g.following(p.getUniqueId())) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && g.following(p.getUniqueId())) g.stopFollow(p);
        });
    }

    // ── Chat ─────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Arena a = plugin.arenas().arenaOf(p.getUniqueId());
        Game g = a == null ? null : a.game();
        Minigame m = g == null ? null : g.minigame();
        if (m == null || !m.wantsChat()) return;
        if (!m.chatAny() && !text.matches("-?\\d{1,6}")) return;
        e.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> {
            Minigame cur = g.minigame();
            if (cur != null) cur.onChat(p, text);
        });
    }

    /** Chat nur im eigenen Brett, mit Rang, Clantag und Spielerfarbe */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChatFormat(AsyncChatEvent e) {
        Player source = e.getPlayer();
        Arena arena = plugin.arenas().arenaOf(source.getUniqueId());
        if (arena == null) for (Arena a : plugin.arenas().all()) if (a.contains(source)) arena = a;
        Arena own = arena;
        if (own == null && de.crafterteam.monopoly.util.TurnierHook.shared()) return;   // gemeinsamer Server: Chat außerhalb von Monopoly nicht anfassen
        e.viewers().removeIf(v -> v instanceof Player viewer && plugin.arenas().arena(viewer) != own);
        Component prefix = plugin.ranks().prefix(source), name = plugin.ranks().name(source), suffix = plugin.ranks().suffix(source);
        Game g = own == null ? null : own.game();
        GamePlayer gp = g == null ? null : g.player(source.getUniqueId());
        String marker = g == null ? "" : gp == null ? "<dim>👁 " : gp.account.bankrupt ? "<bad>✖ " : gp.account.color.tag() + "● ";
        Component title = plugin.progress().title(source);
        e.renderer((src, display, message, viewer) -> Msg.mm(marker).append(prefix).append(name).append(suffix).append(title)
                .append(Msg.mm("<dim> » <txt>")).append(message));
    }
}
