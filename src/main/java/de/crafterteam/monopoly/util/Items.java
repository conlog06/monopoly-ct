package de.crafterteam.monopoly.util;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;

/** Item-Builder mit Tag (PersistentDataContainer), damit Hotbar-Items erkannt werden. */
public final class Items {

    private static NamespacedKey key;

    private Items() {
    }

    public static void init(Plugin plugin) {
        key = new NamespacedKey(plugin, "item");
    }

    public static ItemStack make(Material mat, String tag, String name, String... lore) {
        return make(mat, tag, name, List.of(lore));
    }

    public static ItemStack make(Material mat, String tag, String name, List<String> lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        meta.displayName(Msg.item(name));
        if (!lore.isEmpty()) {
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(Msg.item(s));
            meta.lore(l);
        }
        meta.addItemFlags(ItemFlag.values());
        if (tag != null) meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, tag);
        it.setItemMeta(meta);
        return it;
    }

    public static ItemStack head(OfflinePlayer owner, String tag, String name, List<String> lore) {
        ItemStack it = make(Material.PLAYER_HEAD, tag, name, lore);
        if (it.getItemMeta() instanceof SkullMeta sm) {
            sm.setOwningPlayer(owner);
            it.setItemMeta(sm);
        }
        return it;
    }

    public static ItemStack glow(ItemStack it, boolean glow) {
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.setEnchantmentGlintOverride(glow ? Boolean.TRUE : null);
            it.setItemMeta(meta);
        }
        return it;
    }

    public static ItemStack amount(ItemStack it, int n) {
        it.setAmount(Math.max(1, Math.min(64, n)));
        return it;
    }

    public static String tag(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }
}
