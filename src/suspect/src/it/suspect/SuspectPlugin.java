package it.suspect;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;

/** /suspect: teste dei giocatori segnalati. Clic (solo in vanish) = vai da lui e toglilo dalla lista. */
public final class SuspectPlugin extends org.bukkit.plugin.java.JavaPlugin implements Listener {

    private static final Set<String> STAFF = Set.of("mattix4382", "_d4nyy_");
    private static final ZoneId ROMA = ZoneId.of("Europe/Rome");
    private static final DateTimeFormatter ORA = DateTimeFormatter.ofPattern("HH:mm").withZone(ROMA);
    private static final LocalDate INIZIO = LocalDate.of(2026, 12, 17);
    private static final int MAX = 54;

    static final class Voce {
        final String nome;
        long quando;
        final Map<String, String> cause = new LinkedHashMap<>();
        Voce(String nome) { this.nome = nome; }
    }

    static final class Menu implements InventoryHolder {
        Inventory inv;
        final Map<Integer, String> chi = new HashMap<>();
        @Override public Inventory getInventory() { return inv; }
    }

    private final Map<String, Voce> lista = new HashMap<>();
    private final Map<Logger, Handler> agganci = new HashMap<>();

    @Override
    public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
        aggancia("AntiFly");
        aggancia("XrayCheck");
        if (file().exists()) carica();
        else Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            Map<String, Voce> vecchi = daiLog(new File("logs"));
            Bukkit.getScheduler().runTask(this, () -> {
                for (Voce v : vecchi.values()) for (Map.Entry<String, String> c : v.cause.entrySet()) aggiungi(lista, v.nome, c.getKey(), c.getValue(), v.quando);
                salva();
                getLogger().info(vecchi.size() + " sospetti presi dai log vecchi.");
            });
        });
    }

    @Override
    public void onDisable() {
        agganci.forEach(Logger::removeHandler);
    }

    /** ascolta quello che gli altri due plugin scrivono nel log */
    private void aggancia(String nome) {
        Plugin pl = Bukkit.getPluginManager().getPlugin(nome);
        if (pl == null) { getLogger().warning(nome + " non trovato."); return; }
        Handler h = new Handler() {
            @Override public void publish(LogRecord r) {
                Lettore.Segnalazione s = Lettore.leggi(nome, r.getMessage());
                if (s == null) return;
                long ora = System.currentTimeMillis();
                Bukkit.getScheduler().runTask(SuspectPlugin.this, () -> { aggiungi(lista, s.nome(), s.tipo(), s.causa(), ora); salva(); });
            }
            @Override public void flush() { }
            @Override public void close() { }
        };
        pl.getLogger().addHandler(h);
        agganci.put(pl.getLogger(), h);
    }

    static void aggiungi(Map<String, Voce> dove, String nome, String tipo, String causa, long quando) {
        Voce v = dove.computeIfAbsent(nome.toLowerCase(Locale.ROOT), k -> new Voce(nome));
        if (quando >= v.quando || !v.cause.containsKey(tipo)) v.cause.put(tipo, causa);
        v.quando = Math.max(v.quando, quando);
    }

    // ================== LOG VECCHI (solo la prima volta) ==================

    static Map<String, Voce> daiLog(File cartella) {
        Map<String, Voce> m = new HashMap<>();
        File[] tutti = cartella.listFiles();
        if (tutti == null) return m;
        Pattern gz = Pattern.compile("^(\\d{4}-\\d\\d-\\d\\d)-(\\d+)\\.log\\.gz$");
        for (File f : tutti) {
            try {
                Matcher n = gz.matcher(f.getName());
                LocalDate giorno;
                if (n.matches()) giorno = LocalDate.parse(n.group(1));
                else if (f.getName().equals("latest.log")) giorno = LocalDate.now(ROMA);
                else continue;
                if (giorno.isBefore(INIZIO)) continue;
                try (InputStream in = n.matches() ? new GZIPInputStream(new FileInputStream(f)) : new FileInputStream(f);
                     BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    for (String riga; (riga = r.readLine()) != null; ) {
                        Matcher x = Lettore.RIGA.matcher(riga);
                        if (!x.matches()) continue;
                        Lettore.Segnalazione s = Lettore.leggi(x.group(2), x.group(3));
                        if (s != null) aggiungi(m, s.nome(), s.tipo(), s.causa(), giorno.atTime(LocalTime.parse(x.group(1))).atZone(ROMA).toInstant().toEpochMilli());
                    }
                }
            } catch (Exception e) { /* log rovinato: si salta */ }
        }
        return m;
    }

    // ================== FILE ==================

    private File file() { return new File(getDataFolder(), "lista.txt"); }

    private void salva() {
        List<String> righe = new ArrayList<>();
        for (Voce v : lista.values()) for (Map.Entry<String, String> c : v.cause.entrySet())
            righe.add(v.nome + "\t" + v.quando + "\t" + c.getKey() + "\t" + c.getValue());
        try {
            getDataFolder().mkdirs();
            Files.write(file().toPath(), righe, StandardCharsets.UTF_8);
        } catch (IOException e) { getLogger().warning("Non riesco a salvare la lista: " + e.getMessage()); }
    }

    private void carica() {
        try {
            for (String r : Files.readAllLines(file().toPath(), StandardCharsets.UTF_8)) {
                String[] p = r.split("\t", 4);
                if (p.length == 4) aggiungi(lista, p[0], p[2], p[3], Long.parseLong(p[1]));
            }
        } catch (Exception e) { getLogger().warning("Non riesco a leggere la lista: " + e.getMessage()); }
    }

    // ================== COMANDO E MENU ==================

    private static boolean staff(CommandSender s) {
        return s instanceof Player && STAFF.contains(s.getName().toLowerCase(Locale.ROOT));
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!staff(s)) { s.sendMessage("§cNon hai il permesso."); return true; }
        apri((Player) s);
        return true;
    }

    /** gli altri non vedono nemmeno il comando nei suggerimenti */
    @EventHandler
    public void onSuggerimenti(PlayerCommandSendEvent e) {
        if (!staff(e.getPlayer())) { e.getCommands().remove("suspect"); e.getCommands().remove("suspect:suspect"); }
    }

    private void apri(Player p) {
        List<Voce> v = new ArrayList<>(lista.values());
        if (v.isEmpty()) { p.sendMessage("§a§lSUSPECT §7Nessun sospetto al momento."); return; }
        v.sort((x, y) -> Long.compare(y.quando, x.quando));
        if (v.size() > MAX) v = v.subList(0, MAX);
        Menu m = new Menu();
        m.inv = Bukkit.createInventory(m, (v.size() + 8) / 9 * 9, "§8Sospetti (" + lista.size() + ")");
        for (int i = 0; i < v.size(); i++) {
            m.inv.setItem(i, testa(v.get(i)));
            m.chi.put(i, v.get(i).nome.toLowerCase(Locale.ROOT));
        }
        p.openInventory(m.inv);
    }

    private ItemStack testa(Voce v) {
        ItemStack it = ItemStack.of(Material.PLAYER_HEAD);
        ItemMeta meta = it.getItemMeta();
        Player on = Bukkit.getPlayerExact(v.nome);
        OfflinePlayer chi = on != null ? on : Bukkit.getOfflinePlayerIfCached(v.nome);
        if (chi != null && meta instanceof SkullMeta sm) try { sm.setOwningPlayer(chi); } catch (RuntimeException ignored) { }
        meta.setDisplayName("§c§l" + v.nome);
        List<String> l = new ArrayList<>();
        for (String c : v.cause.values()) l.add("§7Causa: §f" + c);
        l.add("§7Ora: §e" + ORA.format(Instant.ofEpochMilli(v.quando)));
        l.add("");
        l.add(on != null ? "§a▶ Clicca per andare da lui" : "§8Ora è offline");
        meta.setLore(l);
        it.setItemMeta(meta);
        return it;
    }

    // In spettatore (vanish) il clic arriva già annullato: qui serve lo stesso
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClic(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu m)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || !staff(p)) return;
        String chiave = m.chi.get(e.getRawSlot());
        if (chiave == null) return;
        Bukkit.getScheduler().runTask(this, () -> vai(p, chiave));
    }

    @EventHandler
    public void onTrascina(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    private void vai(Player p, String chiave) {
        if (!p.isOnline()) return;
        Voce v = lista.get(chiave);
        if (v == null) { p.closeInventory(); p.sendMessage("§7Non è più nella lista."); return; }
        if (!p.hasMetadata("vanished")) { p.closeInventory(); p.sendMessage("§cPuoi andarci solo in vanish. Scrivi prima §f/vanish§c."); return; }
        Player t = Bukkit.getPlayerExact(v.nome);
        if (t == null) { p.closeInventory(); p.sendMessage("§c" + v.nome + " §7adesso è offline, resta nella lista."); return; }
        p.closeInventory();
        if (!p.teleport(t.getLocation())) { p.sendMessage("§cTeletrasporto non riuscito."); return; }
        lista.remove(chiave);
        salva();
        p.sendMessage("§a§lSUSPECT §7Sei da §f" + v.nome + "§7. Tolto dalla lista.");
    }
}
