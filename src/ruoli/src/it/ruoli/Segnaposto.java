package it.ruoli;

import java.util.Map;
import org.bukkit.OfflinePlayer;

/** %ruoli_rank% (rank o "Giocatore"), %ruoli_tab% (spazio + rank, vuoto se non c'e), %ruoli_ordine% (per ordinare il tab). In formato MiniMessage, quello che usa TAB */
final class Segnaposto extends me.clip.placeholderapi.expansion.PlaceholderExpansion {
    private final RuoliPlugin plugin;
    Segnaposto(RuoliPlugin p) { plugin = p; }
    @Override public String getIdentifier() { return "ruoli"; }
    @Override public String getAuthor() { return "Mattix4382"; }
    @Override public String getVersion() { return "1.4.0"; }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer p, String s) {
        String n = p == null || p.getName() == null ? "" : p.getName().toLowerCase();
        String t = plugin.tags.get(n);
        return switch (s.toLowerCase()) {
            case "rank" -> t == null ? "<gray>Giocatore</gray>" : mini(t);
            case "tab" -> t == null ? "" : " " + mini(t);
            case "ordine" -> String.valueOf(plugin.ordine.getOrDefault(n, 99));
            default -> null;
        };
    }

    private static final Map<Character, String> COLORI = Map.ofEntries(
        Map.entry('0', "black"), Map.entry('1', "dark_blue"), Map.entry('2', "dark_green"), Map.entry('3', "dark_aqua"),
        Map.entry('4', "dark_red"), Map.entry('5', "dark_purple"), Map.entry('6', "gold"), Map.entry('7', "gray"),
        Map.entry('8', "dark_gray"), Map.entry('9', "blue"), Map.entry('a', "green"), Map.entry('b', "aqua"),
        Map.entry('c', "red"), Map.entry('d', "light_purple"), Map.entry('e', "yellow"), Map.entry('f', "white"),
        Map.entry('l', "bold"), Map.entry('o', "italic"), Map.entry('n', "underlined"), Map.entry('m', "strikethrough"), Map.entry('k', "obfuscated"));

    /** §4§lFOUNDER -> <dark_red><bold>FOUNDER</bold></dark_red> */
    static String mini(String t) {
        StringBuilder b = new StringBuilder();
        java.util.ArrayDeque<String> aperti = new java.util.ArrayDeque<>();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c != '§' || i + 1 >= t.length()) { b.append(c); continue; }
            char k = Character.toLowerCase(t.charAt(++i));
            String tag;
            if (k == '#' && i + 6 < t.length()) { tag = "color:" + t.substring(i, i + 7); i += 6; }
            else tag = COLORI.get(k);
            if (tag == null || !"lonmk".contains(String.valueOf(k))) while (!aperti.isEmpty()) b.append("</").append(aperti.pop().split(":")[0]).append('>');
            if (tag != null) { b.append('<').append(tag).append('>'); aperti.push(tag); }
        }
        while (!aperti.isEmpty()) b.append("</").append(aperti.pop().split(":")[0]).append('>');
        return b.toString();
    }
}
