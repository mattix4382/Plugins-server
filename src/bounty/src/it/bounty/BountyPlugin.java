package it.bounty;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;

/**
 * Taglie sui giocatori.
 * /bounty <giocatore> <soldi>  - metti una taglia (i soldi vengono tolti subito)
 * /bounty                      - le taglie più alte
 * /bounty check <giocatore>    - quanto vale la testa di qualcuno
 * Chi uccide il giocatore prende tutta la taglia. Nei duel non conta.
 */
public final class BountyPlugin extends JavaPlugin implements Listener {

    private static final String P = "§c§l☠ §r";
    private static final double MINIMO = 100;
    private static final Set<String> MONDI_ESCLUSI = Set.of("duelli");

    private static final class Taglia {
        String nome; double soldi;
        Taglia(String nome, double soldi) { this.nome = nome; this.soldi = soldi; }
    }

    private final Map<UUID, Taglia> taglie = new HashMap<>();
    private File file;
    private Economy eco;

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        file = new File(getDataFolder(), "taglie.properties");
        carica();
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    @Override
    public void onDisable() { salva(); }

    private Economy eco() {
        if (eco == null) {
            try {
                RegisteredServiceProvider<Economy> r = Bukkit.getServicesManager().getRegistration(Economy.class);
                if (r != null) eco = r.getProvider();
            } catch (Throwable ignored) { }
        }
        return eco;
    }

    // ================== COMANDI ==================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("top") || args[0].equalsIgnoreCase("lista")) { lista(sender); return true; }
        if (args[0].equalsIgnoreCase("aiuto") || args[0].equalsIgnoreCase("help")) { aiuto(sender); return true; }
        if (args[0].equalsIgnoreCase("check") || args[0].equalsIgnoreCase("info")) {
            if (args.length < 2) { sender.sendMessage(P + "§eUso: /bounty check <giocatore>"); return true; }
            Taglia t = cerca(args[1]);
            if (t == null) sender.sendMessage(P + "§7Nessuna taglia su §f" + args[1] + "§7.");
            else sender.sendMessage(P + "§7Taglia su §e" + t.nome + "§7: §a" + formato(t.soldi));
            return true;
        }
        if (args[0].equalsIgnoreCase("rimuovi") && sender.hasPermission("bounty.admin")) {
            if (args.length < 2) { sender.sendMessage(P + "§eUso: /bounty rimuovi <giocatore>"); return true; }
            UUID u = idDi(args[1]);
            if (u == null || taglie.remove(u) == null) sender.sendMessage(P + "§cNessuna taglia su " + args[1] + ".");
            else { salva(); sender.sendMessage(P + "§aTaglia rimossa (i soldi non vengono ridati)."); }
            return true;
        }

        if (!(sender instanceof Player p)) { sender.sendMessage("Solo i giocatori possono mettere taglie."); return true; }
        if (args.length < 2) { aiuto(p); return true; }
        Player bersaglio = Bukkit.getPlayerExact(args[0]);
        if (bersaglio == null) { p.sendMessage(P + "§cIl giocatore §f" + args[0] + " §cnon è online."); return true; }
        if (bersaglio.equals(p)) { p.sendMessage(P + "§cNon puoi mettere una taglia su te stesso."); return true; }
        double q = leggi(args[1]);
        if (q < MINIMO) { p.sendMessage(P + "§cLa taglia minima è §f" + formato(MINIMO) + "§c. Esempio: §f/bounty " + bersaglio.getName() + " 5k"); return true; }
        Economy e = eco();
        if (e == null) { p.sendMessage(P + "§cL'economia non è attiva."); return true; }
        if (!e.has(p, q)) { p.sendMessage(P + "§cNon hai abbastanza soldi."); return true; }
        try {
            if (!e.withdrawPlayer(p, q).transactionSuccess()) { p.sendMessage(P + "§cPagamento non riuscito."); return true; }
        } catch (Throwable t) { p.sendMessage(P + "§cPagamento non riuscito."); return true; }

        Taglia t = taglie.computeIfAbsent(bersaglio.getUniqueId(), k -> new Taglia(bersaglio.getName(), 0));
        t.nome = bersaglio.getName();
        t.soldi += q;
        salva();
        String msg = P + "§e" + p.getName() + " §7ha messo una taglia di §a" + formato(q) + " §7su §c" + bersaglio.getName()
                + "§7! Totale: §a" + formato(t.soldi);
        for (Player o : Bukkit.getOnlinePlayers()) o.sendMessage(msg);
        try { bersaglio.playSound(bersaglio.getLocation(), "minecraft:entity.wither.spawn", 0.6f, 1.4f); } catch (Throwable ignored) { }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            String s = args[0].toLowerCase(Locale.ROOT);
            for (String x : new String[]{"top", "check"}) if (x.startsWith(s)) out.add(x);
            for (Player o : Bukkit.getOnlinePlayers())
                if (o != sender && o.getName().toLowerCase(Locale.ROOT).startsWith(s)) out.add(o.getName());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("check")) {
            for (Taglia t : taglie.values()) out.add(t.nome);
        } else if (args.length == 2) {
            out.addAll(Arrays.asList("1k", "5k", "10k", "50k"));
        }
        return out;
    }

    private void aiuto(CommandSender s) {
        s.sendMessage("§c§l☠ TAGLIE ☠");
        s.sendMessage("§e/bounty <giocatore> <soldi> §7- metti una taglia (es. §f/bounty Mattix 10k§7)");
        s.sendMessage("§e/bounty §7- le taglie più alte");
        s.sendMessage("§e/bounty check <giocatore> §7- vedi la taglia di qualcuno");
        s.sendMessage("§7Chi lo uccide prende tutti i soldi. Nei duel non vale.");
    }

    private void lista(CommandSender s) {
        List<Taglia> l = new ArrayList<>(taglie.values());
        l.sort((a, b) -> Double.compare(b.soldi, a.soldi));
        s.sendMessage("§c§l☠ TAGLIE PIÙ ALTE ☠");
        if (l.isEmpty()) { s.sendMessage("§7Nessuna taglia. Mettine una con §f/bounty <giocatore> <soldi>"); return; }
        for (int i = 0; i < Math.min(10, l.size()); i++) {
            Taglia t = l.get(i);
            boolean online = Bukkit.getPlayerExact(t.nome) != null;
            s.sendMessage("§7#" + (i + 1) + " " + (online ? "§a● " : "§8● ") + "§c" + t.nome + " §7- §a" + formato(t.soldi));
        }
    }

    /** taglia messa dal server (uccisioni di fila): chiamata dal plugin Eclipse */
    public void tagliaServer(Player bersaglio, double q) {
        if (bersaglio == null || !(q > 0)) return;
        Taglia t = taglie.computeIfAbsent(bersaglio.getUniqueId(), k -> new Taglia(bersaglio.getName(), 0));
        t.nome = bersaglio.getName();
        t.soldi += q;
        salva();
        String msg = P + "§7Il server mette una taglia di §a" + formato(q) + " §7su §c" + bersaglio.getName() + "§7! Totale: §a" + formato(t.soldi);
        for (Player o : Bukkit.getOnlinePlayers()) o.sendMessage(msg);
    }

    // ================== UCCISIONE ==================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMorte(PlayerDeathEvent e) {
        Player morto = e.getEntity();
        Player killer = morto.getKiller();
        if (killer == null || killer.equals(morto) || killer.getUniqueId().equals(morto.getUniqueId())) return;
        // solo se e stato davvero un altro giocatore: niente lava, caduta, vuoto, /kill ecc.
        try {
            Object ev = morto.getClass().getMethod("getLastDamageCause").invoke(morto);
            if (ev == null) return;
            String causa = String.valueOf(ev.getClass().getMethod("getCause").invoke(ev));
            java.util.Set<String> ok = new java.util.HashSet<>(java.util.Arrays.asList("ENTITY_ATTACK", "ENTITY_SWEEP_ATTACK", "PROJECTILE",
                "ENTITY_EXPLOSION", "BLOCK_EXPLOSION", "MAGIC", "THORNS", "FIRE_TICK", "FALL", "KILL"));
            if (!ok.contains(causa)) return;
            if (causa.equals("KILL")) return;
            try {
                Object danno = ev.getClass().getMethod("getDamager").invoke(ev);
                if (danno instanceof Player dp && dp.getUniqueId().equals(morto.getUniqueId())) return;
                if (danno != null) {
                    Object tiratore = null;
                    try { tiratore = danno.getClass().getMethod("getShooter").invoke(danno); } catch (Throwable ignored) { }
                    if (tiratore instanceof Player sp && sp.getUniqueId().equals(morto.getUniqueId())) return;
                }
            } catch (NoSuchMethodException ignored) { }
        } catch (Throwable ignored) { }
        if (MONDI_ESCLUSI.contains(morto.getWorld().getName())) return;
        Taglia t = taglie.get(morto.getUniqueId());
        if (t == null || t.soldi <= 0) return;
        Economy eco = eco();
        if (eco == null) return;
        taglie.remove(morto.getUniqueId());
        salva();
        try { eco.depositPlayer(killer, t.soldi); } catch (Throwable ignored) { }
        String msg = P + "§e" + killer.getName() + " §7ha ucciso §c" + morto.getName() + " §7e incassa la taglia di §a" + formato(t.soldi) + "§7!";
        for (Player o : Bukkit.getOnlinePlayers()) o.sendMessage(msg);
        try { killer.playSound(killer.getLocation(), "minecraft:entity.player.levelup", 1f, 1f); } catch (Throwable ignored) { }
    }

    // ================== DATI ==================

    private Taglia cerca(String nome) {
        for (Taglia t : taglie.values()) if (t.nome.equalsIgnoreCase(nome)) return t;
        return null;
    }

    private UUID idDi(String nome) {
        for (Map.Entry<UUID, Taglia> en : taglie.entrySet()) if (en.getValue().nome.equalsIgnoreCase(nome)) return en.getKey();
        return null;
    }

    private void carica() {
        if (!file.exists()) return;
        Properties pr = new Properties();
        try (InputStream in = new FileInputStream(file)) { pr.load(in); } catch (Exception ex) { return; }
        for (String k : pr.stringPropertyNames()) {
            if (!k.endsWith(".soldi")) continue;
            String id = k.substring(0, k.length() - 6);
            try {
                UUID u = UUID.fromString(id);
                double s = Double.parseDouble(pr.getProperty(k));
                taglie.put(u, new Taglia(pr.getProperty(id + ".nome", "?"), s));
            } catch (Exception ignored) { }
        }
    }

    private void salva() {
        Properties pr = new Properties();
        for (Map.Entry<UUID, Taglia> en : taglie.entrySet()) {
            pr.setProperty(en.getKey() + ".nome", en.getValue().nome);
            pr.setProperty(en.getKey() + ".soldi", String.valueOf(en.getValue().soldi));
        }
        try {
            File tmp = new File(file.getPath() + ".tmp");
            try (OutputStream out = new FileOutputStream(tmp)) { pr.store(out, "Taglie"); }
            java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) { getLogger().warning("Taglie non salvate: " + e); }
    }

    /** soldi corti: 1.5k, 2.3m, 1b */
    static String formato(double v) {
        double a = Math.abs(v);
        String s;
        if (a >= 999_995_000) s = corto(v / 1e9) + "b";
        else if (a >= 999_995) s = corto(v / 1e6) + "m";
        else if (a >= 1000) s = corto(v / 1e3) + "k";
        else s = corto(v);
        return s + "$";
    }
    private static String corto(double x) {
        String s = String.format(Locale.ROOT, "%.2f", x);
        if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }

    /** "500", "10k", "1.5m" - ritorna -1 se non valido. */
    static double leggi(String s) {
        try {
            s = s.toLowerCase(Locale.ROOT).replace(",", ".").replace("$", "").trim();
            double m = 1;
            if (s.endsWith("k")) { m = 1_000; s = s.substring(0, s.length() - 1); }
            else if (s.endsWith("m")) { m = 1_000_000; s = s.substring(0, s.length() - 1); }
            double v = Double.parseDouble(s) * m;
            if (Double.isNaN(v) || Double.isInfinite(v) || v <= 0 || v > 1e12) return -1;
            return Math.floor(v * 100) / 100.0;
        } catch (Throwable t) { return -1; }
    }
}
