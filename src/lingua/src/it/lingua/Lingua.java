package it.lingua;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.*;
import net.kyori.adventure.text.format.NamedTextColor;

/** /language italiano | espanol | english: ognuno vede il server nella sua lingua. */
public final class Lingua extends JavaPlugin implements Listener {
    private final Map<UUID, String> lingue = new ConcurrentHashMap<>();
    private Pacchetti pacchetti;
    private Path file;

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        file = getDataFolder().toPath().resolve("lingue.properties");
        Properties p = new Properties();
        if (Files.exists(file)) try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { p.load(r); }
        catch (Exception e) { getLogger().warning("Lingue non lette: " + e); }
        for (String k : p.stringPropertyNames())
            try { if (Motore.LINGUE.contains(p.getProperty(k))) lingue.put(UUID.fromString(k), p.getProperty(k)); } catch (IllegalArgumentException ignored) { }
        try (InputStream d = getResource("dizionario.txt")) {
            Motore m = new Motore(d);
            pacchetti = new Pacchetti(m, lingue, getLogger());
            getLogger().info("Frasi tradotte: " + m.quante);
            pacchetti.prepara();
        } catch (Exception e) { getLogger().severe("Dizionario non letto: " + e); return; }
        Bukkit.getPluginManager().registerEvents(this, this);
        for (Player g : Bukkit.getOnlinePlayers()) pacchetti.collega(g);
    }

    @Override
    public void onDisable() { if (pacchetti != null) for (Player g : Bukkit.getOnlinePlayers()) pacchetti.stacca(g); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void entra(PlayerJoinEvent e) { pacchetti.collega(e.getPlayer()); }

    private static String quale(String s) {
        return switch (s.toLowerCase(Locale.ROOT)) {
            case "italiano", "it", "italian", "ita" -> "it";
            case "espanol", "español", "es", "spagnolo", "spanish", "esp" -> "es";
            case "english", "en", "inglese", "ingles", "inglés", "eng" -> "en";
            default -> null;
        };
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String x, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Solo in gioco."); return true; }
        String l = a.length > 0 ? quale(a[0]) : null;
        if (l == null) {
            p.sendMessage(Component.text("Lingua / Idioma / Language:", NamedTextColor.GRAY));
            String ora = lingue.getOrDefault(p.getUniqueId(), "it");
            p.sendMessage(riga("Italiano", "italiano", ora.equals("it")));
            p.sendMessage(riga("Español", "espanol", ora.equals("es")));
            p.sendMessage(riga("English", "english", ora.equals("en")));
            return true;
        }
        lingue.put(p.getUniqueId(), l);
        salva();
        p.sendMessage(switch (l) { case "en" -> "§a✔ Language set: §fEnglish"; case "es" -> "§a✔ Idioma elegido: §fEspañol"; default -> "§a✔ Lingua scelta: §fItaliano"; });
        p.updateInventory();
        tabella(p, false);
        Bukkit.getScheduler().runTaskLater(this, () -> { if (p.isOnline()) tabella(p, true); }, 10L);
        return true;
    }

    private static Component riga(String nome, String cosa, boolean ora) {
        return Component.text(ora ? "  ● " : "  ○ ", ora ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY)
            .append(Component.text(nome, ora ? NamedTextColor.GREEN : NamedTextColor.WHITE))
            .clickEvent(ClickEvent.runCommand("/language " + cosa))
            .hoverEvent(HoverEvent.showText(Component.text("/language " + cosa, NamedTextColor.GRAY)));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String x, String[] a) {
        List<String> r = new ArrayList<>();
        if (a.length == 1) for (String l : List.of("italiano", "espanol", "english")) if (l.startsWith(a[0].toLowerCase(Locale.ROOT))) r.add(l);
        return r;
    }

    private final Set<UUID> spenta = new HashSet<>();

    /** spegne e riaccende la tabella a destra, cosi' TAB rimanda subito le scritte nella lingua nuova */
    private void tabella(Player p, boolean on) {
        try {
            org.bukkit.plugin.Plugin tab = Bukkit.getPluginManager().getPlugin("TAB");
            if (tab == null) return;
            ClassLoader cl = tab.getClass().getClassLoader();
            Class<?> api = Class.forName("me.neznamy.tab.api.TabAPI", true, cl);
            Object a = api.getMethod("getInstance").invoke(null);
            Object g = api.getMethod("getPlayer", UUID.class).invoke(a, p.getUniqueId());
            Object m = api.getMethod("getScoreboardManager").invoke(a);
            if (g == null || m == null) return;
            Class<?> tp = Class.forName("me.neznamy.tab.api.TabPlayer", true, cl);
            Class<?> sm = Class.forName("me.neznamy.tab.api.scoreboard.ScoreboardManager", true, cl);
            if (!on) {
                if (!(Boolean) sm.getMethod("hasScoreboardVisible", tp).invoke(m, g)) return;   // l'aveva spenta lui
                spenta.add(p.getUniqueId());
            } else if (!spenta.remove(p.getUniqueId())) return;
            sm.getMethod("setScoreboardVisible", tp, boolean.class, boolean.class).invoke(m, g, on, false);
        } catch (Throwable t) { getLogger().warning("tabella: " + t); }
    }

    private synchronized void salva() {
        Properties p = new Properties();
        lingue.forEach((k, v) -> p.setProperty(k.toString(), v));
        try {
            Path t = file.resolveSibling("lingue.properties.tmp");
            try (Writer w = Files.newBufferedWriter(t, StandardCharsets.UTF_8)) { p.store(w, "lingua scelta con /language"); }
            Files.move(t, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) { getLogger().warning("Lingue non salvate: " + e); }
    }
}
