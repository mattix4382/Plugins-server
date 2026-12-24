package it.comandi;

import java.lang.reflect.Method;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

/** Per TAB: %comandi_soldi% ecc. = "si" o "no" (la riga e' accesa in /setting), %comandi_quanteshards% = le shards */
final class Segnaposto extends me.clip.placeholderapi.expansion.PlaceholderExpansion {
    private final Scelte scelte;
    Segnaposto(Scelte s) { scelte = s; }
    @Override public String getIdentifier() { return "comandi"; }
    @Override public String getAuthor() { return "Mattix4382"; }
    @Override public String getVersion() { return "1.3.0"; }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer p, String s) {
        if (p == null) return "";
        if (s.equalsIgnoreCase("quanteshards")) return String.valueOf(shards(p.getUniqueId()));
        return scelte.accesa("r-" + s.toLowerCase(java.util.Locale.ROOT), p.getUniqueId()) ? "si" : "no";
    }

    private static long shards(UUID u) {
        try {
            Plugin e = Bukkit.getPluginManager().getPlugin("Eclipse");
            if (e == null) return 0;
            Method m = e.getClass().getMethod("shardsDi", UUID.class);
            return (long) m.invoke(e, u);
        } catch (Throwable t) { return 0; }
    }
}
