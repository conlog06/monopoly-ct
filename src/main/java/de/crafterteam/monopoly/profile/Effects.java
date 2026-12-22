package de.crafterteam.monopoly.profile;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Firework;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.plugin.Plugin;

/** Sieges-Effekte (Coin-Shop) */
public final class Effects {

    private Effects() {
    }

    public static void win(Plugin plugin, Location l, Cosmetic effect, Color c) {
        switch (effect) {
            case BLITZ -> {
                for (int k = 0; k < 4; k++)
                    Bukkit.getScheduler().runTaskLater(plugin, () -> l.getWorld().strikeLightningEffect(l.clone().add(Math.random() * 6 - 3, 0, Math.random() * 6 - 3)), k * 8L);
            }
            case HERZEN -> {
                for (int k = 0; k < 6; k++)
                    Bukkit.getScheduler().runTaskLater(plugin, () -> l.getWorld().spawnParticle(Particle.HEART, l.clone().add(0, 1.5, 0), 25, 1.5, 1, 1.5), k * 6L);
                l.getWorld().playSound(l, Sound.ENTITY_CAT_PURR, 1f, 1f);
            }
            case DRACHE -> {
                l.getWorld().playSound(l, Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 1f);
                l.getWorld().spawnParticle(Particle.DRAGON_BREATH, l.clone().add(0, 1, 0), 200, 2, 1.5, 2, 0.02);
            }
            case TOTEM -> {
                l.getWorld().playSound(l, Sound.ITEM_TOTEM_USE, 1f, 1f);
                for (int k = 0; k < 5; k++)
                    Bukkit.getScheduler().runTaskLater(plugin, () -> l.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, l.clone().add(0, 1, 0), 80, 1, 1.5, 1, 0.4), k * 5L);
            }
            default -> {
                for (int k = 0; k < 3; k++)
                    Bukkit.getScheduler().runTaskLater(plugin, () -> l.getWorld().spawn(l, Firework.class, fw -> {
                        FireworkMeta m = fw.getFireworkMeta();
                        m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE).withColor(c, Color.YELLOW).withFlicker().build());
                        m.setPower(1);
                        fw.setFireworkMeta(m);
                    }), k * 12L);
            }
        }
    }
}
