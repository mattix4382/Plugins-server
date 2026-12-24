package it.eclipse;

import net.kyori.adventure.text.Component;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.*;
import java.lang.reflect.*;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.time.*;
import java.time.temporal.*;
import java.util.*;

public class Eclipse extends JavaPlugin implements Listener {

    static final String CF = "§e§lCOINFLIP §8» §7", CO = "§a§lCOUPON §8» §7", SH = "§d§lSHARDS §8» §7", K = "§c§l☠ §7";
    static final ZoneId ORA = ZoneId.of("Europe/Rome");
    private static final Set<String> CAPI = Set.of("Mattix4382", "_D4NYY_");
    private static final double[] PREMI = {5_000_000, 3_000_000, 1_000_000};
    private static final int MINIMO_UCCISIONI = 5, SHARD_UCCISIONE = 30;
    private static final double MINIMO = 1000, PREMIO_PAROLA = 100_000, TASSA = 0.10;

    private final SecureRandom caso = new SecureRandom();
    private Economy eco;
    private Dati dati;
    private Scambi scambi;
    private NamespacedKey chiaveCoupon;
    private File fileCoupon, fileFlip;
    private final Map<String, Double> coupon = new HashMap<>();
    /** testa o croce aperti: chi -> quanto (i soldi sono gia' stati tolti) */
    private final Map<UUID, Double> flip = new LinkedHashMap<>();
    private final Map<UUID, Long> colpi = new HashMap<>();
    private final Map<UUID, float[]> sguardo = new HashMap<>();
    private final Map<UUID, Long> mosso = new HashMap<>();
    private final Map<String, Long> ultimaUccisione = new HashMap<>();

    @Override public void onEnable() {
        getDataFolder().mkdirs();
        dati = new Dati(getDataFolder());
        chiaveCoupon = new NamespacedKey(this, "coupon");
        fileCoupon = new File(getDataFolder(), "coupon.properties");
        fileFlip = new File(getDataFolder(), "coinflip.properties");
        Properties c = U.carica(fileCoupon);
        for (String k : c.stringPropertyNames()) try { coupon.put(k, Double.parseDouble(c.getProperty(k))); } catch (NumberFormatException ignored) { }
        File neg = new File(getDataFolder(), "shards-negozio.txt");
        if (vuoto(neg)) try (InputStream in = getClass().getResourceAsStream("/shards-negozio.txt")) { Files.copy(in, neg.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); } catch (Exception e) { getLogger().warning("shards-negozio.txt: " + e); }
        scambi = new Scambi(this);
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getPluginManager().registerEvents(scambi, this);
        // server spento male con coinflip aperti: i soldi tornano a chi li aveva messi
        Bukkit.getScheduler().runTaskLater(this, () -> {
            Properties f = U.carica(fileFlip);
            if (f.isEmpty() || eco() == null) return;
            for (String k : f.stringPropertyNames()) try { dai(Bukkit.getOfflinePlayer(UUID.fromString(k)), Double.parseDouble(f.getProperty(k))); } catch (Exception ignored) { }
            salvaFlip();
        }, 100L);
        Bukkit.getScheduler().runTaskTimer(this, this::ogniMinuto, 1200L, 1200L);
        Bukkit.getScheduler().runTaskTimer(this, this::guardaSguardi, 100L, 100L);
        Bukkit.getScheduler().runTaskTimer(this, this::nuovaParola, 20L * 60 * 20, 20L * 60 * 20);
    }

    @Override public void onDisable() {
        if (scambi != null) scambi.annullaTutti();
        for (Player p : Bukkit.getOnlinePlayers()) if (p.getOpenInventory().getTopInventory().getHolder() instanceof U.Menu) p.closeInventory();
        for (Map.Entry<UUID, Double> f : flip.entrySet()) dai(Bukkit.getOfflinePlayer(f.getKey()), f.getValue());
        flip.clear(); salvaFlip();
        if (dati != null) dati.salva();
    }

    // ================== SOLDI ==================

    private Economy eco() {
        if (eco == null) {
            RegisteredServiceProvider<Economy> r = Bukkit.getServicesManager().getRegistration(Economy.class);
            if (r != null) eco = r.getProvider();
        }
        return eco;
    }
    boolean haSoldi(Player p, double q) { return eco() != null && eco.has(p, q); }
    boolean togli(Player p, double q) { try { return haSoldi(p, q) && eco.withdrawPlayer(p, q).transactionSuccess(); } catch (Throwable t) { return false; } }
    boolean dai(OfflinePlayer p, double q) {
        try { return eco() != null && eco.depositPlayer(p, q).transactionSuccess(); }
        catch (Throwable t) { getLogger().warning("Soldi non dati a " + p.getName() + " (" + q + "): " + t); return false; }
    }
    /** la stessa tassa di /pay, ai due proprietari */
    void tassa(double q) { for (String n : CAPI) dai(Bukkit.getOfflinePlayer(n), q / CAPI.size()); }

    boolean escluso(Player p) { String m = p.getWorld().getName(); return m.equals("duelli") || m.equals("afk"); }
    boolean combatte(Player p) { return System.currentTimeMillis() - colpi.getOrDefault(p.getUniqueId(), 0L) < 15_000; }

    static Component tasto(String testo, String comando) {
        Component c = Component.text(testo);
        try {
            Class<?> ce = Class.forName("net.kyori.adventure.text.event.ClickEvent");
            Object ev = ce.getMethod("runCommand", String.class).invoke(null, comando);
            if (Component.class.getMethod("clickEvent", ce).invoke(c, ev) instanceof Component r) return r;
        } catch (Throwable ignored) { }
        return c;
    }

    // ================== COMANDI ==================

    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Solo in gioco."); return true; }
        switch (c.getName().toLowerCase(Locale.ROOT)) {
            case "baltop" -> baltop(p, 0);
            case "shards" -> shards(p, a);
            case "coupon" -> creaCoupon(p, a);
            case "coinflip" -> coinflip(p, a);
            case "trade" -> scambi.comando(p, a);
            case "stats" -> stats(p, a);
            case "topkill" -> topkill(p);
            default -> { }
        }
        return true;
    }

    /** /baltop e' anche di Essentials: vince sempre il nostro */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onComando(PlayerCommandPreprocessEvent e) {
        String c = e.getMessage().split(" ")[0].toLowerCase(Locale.ROOT);
        if (!Set.of("/baltop", "/balancetop", "/ebaltop", "/ebalancetop", "/essentials:baltop", "/essentials:balancetop").contains(c)) return;
        if (e.getPlayer().getWorld().getName().equals("duelli")) return;
        e.setCancelled(true);
        baltop(e.getPlayer(), 0);
    }

    @Override public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length != 1 && !(c.getName().equals("trade") && a.length == 2)) return out;
        String x = a[a.length - 1].toLowerCase(Locale.ROOT);
        List<String> t = switch (c.getName()) {
            case "coupon" -> List.of("10k", "100k", "1m");
            case "coinflip" -> List.of("10k", "100k", "1m", "annulla");
            case "shards" -> List.of("negozio", "top");
            case "trade", "stats" -> { List<String> n = new ArrayList<>(); if (c.getName().equals("trade") && a.length == 1) n.add("accetta"); for (Player o : Bukkit.getOnlinePlayers()) if (o != s) n.add(o.getName()); yield n; }
            default -> List.of();
        };
        for (String y : t) if (y.toLowerCase(Locale.ROOT).startsWith(x)) out.add(y);
        return out;
    }

    // ================== BALTOP ==================

    private record Ricco(UUID id, String nome, double soldi) { }
    private volatile List<Ricco> ricchi = List.of();
    private volatile long ricchiQuando;

    private void baltop(Player p, int pagina) {
        if (eco() == null) { p.sendMessage("§cIl sistema dei soldi non è disponibile."); return; }
        if (System.currentTimeMillis() - ricchiQuando < 60_000) { mostraRicchi(p, pagina); return; }
        p.sendMessage("§7Conto i soldi di tutti...");
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            List<Ricco> l = new ArrayList<>();
            for (OfflinePlayer o : Bukkit.getOfflinePlayers()) try {
                double v = eco.getBalance(o);
                if (o.getName() != null && v > 0) l.add(new Ricco(o.getUniqueId(), o.getName(), v));
            } catch (Throwable ignored) { }
            l.sort((x, y) -> Double.compare(y.soldi(), x.soldi()));
            if (!isEnabled()) return;
            Bukkit.getScheduler().runTask(this, () -> { ricchi = l; ricchiQuando = System.currentTimeMillis(); if (p.isOnline()) mostraRicchi(p, pagina); });
        });
    }

    private void mostraRicchi(Player p, int pag) {
        List<Ricco> l = ricchi;
        int pagine = Math.max(1, (l.size() + 44) / 45), n = Math.max(0, Math.min(pag, pagine - 1));
        U.Menu m = new U.Menu(54, "§8Più ricchi (" + (n + 1) + "/" + pagine + ")");
        for (int i = 0; i < 45 && n * 45 + i < l.size(); i++) {
            Ricco r = l.get(n * 45 + i); int pos = n * 45 + i + 1;
            m.metti(i, U.testa(Bukkit.getOfflinePlayer(r.id()), (pos == 1 ? "§6§l" : pos == 2 ? "§f§l" : pos == 3 ? "§c§l" : "§e") + "#" + pos + " " + r.nome(), "§7Soldi: §a" + U.soldi(r.soldi()), "", "§8Clic: statistiche"),
                q -> stats(q, new String[]{r.nome()}));
        }
        double tot = 0; int mio = 0;
        for (int i = 0; i < l.size(); i++) { tot += l.get(i).soldi(); if (l.get(i).id().equals(p.getUniqueId())) mio = i + 1; }
        if (n > 0) m.metti(45, U.ogg("arrow", 1, "§fIndietro"), q -> mostraRicchi(q, n - 1));
        if (n < pagine - 1) m.metti(53, U.ogg("arrow", 1, "§fAvanti"), q -> mostraRicchi(q, n + 1));
        m.metti(49, U.ogg("gold_block", 1, "§6§lTu: " + (mio == 0 ? "fuori classifica" : "#" + mio), "§7Soldi: §a" + U.soldi(eco.getBalance(p)), "§7Soldi di tutti: §a" + U.soldi(tot)), null);
        p.openInventory(m.inv);
    }

    @EventHandler public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof U.Menu m)) return;
        e.setCancelled(true);
        var az = m.azioni.get(e.getRawSlot());
        if (az != null && e.getWhoClicked() instanceof Player p) Bukkit.getScheduler().runTask(this, () -> { if (p.isOnline() && p.getOpenInventory().getTopInventory().getHolder() == m) az.accept(p); });
    }
    @EventHandler public void onTrascina(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof U.Menu) e.setCancelled(true); }

    // ================== SHARDS ==================

    private static boolean vuoto(File f) {
        try { for (String r : Files.readAllLines(f.toPath())) if (!r.isBlank() && !r.trim().startsWith("#")) return false; } catch (IOException ignored) { }
        return true;
    }

    /** per la tabella a destra e il tab (li legge il plugin Comandi, anche da un altro thread) */
    public long shardsDi(UUID u) { Dati.G g = dati.tutti.get(u); return g == null ? 0 : g.shards; }

    private void shards(Player p, String[] a) {
        Dati.G io = dati.di(p.getUniqueId(), p.getName());
        String sub = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("negozio") || sub.equals("shop")) { negozioShards(p); return; }
        if (sub.equals("top")) {
            List<Dati.G> l = new ArrayList<>(dati.tutti.values()); l.sort((x, y) -> Long.compare(y.shards, x.shards));
            p.sendMessage("§d§lTOP SHARDS");
            for (int i = 0; i < Math.min(10, l.size()); i++) if (l.get(i).shards > 0) p.sendMessage("§7#" + (i + 1) + " §f" + l.get(i).nome + " §7- §d" + l.get(i).shards);
            return;
        }
        if (sub.equals("dai") && CAPI.contains(p.getName())) {
            Player t = a.length < 3 ? null : Bukkit.getPlayerExact(a[1]);
            long q; try { q = Long.parseLong(a[2]); } catch (Exception e) { q = 0; }
            if (t == null || q == 0 || Math.abs(q) > 1_000_000_000L) { p.sendMessage(SH + "Uso: §f/shards dai <giocatore> <quante>"); return; }
            Dati.G g = dati.di(t.getUniqueId(), t.getName());
            g.shards = Math.max(0, g.shards + q); dati.salva();
            p.sendMessage(SH + "§f" + t.getName() + " §7ora ha §d" + g.shards + " shards§7.");
            return;
        }
        p.sendMessage(SH + "Hai §d§l" + io.shards + " §7shards. Ne prendi §f1 al minuto §7giocando (non AFK) e §f" + SHARD_UCCISIONE + " §7per ogni uccisione.");
        p.sendMessage(tasto("   §d§l[APRI IL NEGOZIO]", "/shards negozio"));
    }

    private void negozioShards(Player p) {
        Dati.G io = dati.di(p.getUniqueId(), p.getName());
        U.Menu m = new U.Menu(54, "§8Negozio shards");
        int n = 0;
        try {
            for (String r : Files.readAllLines(new File(getDataFolder(), "shards-negozio.txt").toPath())) {
                if (r.isBlank() || r.trim().startsWith("#") || n >= 45) continue;
                String[] c = r.split("\\|", -1);
                if (c.length < 4) continue;
                String mat = c[0].trim(), nome = c[3].trim(), cmd = c.length > 4 ? c[4].trim() : "";
                int q = Integer.parseInt(c[1].trim()); long pr = Long.parseLong(c[2].trim());
                if (q < 1 || pr < 1 || Material.matchMaterial(mat) == null) continue;
                m.metti(n++, U.ogg(mat, Math.min(q, 64), "§d§l" + nome, "§7Prezzo: §d" + pr + " shards", io.shards >= pr ? "§aClic per comprare" : "§cTi mancano " + (pr - io.shards) + " shards"), x -> compraShards(x, mat, q, pr, nome, cmd));
            }
        } catch (Exception e) { getLogger().warning("shards-negozio.txt: " + e); }
        if (n == 0) m.metti(22, U.ogg("clock", 1, "§d§lPresto in arrivo", "§7Intanto metti da parte le shards!"), null);
        m.metti(49, U.ogg("amethyst_shard", 1, "§d§lHai " + io.shards + " shards"), null);
        p.openInventory(m.inv);
    }

    private void compraShards(Player p, String mat, int q, long prezzo, String nome, String cmd) {
        Dati.G g = dati.di(p.getUniqueId(), p.getName());
        if (g.shards < prezzo) { p.sendMessage(SH + "§cNon hai abbastanza shards."); return; }
        Material x = Material.matchMaterial(mat);
        int ms = Math.max(1, x.getMaxStackSize());
        if (U.liberi(p) < Math.max(1, (q + ms - 1) / ms)) { p.sendMessage(SH + "§cFai spazio nell'inventario."); return; }
        g.shards -= prezzo; dati.salva();
        if (!cmd.isEmpty()) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%p", p.getName()));
        else for (int r = q; r > 0; r -= ms) U.dai(p, new ItemStack(x, Math.min(ms, r)));
        p.sendMessage(SH + "§aHai comprato §f" + nome + " §aper §d" + prezzo + " shards§a.");
        U.suono(p, "minecraft:entity.experience_orb.pickup", 1f);
        negozioShards(p);
    }

    // ================== COUPON ==================

    private void salvaCoupon() { Properties p = new Properties(); coupon.forEach((k, v) -> p.setProperty(k, String.valueOf(v))); U.salva(fileCoupon, p); }

    private void creaCoupon(Player p, String[] a) {
        double v = a.length == 0 ? -1 : U.leggi(a[0]);
        if (v < MINIMO) { p.sendMessage(CO + "Uso: §f/coupon <soldi>§7, minimo 1k. Esempio: §f/coupon 1m §8(+10% di tassa, come /pay)"); return; }
        if (escluso(p)) { p.sendMessage(CO + "§cQui non puoi."); return; }
        if (U.liberi(p) == 0) { p.sendMessage(CO + "§cInventario pieno."); return; }
        if (!togli(p, v * (1 + TASSA))) { p.sendMessage(CO + "§cTi servono §f" + U.soldi(v * (1 + TASSA)) + " §c(" + U.soldi(v) + " + 10% di tassa)."); return; }
        String id = UUID.randomUUID().toString();
        coupon.put(id, v); salvaCoupon(); tassa(v * TASSA);
        ItemStack i = U.ogg("paper", 1, "§a§lCoupon (" + U.soldi(v) + ")", "§7Vale §a" + U.soldi(v), "§7Fatto da §f" + p.getName(), "", "§eClic destro per riscattarlo", "§8Chi lo ha in mano lo può usare!");
        ItemMeta m = i.getItemMeta();
        m.getPersistentDataContainer().set(chiaveCoupon, PersistentDataType.STRING, id);
        i.setItemMeta(m);
        U.dai(p, i);
        p.sendMessage(CO + "§aHai creato un coupon da §f" + U.soldi(v) + "§a. §7Tassa: §c" + U.soldi(v * TASSA));
    }

    private String idCoupon(ItemStack i) {
        if (i == null || i.getType().isAir() || !i.getType().name().equals("PAPER")) return null;
        ItemMeta m = i.getItemMeta();
        return m == null ? null : m.getPersistentDataContainer().get(chiaveCoupon, PersistentDataType.STRING);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUsa(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        ItemStack i = p.getInventory().getItemInMainHand();
        String id = idCoupon(i);
        if (id == null) return;
        e.setCancelled(true);
        if (eco() == null) { p.sendMessage(CO + "§cIl sistema dei soldi non è disponibile."); return; }
        Double v = coupon.remove(id);                      // ogni coupon vale una volta sola, anche se copiato
        p.getInventory().setItemInMainHand(null);
        if (v == null) { p.sendMessage(CO + "§cQuesto coupon è già stato usato."); return; }
        if (!dai(p, v)) { coupon.put(id, v); p.getInventory().setItemInMainHand(i); p.sendMessage(CO + "§cNon riuscito, riprova."); return; }
        salvaCoupon();
        p.sendMessage(CO + "§aHai riscattato §f" + U.soldi(v) + "§a!");
        U.suono(p, "minecraft:entity.player.levelup", 1.3f);
    }

    /** un coupon non si puo consumare per sbaglio in una ricetta */
    @EventHandler public void onRicetta(PrepareItemCraftEvent e) {
        for (ItemStack i : e.getInventory().getMatrix()) if (idCoupon(i) != null) { e.getInventory().setResult(null); return; }
    }

    // ================== COINFLIP ==================

    private void salvaFlip() { Properties p = new Properties(); flip.forEach((k, v) -> p.setProperty(k.toString(), String.valueOf(v))); U.salva(fileFlip, p); }

    private void coinflip(Player p, String[] a) {
        if (a.length == 0) { menuFlip(p); return; }
        if (a[0].equalsIgnoreCase("annulla")) {
            if (!rimborsa(p)) p.sendMessage(CF + "§cNon hai un coinflip aperto."); else p.sendMessage(CF + "Annullato, soldi ridati.");
            return;
        }
        double v = U.leggi(a[0]);
        if (v < MINIMO) { p.sendMessage(CF + "Uso: §f/coinflip <soldi>§7, minimo 1k. Con §f/coinflip §7vedi quelli aperti."); return; }
        if (flip.containsKey(p.getUniqueId())) { p.sendMessage(CF + "§cNe hai già uno aperto. §f/coinflip annulla"); return; }
        if (!togli(p, v)) { p.sendMessage(CF + "§cNon hai abbastanza soldi."); return; }
        flip.put(p.getUniqueId(), v); salvaFlip();
        for (Player o : Bukkit.getOnlinePlayers()) o.sendMessage(Component.text(CF + "§f" + p.getName() + " §7gioca §a" + U.soldi(v) + "§7. Chi vince prende §a" + U.soldi(v * 2) + "§7! ").append(tasto("§e§l[GIOCA]", "/coinflip")));
    }

    private boolean rimborsa(Player p) {
        Double v = flip.remove(p.getUniqueId());
        if (v == null) return false;
        dai(p, v); salvaFlip();
        return true;
    }

    private void menuFlip(Player p) {
        U.Menu m = new U.Menu(54, "§8Coinflip aperti");
        int n = 0;
        for (Map.Entry<UUID, Double> f : flip.entrySet()) {
            if (n >= 45) break;
            OfflinePlayer o = Bukkit.getOfflinePlayer(f.getKey());
            boolean mio = f.getKey().equals(p.getUniqueId()); double v = f.getValue();
            m.metti(n++, U.testa(o, "§e§l" + o.getName(), "§7Scommessa: §a" + U.soldi(v), "§7Chi vince prende: §a" + U.soldi(v * 2), "", mio ? "§cClic per annullare" : "§aClic per giocare (50%)"),
                q -> { if (mio) { if (rimborsa(q)) q.sendMessage(CF + "Annullato, soldi ridati."); q.closeInventory(); } else gioca(q, f.getKey(), v); });
        }
        if (n == 0) m.metti(22, U.ogg("sunflower", 1, "§e§lNessun coinflip aperto", "§7Aprine uno con §f/coinflip <soldi>"), null);
        p.openInventory(m.inv);
    }

    private void gioca(Player p, UUID altro, double v) {
        p.closeInventory();
        Player o = Bukkit.getPlayer(altro);
        Double ora = flip.get(altro);
        if (o == null || ora == null || ora != v) { p.sendMessage(CF + "§cQuesto coinflip non c'è più."); return; }
        if (!togli(p, v)) { p.sendMessage(CF + "§cNon hai abbastanza soldi: servono §f" + U.soldi(v)); return; }
        boolean vinceP = caso.nextBoolean();
        Player w = vinceP ? p : o, l = vinceP ? o : p;
        flip.remove(altro);
        dai(w, v * 2);                                    // pagato subito: anche se il server cade i soldi ci sono
        salvaFlip();
        int[] t = {0};
        org.bukkit.scheduler.BukkitTask[] giro = new org.bukkit.scheduler.BukkitTask[1];
        giro[0] = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (t[0]++ < 10) {
                String n = t[0] % 2 == 0 ? p.getName() : o.getName();
                for (Player q : new Player[]{p, o}) if (q.isOnline()) { q.sendTitle("§e§l" + n, "§7" + U.soldi(v * 2) + " in palio", 0, 12, 0); U.suono(q, "minecraft:block.note_block.hat", 0.8f + t[0] * 0.1f); }
                return;
            }
            giro[0].cancel();
            if (w.isOnline()) { w.sendTitle("§a§lHAI VINTO!", "§a+" + U.soldi(v), 0, 50, 10); U.suono(w, "minecraft:entity.player.levelup", 1f); }
            if (l.isOnline()) { l.sendTitle("§c§lHAI PERSO", "§c-" + U.soldi(v), 0, 50, 10); U.suono(l, "minecraft:entity.villager.no", 1f); }
            U.tutti(CF + "§f" + w.getName() + " §7ha battuto §f" + l.getName() + " §7e vince §a" + U.soldi(v * 2) + "§7!");
        }, 0L, 5L);
    }

    // ================== UCCISIONI ==================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onColpo(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v)) return;
        Player k = e.getDamager() instanceof Player q ? q : e.getDamager() instanceof Projectile f && f.getShooter() instanceof Player q2 ? q2 : null;
        if (k == null || k.getUniqueId().equals(v.getUniqueId())) return;
        long ora = System.currentTimeMillis();
        colpi.put(v.getUniqueId(), ora); colpi.put(k.getUniqueId(), ora);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMorte(PlayerDeathEvent e) {
        Player m = e.getEntity();
        if (escluso(m)) return;
        Dati.G gm = dati.di(m.getUniqueId(), m.getName());
        int persa = gm.serie;
        gm.morti++; gm.serie = 0; dati.sporco = true;
        Player k = m.getKiller();
        if (k == null || k.getUniqueId().equals(m.getUniqueId()) || U.stessoIp(k, m)) return;
        // la stessa persona vale una volta ogni 15 minuti: niente uccisioni regalate
        long ora = System.currentTimeMillis();
        String coppia = k.getUniqueId() + ">" + m.getUniqueId();
        ultimaUccisione.values().removeIf(t -> ora - t > 900_000);
        if (ultimaUccisione.putIfAbsent(coppia, ora) != null) { k.sendMessage(K + "§8Hai già ucciso " + m.getName() + " da poco: questa non conta."); return; }
        Dati.G g = dati.di(k.getUniqueId(), k.getName());
        g.uccisioni++; g.settimana++; g.serie++; g.shards += SHARD_UCCISIONE;
        if (g.serie > g.migliore) g.migliore = g.serie;
        k.sendMessage(SH + "§d+" + SHARD_UCCISIONE + " §7per aver ucciso §f" + m.getName());
        if (persa >= 5) U.tutti(K + "§f" + k.getName() + " §7ha fermato §f" + m.getName() + " §7che era a §c" + persa + " uccisioni di fila§7!");
        int s = g.serie;
        if (s == 5 || s % 10 == 0) {
            double taglia = s == 5 ? 250_000 : s == 10 ? 500_000 : 1_000_000;
            U.tutti(K + "§c§l" + k.getName() + " §7è a §c§l" + s + " UCCISIONI DI FILA§7!");
            for (Player o : Bukkit.getOnlinePlayers()) U.suono(o, "minecraft:entity.wither.spawn", 1.6f);
            taglia(k, taglia);
        }
    }

    private void taglia(Player p, double q) {
        try {
            Plugin b = Bukkit.getPluginManager().getPlugin("Bounty");
            if (b != null) b.getClass().getMethod("tagliaServer", Player.class, double.class).invoke(b, p, q);
        } catch (Throwable t) { getLogger().warning("Taglia automatica non messa: " + t); }
    }

    // ---------- classifica della settimana ----------

    private static String settimana() { return LocalDate.now(ORA).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString(); }

    private List<Map.Entry<UUID, Dati.G>> classifica() {
        List<Map.Entry<UUID, Dati.G>> l = new ArrayList<>(dati.tutti.entrySet());
        l.removeIf(e -> e.getValue().settimana <= 0);
        l.sort((x, y) -> y.getValue().settimana - x.getValue().settimana);
        return l;
    }

    private void controllaSettimana() {
        String s = settimana();
        if (s.equals(dati.settimana)) return;
        if (!dati.settimana.isEmpty()) {
            if (eco() == null) return;                     // riprova tra un minuto
            List<Map.Entry<UUID, Dati.G>> l = classifica();
            List<String> righe = new ArrayList<>();
            List<Object[]> pagare = new ArrayList<>();
            for (int i = 0; i < Math.min(3, l.size()); i++) {
                Dati.G g = l.get(i).getValue();
                if (g.settimana < MINIMO_UCCISIONI) break;
                pagare.add(new Object[]{l.get(i).getKey(), PREMI[i]});
                righe.add("§7#" + (i + 1) + " §f" + g.nome + " §7- §c" + g.settimana + " uccisioni §8» §a+" + U.soldi(PREMI[i]));
            }
            for (Dati.G g : dati.tutti.values()) g.settimana = 0;
            dati.settimana = s; dati.salva();              // prima si salva, poi si paga: mai due volte
            for (Object[] x : pagare) dai(Bukkit.getOfflinePlayer((UUID) x[0]), (double) x[1]);
            if (!righe.isEmpty()) { U.tutti("§c§l☠ UCCISORI DELLA SETTIMANA ☠"); righe.forEach(U::tutti); }
        } else { dati.settimana = s; dati.salva(); }
    }

    private void topkill(Player p) {
        List<Map.Entry<UUID, Dati.G>> l = classifica();
        p.sendMessage("§c§l☠ UCCISIONI DI QUESTA SETTIMANA ☠");
        if (l.isEmpty()) p.sendMessage("§7Ancora nessuna.");
        for (int i = 0; i < Math.min(10, l.size()); i++) p.sendMessage("§7#" + (i + 1) + " §f" + l.get(i).getValue().nome + " §7- §c" + l.get(i).getValue().settimana + (i < 3 ? " §8(§a" + U.soldi(PREMI[i]) + "§8)" : ""));
        Duration d = Duration.between(ZonedDateTime.now(ORA), LocalDate.parse(settimana()).plusDays(7).atStartOfDay(ORA));
        p.sendMessage("§7Premi ai primi 3 tra §f" + d.toDays() + "g " + d.toHours() % 24 + "h §8(servono almeno " + MINIMO_UCCISIONI + " uccisioni)");
    }

    // ================== STATS ==================

    private void stats(Player p, String[] a) {
        UUID u = p.getUniqueId(); String nome = p.getName();
        if (a.length > 0) {
            Player t = Bukkit.getPlayerExact(a[0]);
            if (t != null) { u = t.getUniqueId(); nome = t.getName(); }
            else {
                u = null;
                for (Map.Entry<UUID, Dati.G> e : dati.tutti.entrySet()) if (e.getValue().nome.equalsIgnoreCase(a[0])) { u = e.getKey(); nome = e.getValue().nome; }
                if (u == null) for (Ricco r : ricchi) if (r.nome().equalsIgnoreCase(a[0])) { u = r.id(); nome = r.nome(); }
                if (u == null) { p.sendMessage("§cGiocatore §f" + a[0] + " §cnon trovato."); return; }
            }
        }
        OfflinePlayer o = Bukkit.getOfflinePlayer(u);
        Dati.G g = dati.tutti.getOrDefault(u, new Dati.G());
        String soldi = "?", ore = "?";
        try { soldi = U.soldi(eco().getBalance(o)); } catch (Throwable ignored) { }
        try { ore = String.valueOf(o.getStatistic(Statistic.PLAY_ONE_MINUTE) / 72_000); } catch (Throwable ignored) { }
        int[] d = duelli(u);
        U.Menu m = new U.Menu(27, "§8Statistiche di " + nome);
        m.metti(4, U.testa(o, "§e§l" + nome, "§7Ore giocate: §f" + ore), null);
        m.metti(10, U.ogg("diamond_sword", 1, "§c§lPvP", "§7Uccisioni: §f" + g.uccisioni, "§7Morti: §f" + g.morti, "§7K/D: §f" + String.format(Locale.ROOT, "%.2f", g.uccisioni / (double) Math.max(1, g.morti))), null);
        m.metti(12, U.ogg("blaze_powder", 1, "§6§lDi fila", "§7Adesso: §f" + g.serie, "§7Record: §f" + g.migliore, "§7Questa settimana: §f" + g.settimana), null);
        m.metti(14, U.ogg("gold_ingot", 1, "§a§lSoldi", "§7Soldi: §a" + soldi, "§7Shards: §d" + g.shards), null);
        m.metti(16, U.ogg("shield", 1, "§b§lDuel", "§7Vinti: §a" + d[0], "§7Persi: §c" + d[1], "§7ELO: §f" + d[2]), null);
        p.openInventory(m.inv);
    }

    /** vinte, perse, elo letti dal plugin Duelli */
    private int[] duelli(UUID u) {
        int[] r = {0, 0, 1000};
        try {
            Plugin pl = Bukkit.getPluginManager().getPlugin("Duelli");
            if (pl != null) r = (int[]) pl.getClass().getMethod("numeri", UUID.class).invoke(pl, u);
        } catch (Throwable ignored) { }
        return r;
    }

    // ================== OGNI MINUTO ==================

    private void guardaSguardi() {
        long ora = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Location l = p.getLocation();
            float[] v = sguardo.get(p.getUniqueId());
            if (v == null || v[0] != l.getYaw() || v[1] != l.getPitch()) { sguardo.put(p.getUniqueId(), new float[]{l.getYaw(), l.getPitch()}); if (v != null) mosso.put(p.getUniqueId(), ora); }
        }
    }
    private boolean attivo(Player p) { return System.currentTimeMillis() - mosso.getOrDefault(p.getUniqueId(), 0L) < 60_000 && !p.getWorld().getName().equals("afk"); }

    private void ogniMinuto() {
        controllaSettimana();
        for (Player p : Bukkit.getOnlinePlayers()) if (attivo(p)) { dati.di(p.getUniqueId(), p.getName()).shards++; dati.sporco = true; }
        if (dati.sporco) dati.salva();
    }

    @EventHandler public void onEntra(PlayerJoinEvent e) { dati.di(e.getPlayer().getUniqueId(), e.getPlayer().getName()); }
    @EventHandler public void onEsce(PlayerQuitEvent e) {
        UUID u = e.getPlayer().getUniqueId();
        rimborsa(e.getPlayer());
        colpi.remove(u); sguardo.remove(u); mosso.remove(u);
    }

    // ================== PAROLA VELOCE ==================

    private static final String[] PAROLE = {"diamante", "eclipse", "netherite", "creeper", "enderman", "ossidiana", "smeraldo", "scheletro", "piccone", "armatura", "fortezza", "redstone",
        "incantesimo", "pozione", "battaglia", "villaggio", "portale", "beacon", "elytra", "tridente", "balestra", "pergamena", "vulcano", "tesoro", "cristallo", "mazza", "guardiano", "razzo",
        "spawner", "shulker", "ghiacciaio", "miniera", "foresta", "deserto", "drago", "strega", "fulmine", "tempesta", "leggenda", "campione"};
    private volatile String parola;

    private void nuovaParola() {
        int n = 0; for (Player p : Bukkit.getOnlinePlayers()) if (attivo(p)) n++;
        if (n < 2) return;
        String w = PAROLE[caso.nextInt(PAROLE.length)];
        parola = w;
        U.tutti("§6§l⚡ PAROLA VELOCE §8» §7Il primo che scrive §e§l" + w + " §7in chat vince §a" + U.soldi(PREMIO_PAROLA) + "§7! §8(30 secondi)");
        for (Player p : Bukkit.getOnlinePlayers()) U.suono(p, "minecraft:block.note_block.bell", 1.2f);
        Bukkit.getScheduler().runTaskLater(this, () -> { if (w.equals(parola)) { parola = null; U.tutti("§6§l⚡ PAROLA VELOCE §8» §7Tempo scaduto, nessuno ha vinto."); } }, 600L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
        String w = parola;
        if (w == null || !e.getMessage().trim().equalsIgnoreCase(w)) return;
        synchronized (this) { if (!w.equals(parola)) return; parola = null; }
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(this, () -> { if (dai(p, PREMIO_PAROLA)) { U.tutti("§6§l⚡ PAROLA VELOCE §8» §f" + p.getName() + " §7è il più veloce: §a+" + U.soldi(PREMIO_PAROLA)); U.suono(p, "minecraft:entity.player.levelup", 1f); } });
    }
}
