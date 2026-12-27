package de.crafterteam.monopoly.util;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.text.NumberFormat;
import java.time.Duration;
import java.util.Locale;

/**
 * Texte & Farbpalette. Eigene Tags:
 * &lt;pri&gt; Grün, &lt;acc&gt; Gold, &lt;ok&gt; Hellgrün, &lt;bad&gt; Rot, &lt;info&gt; Hellblau, &lt;mut&gt; Grau,
 * &lt;dim&gt; Dunkelgrau, &lt;txt&gt; fast Weiß, &lt;logo&gt;.
 */
public final class Msg {

    public static final String PRIMARY = "#34D399";
    public static final String ACCENT = "#FBBF24";
    public static final String OK = "#4ADE80";
    public static final String BAD = "#F87171";
    public static final String INFO = "#60A5FA";
    public static final String MUTED = "#A1A1AA";
    public static final String DIM = "#52525B";
    public static final String TEXT = "#F4F4F5";

    public static final String LOGO = "<bold><gradient:#34D399:#FBBF24>Monopoly</gradient></bold>";
    public static final String PREFIX = "<dim>[</dim><gradient:#34D399:#FBBF24>Monopoly</gradient><dim>]</dim> <mut>";

    private static final TagResolver PALETTE = TagResolver.resolver(
            color("pri", PRIMARY), color("acc", ACCENT), color("ok", OK), color("bad", BAD), color("info", INFO),
            color("mut", MUTED), color("dim", DIM), color("txt", TEXT), Placeholder.parsed("logo", LOGO));

    private static final MiniMessage MM = MiniMessage.builder().editTags(b -> b.resolver(PALETTE)).build();
    private static String symbol = "M";

    private Msg() {
    }

    public static void symbol(String s) {
        symbol = s == null || s.isBlank() ? "M" : s;
    }

    private static TagResolver color(String name, String hex) {
        return TagResolver.resolver(name, (args, ctx) -> Tag.styling(TextColor.fromHexString(hex)));
    }

    /** häufige Texte (Sidebar, Labels, Tab) nicht jede Sekunde neu parsen */
    private static final Map<String, Component> CACHE = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>(1024, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Component> e) {
            return size() > 4096;
        }
    });

    public static Component mm(String text) {
        if (text == null) return Component.empty();
        if (text.length() > 512) return MM.deserialize(text);
        Component c = CACHE.get(text);
        if (c == null) {
            c = MM.deserialize(text);
            CACHE.put(text, c);
        }
        return c;
    }

    /** Für Item-Namen und Lore: ohne Kursiv. */
    public static Component item(String text) {
        return MM.deserialize(text).decoration(TextDecoration.ITALIC, false);
    }

    public static void send(CommandSender to, String text) {
        to.sendMessage(MM.deserialize(PREFIX + text));
    }

    public static void bar(Player p, String text) {
        p.sendActionBar(MM.deserialize(text));
    }

    public static void title(Player p, String title, String sub, int stayTicks) {
        p.showTitle(Title.title(mm(title), mm(sub),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(stayTicks * 50L), Duration.ofMillis(300))));
    }

    /** 1500 → "1.500 M" */
    public static String money(long amount) {
        return NumberFormat.getIntegerInstance(Locale.GERMANY).format(amount) + " " + symbol;
    }

    public static String esc(String raw) {
        return raw == null ? "" : MM.escapeTags(raw);
    }

    public static String time(int seconds) {
        seconds = Math.max(0, seconds);
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    /** Fortschrittsbalken aus ▌-Zeichen */
    public static String progress(double fraction, int length, String color) {
        int filled = (int) Math.round(Math.max(0, Math.min(1, fraction)) * length);
        return "<" + color + ">" + "▌".repeat(filled) + "<dim>" + "▌".repeat(length - filled);
    }
}
