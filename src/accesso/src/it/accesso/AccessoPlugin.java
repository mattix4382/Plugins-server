package it.accesso;

import java.io.*;
import java.lang.reflect.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.*;

/** /register e /login per il server (anche per i giocatori Bedrock). */
public final class AccessoPlugin extends JavaPlugin implements Listener {

    private static final String P = "§b§lAccesso §8» ";
    private static final long SESSIONE = 3L * 24 * 3600_000;   // stesso IP entro 3 giorni = entra da solo
    private static final int TEMPO = 60;                    // secondi per fare il login
    private final Properties utenti = new Properties();
    private File file;
    private final Set<UUID> bloccati = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Integer> errori = new HashMap<>();
    private final Map<UUID, Long> entrata = new HashMap<>();
    /** Chi era in aria resta sospeso finche' non fa il login: il gioco lo caccerebbe perche' "vola". Qui il permesso di volo che aveva prima. */
    private final Map<UUID, Boolean> voloPrima = new HashMap<>();

    @Override public void onEnable() {
        getDataFolder().mkdirs();
        file = new File(getDataFolder(), "utenti.properties");
        if (file.exists()) try (Reader r = new InputStreamReader(new FileInputStream(file), "UTF-8")) { utenti.load(r); } catch (Exception e) { getLogger().warning("utenti: " + e); }
        Bukkit.getPluginManager().registerEvents(this, this);
        nascondiPassword();
        for (Player p : Bukkit.getOnlinePlayers()) bloccati.remove(p.getUniqueId()); // reload: chi è dentro resta dentro
        Bukkit.getScheduler().runTaskTimer(this, this::promemoria, 40L, 40L);
        Bukkit.getScheduler().runTaskTimer(this, this::nonVola, 20L, 20L);
    }

    private synchronized void salva() {
        try {
            File tmp = new File(file.getPath() + ".tmp");
            try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8")) { utenti.store(w, "Accesso - non modificare"); }
            java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) { getLogger().warning("salvataggio: " + e); }
    }

    // ---------- entrata ----------
    /** chi entra con il nome di uno gia dentro non lo butta piu fuori (se non e' lui che rientra dallo stesso IP) */
    @EventHandler(priority = EventPriority.HIGH)
    public void nomeGiaDentro(AsyncPlayerPreLoginEvent e) {
        Player dentro = Bukkit.getPlayerExact(e.getName());
        if (dentro == null || bloccati.contains(dentro.getUniqueId())) return;
        try { if (ipVero(dentro) && dentro.getAddress().getAddress().equals(e.getAddress())) return; } catch (Throwable ignored) { }
        e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, "§cC'è già un giocatore online con questo nome.\n§7Se sei tu, riprova tra 30 secondi.");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void entra(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        grazia.put(p.getUniqueId(), System.currentTimeMillis() + 30_000);
        String k = p.getName().toLowerCase(Locale.ROOT);
        String dati = utenti.getProperty(k);
        String ip = ip(p);
        if (dati != null) {
            String[] d = dati.split(":");
            if (d.length >= 4 && ipVero(p) && d[2].equals(ip) && System.currentTimeMillis() - Long.parseLong(d[3]) < SESSIONE) {
                p.sendMessage(P + "§aBentornato! Sessione ancora attiva.");
                return;
            }
        }
        bloccati.add(p.getUniqueId());
        entrata.put(p.getUniqueId(), System.currentTimeMillis());
        voloPrima.put(p.getUniqueId(), p.getAllowFlight());
        sospendi(p);
        Bukkit.getScheduler().runTask(this, () -> { if (p.isOnline() && b(p)) sospendi(p); }); // se un altro plugin lo toglie all'ingresso
        try { p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 20 * (TEMPO + 5), 1, false, false, false)); } catch (Throwable ignored) { }
        istruzioni(p);
    }

    /** Fino a quando il gioco non deve cacciarlo per "volo": appena entrato e subito dopo il login. */
    private final Map<UUID, Long> grazia = new HashMap<>();

    /** Chi e' tenuto fermo per il login non aggiorna la posizione e il gioco dopo 80 tick lo caccia: ogni secondo rimetto a zero quel conto. */
    private void nonVola() {
        long ora = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Long g = grazia.get(p.getUniqueId());
            if (bloccati.contains(p.getUniqueId()) || (g != null && ora < g)) p.resetFlyingTicks();
            else if (g != null) grazia.remove(p.getUniqueId());
        }
    }

    private void sospendi(Player p) {
        if (!p.getAllowFlight()) p.setAllowFlight(true);
    }

    private void togliSospensione(Player p) {
        Boolean prima = voloPrima.remove(p.getUniqueId());
        if (prima != null && !prima) { p.setFlying(false); p.setAllowFlight(false); }
    }

    @Override public void onDisable() { for (Player p : Bukkit.getOnlinePlayers()) togliSospensione(p); }

    private void istruzioni(Player p) {
        boolean reg = utenti.containsKey(p.getName().toLowerCase(Locale.ROOT));
        if (reg) {
            p.sendMessage(P + "§fScrivi §e/login <password>");
            try { p.sendTitle("§b§lLOGIN", "§f/login <password>", 0, 50, 10); } catch (Throwable ignored) { }
        } else {
            p.sendMessage(P + "§fRegistrati: §e/register <password> <password>");
            p.sendMessage("§7Dallo stesso computer la password vale 3 giorni. Non dirla a nessuno!");
            try { p.sendTitle("§b§lREGISTRATI", "§f/register <password> <password>", 0, 50, 10); } catch (Throwable ignored) { }
        }
    }

    private void promemoria() {
        long ora = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!bloccati.contains(p.getUniqueId())) continue;
            sospendi(p);
            Long t = entrata.get(p.getUniqueId());
            if (t != null && ora - t > TEMPO * 1000L) { p.kickPlayer("§cTempo scaduto per il login.\n§7Rientra e scrivi /login o /register."); continue; }
            if ((ora / 2000) % 5 == 0) istruzioni(p);
        }
    }

    @EventHandler public void esce(PlayerQuitEvent e) {
        togliSospensione(e.getPlayer());
        UUID u = e.getPlayer().getUniqueId();
        bloccati.remove(u); errori.remove(u); entrata.remove(u); grazia.remove(u);
    }

    // ---------- comandi ----------
    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        String cmd = c.getName().toLowerCase(Locale.ROOT);
        if (cmd.equals("resetpassword")) {
            if (a.length < 1) { s.sendMessage(P + "§f/resetpassword <giocatore>"); return true; }
            if (utenti.remove(a[0].toLowerCase(Locale.ROOT)) != null) { salva(); s.sendMessage(P + "§aPassword di §f" + a[0] + " §acancellata. Al prossimo ingresso si registra di nuovo."); }
            else s.sendMessage(P + "§c" + a[0] + " non è registrato.");
            return true;
        }
        if (!(s instanceof Player p)) { s.sendMessage("Solo in gioco."); return true; }
        String k = p.getName().toLowerCase(Locale.ROOT);
        switch (cmd) {
            case "register" -> {
                if (utenti.containsKey(k)) { p.sendMessage(P + "§cSei già registrato. Usa §e/login <password>"); return true; }
                if (a.length < 2) { p.sendMessage(P + "§f/register <password> <password>"); return true; }
                if (!a[0].equals(a[1])) { p.sendMessage(P + "§cLe due password sono diverse."); return true; }
                if (a[0].length() < 4 || a[0].length() > 64) { p.sendMessage(P + "§cLa password deve avere da 4 a 64 caratteri."); return true; }
                if (a[0].equalsIgnoreCase(p.getName())) { p.sendMessage(P + "§cNon usare il tuo nome come password."); return true; }
                imposta(k, a[0], ip(p));
                sblocca(p);
                p.sendMessage(P + "§aRegistrato! Ricordati la password.");
            }
            case "login" -> {
                if (!bloccati.contains(p.getUniqueId())) { p.sendMessage(P + "§aSei già dentro."); return true; }
                if (!utenti.containsKey(k)) { p.sendMessage(P + "§cNon sei registrato. Usa §e/register <password> <password>"); return true; }
                if (a.length < 1) { p.sendMessage(P + "§f/login <password>"); return true; }
                if (!giusta(k, a[0])) {
                    int n = errori.merge(p.getUniqueId(), 1, Integer::sum);
                    if (n >= 5) { p.kickPlayer("§cTroppe password sbagliate."); return true; }
                    p.sendMessage(P + "§cPassword sbagliata. §7(" + (5 - n) + " tentativi)");
                    return true;
                }
                String[] d = utenti.getProperty(k).split(":");
                utenti.setProperty(k, d[0] + ":" + d[1] + ":" + ip(p) + ":" + System.currentTimeMillis());
                salva();
                sblocca(p);
                p.sendMessage(P + "§aLogin fatto. Buon gioco!");
            }
            case "cambiapassword" -> {
                if (bloccati.contains(p.getUniqueId()) || !utenti.containsKey(k)) { p.sendMessage(P + "§cPrima fai il login."); return true; }
                if (a.length < 2) { p.sendMessage(P + "§f/cambiapassword <vecchia> <nuova>"); return true; }
                if (!giusta(k, a[0])) { p.sendMessage(P + "§cLa vecchia password è sbagliata."); return true; }
                if (a[1].length() < 4 || a[1].length() > 64) { p.sendMessage(P + "§cLa password deve avere da 4 a 64 caratteri."); return true; }
                imposta(k, a[1], ip(p));
                p.sendMessage(P + "§aPassword cambiata.");
            }
        }
        return true;
    }

    private void sblocca(Player p) {
        bloccati.remove(p.getUniqueId()); errori.remove(p.getUniqueId()); entrata.remove(p.getUniqueId());
        grazia.put(p.getUniqueId(), System.currentTimeMillis() + 20_000);
        togliSospensione(p);
        // era in aria: scende piano, cosi' non muore appena entrato
        try { if (!p.isOnGround()) p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 20 * 20, 0, false, false, true)); } catch (Throwable ignored) { }
        try { p.removePotionEffect(PotionEffectType.BLINDNESS); } catch (Throwable ignored) { }
        try { p.sendTitle("§a§lBENVENUTO", "§f" + p.getName(), 0, 30, 10); } catch (Throwable ignored) { }
    }

    // ---------- password ----------
    private void imposta(String k, String pw, String ip) {
        byte[] sale = new byte[16];
        new SecureRandom().nextBytes(sale);
        utenti.setProperty(k, Base64.getEncoder().encodeToString(sale) + ":" + hash(pw, sale) + ":" + ip + ":" + System.currentTimeMillis());
        salva();
    }

    private boolean giusta(String k, String pw) {
        String[] d = utenti.getProperty(k, "").split(":");
        if (d.length < 2) return false;
        return java.security.MessageDigest.isEqual(hash(pw, Base64.getDecoder().decode(d[0])).getBytes(), d[1].getBytes());
    }

    private static String hash(String pw, byte[] sale) {
        try {
            PBEKeySpec spec = new PBEKeySpec(pw.toCharArray(), sale, 60_000, 256);
            return Base64.getEncoder().encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded());
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    private static String ip(Player p) {
        try { return p.getAddress().getAddress().getHostAddress().replace(':', '_'); } catch (Throwable t) { return "?"; }
    }

    /** Un IP interno (proxy, docker) e' uguale per tutti: non vale come prova. */
    private static boolean ipVero(Player p) {
        try { java.net.InetAddress a = p.getAddress().getAddress(); return !a.isLoopbackAddress() && !a.isSiteLocalAddress() && !a.isAnyLocalAddress(); } catch (Throwable t) { return false; }
    }

    // ---------- blocchi finché non fa il login ----------
    private boolean b(Player p) { return p != null && bloccati.contains(p.getUniqueId()); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void muovi(PlayerMoveEvent e) {
        if (!b(e.getPlayer())) return;
        Location f = e.getFrom(), t = e.getTo();
        if (t == null || (f.getX() == t.getX() && f.getY() == t.getY() && f.getZ() == t.getZ())) return; // girare la testa va bene
        Location back = f.clone(); back.setYaw(t.getYaw()); back.setPitch(t.getPitch());
        e.setTo(back);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void comando(PlayerCommandPreprocessEvent e) {
        if (!b(e.getPlayer())) return;
        String m = e.getMessage().toLowerCase(Locale.ROOT);
        String c = m.split(" ")[0];
        if (c.equals("/login") || c.equals("/l") || c.equals("/register") || c.equals("/reg")) return;
        e.setCancelled(true);
        istruzioni(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST) public void chat(AsyncPlayerChatEvent e) { if (b(e.getPlayer())) { e.setCancelled(true); e.getPlayer().sendMessage(P + "§cPrima fai il login."); } }
    @EventHandler(priority = EventPriority.LOWEST) public void tocca(PlayerInteractEvent e) { if (b(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void rompe(BlockBreakEvent e) { if (b(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void piazza(BlockPlaceEvent e) { if (b(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void butta(PlayerDropItemEvent e) { if (b(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void scambia(PlayerSwapHandItemsEvent e) { if (b(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void inventario(InventoryClickEvent e) { if (e.getWhoClicked() instanceof Player p && b(p)) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void trascina(InventoryDragEvent e) { if (e.getWhoClicked() instanceof Player p && b(p)) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void toccaEntita(PlayerInteractEntityEvent e) { if (b(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void toccaEntita2(PlayerInteractAtEntityEvent e) { if (b(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void raccoglie(EntityPickupItemEvent e) { if (e.getEntity() instanceof Player p && b(p)) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void danno(EntityDamageEvent e) { if (e.getEntity() instanceof Player p && b(p)) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void colpisce(EntityDamageByEntityEvent e) { if (e.getDamager() instanceof Player p && b(p)) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void fame(FoodLevelChangeEvent e) { if (e.getEntity() instanceof Player p && b(p)) e.setCancelled(true); }

    // ---------- la password non deve finire nella console ----------
    private void nascondiPassword() {
        try {
            Class<?> lm = Class.forName("org.apache.logging.log4j.LogManager");
            Object root = lm.getMethod("getRootLogger").invoke(null);
            Class<?> filtro = Class.forName("org.apache.logging.log4j.core.Filter");
            Class<?> ris = Class.forName("org.apache.logging.log4j.core.Filter$Result");
            Object deny = Enum.valueOf((Class) ris, "DENY"), neutral = Enum.valueOf((Class) ris, "NEUTRAL");
            Class<?> stato = Class.forName("org.apache.logging.log4j.core.LifeCycle$State");
            Object started = Enum.valueOf((Class) stato, "STARTED");
            Object f = Proxy.newProxyInstance(filtro.getClassLoader(), new Class<?>[]{filtro}, (px, m, args) -> {
                switch (m.getName()) {
                    case "filter":
                        if (args != null && args.length == 1) {
                            try {
                                Object msg = args[0].getClass().getMethod("getMessage").invoke(args[0]);
                                String t = String.valueOf(msg.getClass().getMethod("getFormattedMessage").invoke(msg)).toLowerCase(Locale.ROOT);
                                if (t.contains("issued server command: /login") || t.contains("issued server command: /l ")
                                    || t.contains("issued server command: /register") || t.contains("issued server command: /reg ")
                                    || t.contains("issued server command: /cambiapassword") || t.contains("issued server command: /changepassword")) return deny;
                            } catch (Throwable ignored) { }
                        }
                        return neutral;
                    case "getOnMismatch": case "getOnMatch": return neutral;
                    case "getState": return started;
                    case "isStarted": return true;
                    case "isStopped": return false;
                    case "hashCode": return System.identityHashCode(px);
                    case "equals": return px == args[0];
                    case "toString": return "AccessoFiltro";
                    default: return null;
                }
            });
            root.getClass().getMethod("addFilter", filtro).invoke(root, f);
            getLogger().info("Password nascoste dalla console.");
        } catch (Throwable t) { getLogger().warning("Filtro console non attivo: " + t); }
    }
}
