package it.missioni;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

/** 3 missioni al giorno per ogni giocatore: una facile, una media, una difficile. */
public class Missioni extends JavaPlugin implements Listener {

    static final String P = "§6§lMISSIONI §8» §7";
    static final double BONUS_GIORNO = 1_000_000, BONUS_SETTIMANA = 10_000_000;
    static final ZoneId ORA = ZoneId.of("Europe/Rome");
    private static final Set<String> MONDI_NO = Set.of("duelli", "afk");

    private final Map<String, Missione> tutte = new LinkedHashMap<>();
    private final Map<UUID, Dati> dati = new HashMap<>();
    private final Random caso = new Random();
    private File cartella, fileDebris;
    private Economy eco;
    private String oggi = "";
    private int visti7 = 0, giri = 0;

    /** blocchi messi dai giocatori: rompendoli la missione non avanza */
    private final Set<String> debris = new LinkedHashSet<>();
    private boolean debrisSporco;
    private final Map<String, Boolean> piazzati = new LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Boolean> e) { return size() > 150_000; }
    };

    @Override public void onEnable() {
        cartella = new File(getDataFolder(), "dati"); cartella.mkdirs();
        fileDebris = new File(getDataFolder(), "debris-piazzati.txt");
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getClass().getResourceAsStream("/missioni.txt"), StandardCharsets.UTF_8))) {
            for (String s; (s = r.readLine()) != null; ) {
                if (s.isBlank() || s.startsWith("#")) continue;
                Missione m = Missione.leggi(s, getLogger());
                if (m != null) tutte.put(m.id, m);
            }
        } catch (Exception e) { getLogger().severe("Non leggo le missioni: " + e); }
        if (fileDebris.exists()) try { debris.addAll(java.nio.file.Files.readAllLines(fileDebris.toPath())); } catch (IOException ignored) { }
        oggi = LocalDate.now(ORA).toString();
        contaVisti();
        Bukkit.getPluginManager().registerEvents(this, this);
        for (Player p : Bukkit.getOnlinePlayers()) prendi(p);
        Bukkit.getScheduler().runTaskTimer(this, this::ogniSecondo, 20L, 20L);
        getLogger().info(tutte.size() + " missioni pronte.");
    }

    @Override public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu) p.closeInventory();
            Dati d = dati.get(p.getUniqueId()); if (d != null) try { controllaStat(p, d); } catch (Throwable ignored) { }
        }
        for (Dati d : dati.values()) d.salva(cartella, getLogger());
        salvaDebris();
    }

    private void salvaDebris() {
        if (!debrisSporco) return;
        try { java.nio.file.Files.write(fileDebris.toPath(), debris); debrisSporco = false; } catch (IOException ignored) { }
    }

    private Economy eco() {
        if (eco == null) {
            RegisteredServiceProvider<Economy> r = Bukkit.getServicesManager().getRegistration(Economy.class);
            if (r != null) eco = r.getProvider();
        }
        return eco;
    }

    // ================== ASSEGNAZIONE ==================

    /** quanti giocatori diversi sono entrati negli ultimi 7 giorni: serve per non dare "uccidi 5 giocatori" se non ci sono */
    private void contaVisti() {
        int n = 0; long lim = System.currentTimeMillis() - 7L * 86_400_000;
        try { for (OfflinePlayer o : Bukkit.getOfflinePlayers()) if (o.isOnline() || o.getLastSeen() > lim) n++; } catch (Throwable t) { n = Bukkit.getOnlinePlayers().size(); }
        visti7 = n;
    }

    private Dati prendi(Player p) {
        Dati d = dati.computeIfAbsent(p.getUniqueId(), u -> Dati.carica(cartella, u, tutte));
        if (!d.giorno.equals(oggi)) nuove(d);
        else for (int i = 0; i < 3; i++) if (d.voci[i] == null) { d.voci[i] = scegli(d, "FMD".charAt(i)); d.prima[i] = -1; d.sporco = true; }
        return d;
    }

    private void nuove(Dati d) {
        d.giorno = oggi; d.bonus = false;
        if (!d.ultimoCompleto.equals(ieri())) d.serie = 0;   // ha saltato un giorno
        Arrays.fill(d.voci, null);
        for (int i = 0; i < 3; i++) { d.voci[i] = scegli(d, "FMD".charAt(i)); d.prima[i] = -1; }
        d.salva(cartella, getLogger());
    }

    private String ieri() { return LocalDate.parse(oggi).minusDays(1).toString(); }

    private Dati.Voce scegli(Dati d, char livello) {
        List<Missione> l = new ArrayList<>();
        for (int giro = 0; giro < 2 && l.isEmpty(); giro++) for (Missione m : tutte.values()) {
            if (m.livello != livello || !possibile(m)) continue;
            if (giro == 0 && d.recenti.contains(m.id)) continue;
            boolean doppia = false;
            for (Dati.Voce v : d.voci) if (v != null && (v.m == m || v.m.tipo == m.tipo && v.m.cosa.equals(m.cosa))) doppia = true;
            if (!doppia) l.add(m);
        }
        if (l.isEmpty()) return null;
        Missione m = l.get(caso.nextInt(l.size()));
        d.recenti.addLast(m.id);
        while (d.recenti.size() > 45) d.recenti.removeFirst();   // circa 15 giorni senza ripetizioni
        Dati.Voce v = new Dati.Voce(); v.m = m; return v;
    }

    private boolean possibile(Missione m) {
        if (m.tipo == Missione.Tipo.DUELLO) return visti7 > m.quanti && Bukkit.getPluginManager().getPlugin("Duelli") != null;
        if (m.tipo == Missione.Tipo.PVP) return visti7 > m.quanti;
        return true;
    }

    // ================== PROGRESSI ==================

    private boolean conta(Player p) {
        return p != null && p.getGameMode() == GameMode.SURVIVAL && !MONDI_NO.contains(p.getWorld().getName());
    }

    private interface Filtro { boolean ok(Missione m); }

    private void avanza(Player p, Missione.Tipo t, long quanto, Filtro f) {
        if (quanto <= 0) return;
        Dati d = prendi(p);
        for (Dati.Voce v : d.voci) if (v != null && !v.pagata && v.m.tipo == t && f.ok(v.m)) aggiungi(p, d, v, quanto, true);
    }

    private void avanzaUnaVolta(Player p, Missione.Tipo t, UUID altro) {
        Dati d = prendi(p);
        for (Dati.Voce v : d.voci) if (v != null && !v.pagata && v.m.tipo == t && v.visti.add(altro.toString())) aggiungi(p, d, v, 1, true);
    }

    private void aggiungi(Player p, Dati d, Dati.Voce v, long quanto, boolean subito) {
        long prima = v.fatti;
        v.fatti = Math.min(v.m.quanti, v.fatti + quanto);
        d.sporco = true;
        if (v.fatti >= v.m.quanti) { paga(p, d, v); return; }
        long ora = System.currentTimeMillis();
        boolean scatto = prima * 10 / v.m.quanti != v.fatti * 10 / v.m.quanti;   // ogni 10%
        if (scatto || subito && ora - d.ultimaBarra > 700) {
            d.ultimaBarra = ora;
            try { p.sendActionBar(Component.text("§6✦ §f" + v.m.testo + " §8» " + v.m.colore() + num(v.fatti / v.m.diviso) + "§7/" + num(v.m.quanti / v.m.diviso))); } catch (Throwable ignored) { }
        }
    }

    private boolean dai(Player p, double q) {
        Economy e = eco();
        try { return e != null && e.depositPlayer(p, q).transactionSuccess(); } catch (Throwable t) { getLogger().warning("Premio non dato a " + p.getName() + ": " + t); return false; }
    }

    private void paga(Player p, Dati d, Dati.Voce v) {
        if (v.pagata) return;
        if (!dai(p, v.m.premio)) return;                 // riprova da solo ogni secondo
        v.pagata = true;
        d.salva(cartella, getLogger());
        p.sendMessage(P + "§a✔ " + v.m.testo + " §8» §a+" + soldi(v.m.premio));
        try { p.sendTitle("§a§lMISSIONE FATTA!", "§f" + v.m.testo + " §8» §a+" + soldi(v.m.premio), 5, 60, 15); } catch (Throwable ignored) { }
        try { p.playSound(p.getLocation(), "minecraft:ui.toast.challenge_complete", 0.8f, 1f); } catch (Throwable ignored) { }
        bonus(p, d);
    }

    private void bonus(Player p, Dati d) {
        if (d.bonus) return;
        for (Dati.Voce v : d.voci) if (v == null || !v.pagata) return;
        if (!dai(p, BONUS_GIORNO)) return;
        d.bonus = true;
        d.serie = d.ultimoCompleto.equals(ieri()) ? d.serie + 1 : 1;
        d.ultimoCompleto = oggi;
        boolean settimana = d.serie >= 7;
        if (settimana) d.serie = 0;
        d.salva(cartella, getLogger());
        p.sendMessage(P + "§6★ Tutte e 3 le missioni di oggi! §8» §a+" + soldi(BONUS_GIORNO));
        if (settimana && dai(p, BONUS_SETTIMANA)) {
            for (Player o : Bukkit.getOnlinePlayers()) o.sendMessage(P + "§6★★★ §f" + p.getName() + " §eha fatto tutte le missioni per 7 giorni di fila! §8» §a+" + soldi(BONUS_SETTIMANA));
        } else if (!settimana) p.sendMessage(P + "§7Giorni di fila: §e" + d.serie + "/7 §8(§7al 7° §a+" + soldi(BONUS_SETTIMANA) + "§8)");
    }

    private void ogniSecondo() {
        giri++;
        String g = LocalDate.now(ORA).toString();
        boolean cambio = !g.equals(oggi);
        if (cambio) { oggi = g; contaVisti(); }
        for (Player p : Bukkit.getOnlinePlayers()) {
            try {
                Dati d = prendi(p);
                if (cambio) { p.sendMessage(P + "§eSono uscite le missioni nuove! Scrivi §f/missioni"); d.prima[0] = d.prima[1] = d.prima[2] = -1; }
                controllaStat(p, d);
                for (Dati.Voce v : d.voci) if (v != null && !v.pagata && v.fatti >= v.m.quanti) paga(p, d, v);
                bonus(p, d);
                if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu m && giri % 5 == 0) riempi(m.inv, d);
            } catch (Throwable t) { if (giri % 60 == 0) getLogger().warning("Missioni di " + p.getName() + ": " + t); }
        }
        duelli();
        if (giri % 60 == 0) { for (Dati d : dati.values()) if (d.sporco) d.salva(cartella, getLogger()); salvaDebris(); }
    }

    /** missioni che leggono le statistiche del gioco (distanze, oggetti creati, scambi) e il tempo giocato */
    private void controllaStat(Player p, Dati d) {
        boolean ok = conta(p);
        Location l = p.getLocation();
        long ora = System.currentTimeMillis();
        if (l.getYaw() != d.yaw || l.getPitch() != d.pitch) { d.yaw = l.getYaw(); d.pitch = l.getPitch(); d.ultimoMovimento = ora; }
        for (int i = 0; i < 3; i++) {
            Dati.Voce v = d.voci[i];
            if (v == null || v.pagata) continue;
            if (v.m.tipo == Missione.Tipo.GIOCA) { if (ok && ora - d.ultimoMovimento < 60_000) aggiungi(p, d, v, 1, false); continue; }
            long tot = 0;
            if (v.m.tipo == Missione.Tipo.STAT) for (Statistic s : v.m.statistiche) tot += p.getStatistic(s);
            else if (v.m.tipo == Missione.Tipo.CREA) for (Material m : v.m.materiali) tot += p.getStatistic(Statistic.CRAFT_ITEM, m);
            else continue;
            long delta = d.prima[i] < 0 ? 0 : tot - d.prima[i];
            d.prima[i] = tot;
            if (delta > 0 && ok) aggiungi(p, d, v, delta, v.m.diviso == 1);
        }
    }

    // ---------- duelli vinti: si leggono dalle statistiche di Duelli ----------

    private final Map<UUID, int[]> duelPrima = new HashMap<>();
    private Field cVinte, cPerse, cDati, cStat;

    private void duelli() {
        try {
            Plugin pl = Bukkit.getPluginManager().getPlugin("Duelli");
            if (pl == null || !pl.isEnabled()) return;
            if (cStat == null || cStat.getDeclaringClass() != pl.getClass()) { cStat = pl.getClass().getDeclaredField("statistiche"); cStat.setAccessible(true); cDati = null; }
            Object st = cStat.get(pl);
            if (st == null) return;
            if (cDati == null) { cDati = st.getClass().getDeclaredField("dati"); cDati.setAccessible(true); cVinte = null; }
            Map<?, ?> righe = (Map<?, ?>) cDati.get(st);
            List<Player> vinto = new ArrayList<>(), perso = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                Object r = righe.get(p.getUniqueId());
                int[] ora = {0, 0};
                if (r != null) {
                    if (cVinte == null) { cVinte = r.getClass().getField("vinte"); cPerse = r.getClass().getField("perse"); cVinte.setAccessible(true); cPerse.setAccessible(true); }
                    ora[0] = cVinte.getInt(r); ora[1] = cPerse.getInt(r);
                }
                int[] pr = duelPrima.put(p.getUniqueId(), ora);
                if (pr == null) continue;
                if (ora[0] > pr[0]) vinto.add(p);
                if (ora[1] > pr[1]) perso.add(p);
            }
            // vale solo se e' chiaro chi ha perso contro chi
            if (vinto.size() == 1) for (Player x : perso) if (!stessoIp(vinto.get(0), x)) avanzaUnaVolta(vinto.get(0), Missione.Tipo.DUELLO, x.getUniqueId());
        } catch (Throwable t) { if (giri % 600 == 1) getLogger().warning("Duelli non leggibile: " + t); }
    }

    private static boolean stessoIp(Player a, Player b) {
        try { return a.getAddress().getAddress().equals(b.getAddress().getAddress()); } catch (Throwable t) { return false; }
    }

    /** chiamato dal Negozio quando un giocatore vende */
    public void venduto(Player p, double soldi) {
        if (p != null && soldi > 0) avanza(p, Missione.Tipo.VENDI, (long) soldi, m -> true);
    }

    // ================== EVENTI ==================

    private static String chiave(Block b) { return b.getWorld().getName() + "," + b.getX() + "," + b.getY() + "," + b.getZ(); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPiazza(BlockPlaceEvent e) {
        Block b = e.getBlock();
        if (MONDI_NO.contains(b.getWorld().getName())) return;
        String n = b.getType().name().toLowerCase(Locale.ROOT);
        if (n.equals("ancient_debris")) { debris.add(chiave(b)); debrisSporco = true; return; }
        if (b.getBlockData() instanceof Ageable && !n.equals("sugar_cane")) return;   // le colture valgono quando sono mature
        piazzati.put(chiave(b), true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRompi(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        String n = b.getType().name().toLowerCase(Locale.ROOT), k = chiave(b);
        boolean messo = piazzati.remove(k) != null;
        if (debris.remove(k)) { messo = true; debrisSporco = true; }
        if (!conta(p)) return;
        if (!n.equals("sugar_cane") && b.getBlockData() instanceof Ageable a) {
            if (a.getAge() >= a.getMaximumAge() && COLTURE.contains(n)) avanza(p, Missione.Tipo.RACCOLTO, 1, m -> m.vale(n));
            return;
        }
        if (n.equals("sugar_cane")) {
            // rompendo in basso cade tutta la canna
            long tot = messo ? 0 : 1;
            for (int i = 1; i < 6; i++) {
                Block su = b.getWorld().getBlockAt(b.getX(), b.getY() + i, b.getZ());
                if (su.getType() != b.getType()) break;
                if (piazzati.remove(chiave(su)) == null) tot++;
            }
            avanza(p, Missione.Tipo.ROMPI, tot, m -> m.vale(n));
            return;
        }
        if (messo) return;
        if (n.endsWith("_ore") && velluto(p)) return;   // il minerale si potrebbe rimettere e rompere di nuovo
        avanza(p, Missione.Tipo.ROMPI, 1, m -> m.vale(n));
    }

    private static final Set<String> COLTURE = Set.of("wheat", "carrots", "potatoes", "beetroots", "nether_wart", "cocoa", "torchflower_crop", "pitcher_crop");

    private static boolean velluto(Player p) {
        try {
            for (org.bukkit.enchantments.Enchantment x : p.getInventory().getItemInMainHand().getEnchantments().keySet()) {
                String n;
                try { n = String.valueOf(x.getKey()); } catch (Throwable t) { n = String.valueOf(x); }
                if (n.contains("silk_touch")) return true;
            }
        } catch (Throwable ignored) { }
        return false;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMorte(EntityDeathEvent e) {
        LivingEntity m = e.getEntity();
        Player p = m.getKiller();
        if (p == null || p == m || !conta(p)) return;
        if (m instanceof Player altro) { if (!stessoIp(p, altro)) avanzaUnaVolta(p, Missione.Tipo.PVP, altro.getUniqueId()); return; }
        String n = m.getType().name().toLowerCase(Locale.ROOT);
        boolean cattivo = m instanceof Enemy;
        avanza(p, Missione.Tipo.MOB, 1, x -> x.cosa.contains(n) || cattivo && x.cosa.contains("OSTILI"));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPesca(PlayerFishEvent e) {
        if (e.getState() != PlayerFishEvent.State.CAUGHT_FISH || !conta(e.getPlayer())) return;
        String n = e.getCaught() instanceof Item i ? i.getItemStack().getType().name().toLowerCase(Locale.ROOT) : "";
        avanza(e.getPlayer(), Missione.Tipo.PESCA, 1, m -> m.vale(n));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onFornace(FurnaceExtractEvent e) {
        if (conta(e.getPlayer())) avanza(e.getPlayer(), Missione.Tipo.CUOCI, e.getItemAmount(), m -> m.materiali.contains(e.getItemType()));
    }

    @EventHandler public void onEntra(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        dati.remove(p.getUniqueId());
        prendi(p);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline()) return;
            int n = 0; for (Dati.Voce v : prendi(p).voci) if (v != null && !v.pagata) n++;
            if (n > 0) p.sendMessage(P + "§eHai §f" + n + " §emission" + (n == 1 ? "e" : "i") + " da fare oggi. Scrivi §f/missioni");
        }, 100L);
    }

    @EventHandler(priority = EventPriority.MONITOR) public void onEsce(PlayerQuitEvent e) {
        Dati d = dati.get(e.getPlayer().getUniqueId());
        if (d == null) return;
        try { controllaStat(e.getPlayer(), d); } catch (Throwable ignored) { }
        d.salva(cartella, getLogger());
        dati.remove(e.getPlayer().getUniqueId()); duelPrima.remove(e.getPlayer().getUniqueId());
    }

    // ================== MENU ==================

    static final class Menu implements InventoryHolder { Inventory inv; @Override public Inventory getInventory() { return inv; } }

    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Solo in gioco."); return true; }
        Menu m = new Menu();
        m.inv = Bukkit.createInventory(m, 27, Component.text("§8Missioni di oggi"));
        riempi(m.inv, prendi(p));
        p.openInventory(m.inv);
        return true;
    }

    @EventHandler public void onClick(InventoryClickEvent e) { if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true); }
    @EventHandler public void onTrascina(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true); }

    private void riempi(Inventory inv, Dati d) {
        ItemStack vetro = ogg("gray_stained_glass_pane", "§r", List.of());
        for (int i = 0; i < 27; i++) inv.setItem(i, vetro);
        int fatte = 0;
        for (int i = 0; i < 3; i++) {
            Dati.Voce v = d.voci[i];
            if (v == null) continue;
            if (v.pagata) fatte++;
            List<String> r = new ArrayList<>();
            r.add(v.m.nomeLivello()); r.add("");
            if (v.pagata) r.add("§a✔ Fatta! Soldi già ricevuti");
            else {
                r.add(barra(v.fatti, v.m.quanti));
                r.add("§f" + num(v.fatti / v.m.diviso) + "§7/" + num(v.m.quanti / v.m.diviso) + (v.m.tipo == Missione.Tipo.GIOCA ? " minuti" : v.m.diviso == 100 ? " blocchi" : ""));
                if (v.m.nota() != null) r.add("§8" + v.m.nota());
            }
            r.add(""); r.add("§7Premio: §a" + soldi(v.m.premio));
            inv.setItem(11 + i * 2, ogg(v.pagata ? "lime_dye" : v.m.icona, v.m.colore() + "§l" + v.m.testo, r));
        }
        long min = Duration.between(ZonedDateTime.now(ORA), LocalDate.now(ORA).plusDays(1).atStartOfDay(ORA)).toMinutes();
        inv.setItem(22, ogg("chest", "§6§lBonus", List.of(
            "§7Tutte e 3 oggi: §a+" + soldi(BONUS_GIORNO) + (d.bonus ? " §a✔" : " §8(" + fatte + "/3)"),
            "§77 giorni di fila: §a+" + soldi(BONUS_SETTIMANA) + " §8(" + d.serie + "/7)", "",
            "§7Missioni nuove tra §f" + min / 60 + "h " + min % 60 + "m")));
    }

    private static String barra(long a, long b) {
        int n = (int) (a * 20 / Math.max(1, b));
        return "§a" + "|".repeat(n) + "§8" + "|".repeat(20 - n) + " §7" + a * 100 / Math.max(1, b) + "%";
    }

    private static ItemStack ogg(String mat, String nome, List<String> righe) {
        Material m = Material.matchMaterial(mat);
        if (m == null) m = Material.matchMaterial("paper");
        ItemStack i = new ItemStack(m, 1);
        ItemMeta im = i.getItemMeta();
        if (im != null) {
            im.displayName(Component.text(nome).decoration(TextDecoration.ITALIC, false));
            List<Component> l = new ArrayList<>();
            for (String s : righe) l.add(Component.text(s).decoration(TextDecoration.ITALIC, false));
            im.lore(l);
            i.setItemMeta(im);
        }
        return i;
    }

    static String num(long n) { return String.format(Locale.ITALY, "%,d", n); }
    static String soldi(double v) {
        if (v >= 1_000_000) { String s = String.format(Locale.ROOT, "%.1f", v / 1e6); return (s.endsWith(".0") ? s.substring(0, s.length() - 2) : s) + "m$"; }
        return (long) (v / 1000) + "k$";
    }
}
