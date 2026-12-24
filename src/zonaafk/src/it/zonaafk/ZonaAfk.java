package it.zonaafk;

import java.io.*;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.*;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.RegisteredServiceProvider;

/** /afk: un mondo a parte con la build Eclipse. Ogni ora passata li dentro arrivano i soldi. */
public final class ZonaAfk extends org.bukkit.plugin.java.JavaPlugin implements Listener {
    private static final String P = "§6§lAFK §8» §7";
    static final String MONDO = "afk";
    private static final double PREMIO = 200_000;
    private static final int ORA = 3600;                 // secondi
    private static final long COMBATTIMENTO = 15_000;
    private static final String VERSIONE = "1";          // build gia fatta: non si rifa

    static class Vuoto extends ChunkGenerator { }

    private World mondo;
    private boolean pronta;
    private final Properties dati = new Properties();    // uuid.t = secondi, uuid.p = posizione di prima
    private final Map<UUID, Integer> secondi = new HashMap<>();
    private final Map<UUID, Long> colpi = new HashMap<>();
    private final LinkedHashSet<UUID> dentro = new LinkedHashSet<>(); // in ordine di arrivo
    private int giri;

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        File f = new File(getDataFolder(), "dati.properties");
        if (f.exists()) try (Reader r = new FileReader(f)) { dati.load(r); } catch (Exception e) { getLogger().warning("dati: " + e); }
        mondo = Bukkit.getWorld(MONDO);
        if (mondo == null) mondo = Bukkit.createWorld(new WorldCreator(MONDO).generator(new Vuoto()).generateStructures(false));
        if (mondo == null) { getLogger().severe("Mondo afk non creato."); return; }
        try { mondo.setViewDistance(10); mondo.setSendViewDistance(10); } catch (Throwable ignored) { }
        regole();
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, this::secondo, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, this::regole, 200L, 600L);
        // /afk passa da Essentials a noi quando tutti i plugin sono partiti
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
                Bukkit.getCommandMap().getKnownCommands().put("afk", getCommand("afk"));
                for (Player p : Bukkit.getOnlinePlayers()) p.updateCommands();
            } catch (Throwable t) { getLogger().warning("/afk: " + t); }
        }, 20L);
        if (new File(getDataFolder(), "build-" + VERSIONE).exists()) pronta = true;
        else costruisci();
    }

    @Override
    public void onDisable() { salva(); }

    // ---------------- build ----------------
    private void costruisci() {
        List<Map.Entry<Long, String>> lista = new ArrayList<>(new Disegno().blocchi.entrySet());
        // chunk per chunk, cosi il server ne tiene caricati pochi
        lista.sort(Comparator.comparingLong(e -> ((long) (Disegno.x(e.getKey()) >> 4) << 32) + (Disegno.z(e.getKey()) >> 4)));
        Map<String, BlockData> tipi = new HashMap<>();
        for (Map.Entry<Long, String> e : lista) tipi.computeIfAbsent(e.getValue(), this::blocco);
        getLogger().info("Costruisco la zona AFK: " + lista.size() + " blocchi.");
        costruisci(lista, tipi, 0);
    }

    private BlockData blocco(String s) {
        // "chain" nelle versioni nuove si chiama "iron_chain"
        for (String x : s.equals("chain") ? new String[] {"iron_chain", "chain"} : new String[] {s, s.replaceAll("\\[.*", "")})
            try { return Bukkit.createBlockData("minecraft:" + x); } catch (Throwable ignored) { }
        getLogger().warning("Blocco sconosciuto: " + s);
        return Bukkit.createBlockData("minecraft:polished_blackstone");
    }

    private void costruisci(List<Map.Entry<Long, String>> lista, Map<String, BlockData> tipi, int da) {
        if (!isEnabled()) return;
        int fino = Math.min(lista.size(), da + 1500);
        for (int i = da; i < fino; i++) {
            long k = lista.get(i).getKey();
            mondo.getBlockAt(Disegno.x(k), Disegno.y(k), Disegno.z(k)).setBlockData(tipi.get(lista.get(i).getValue()), false);
        }
        if (fino < lista.size()) { Bukkit.getScheduler().runTaskLater(this, () -> costruisci(lista, tipi, fino), 1L); return; }
        pronta = true;
        try { new File(getDataFolder(), "build-" + VERSIONE).createNewFile(); } catch (IOException e) { getLogger().warning("" + e); }
        getLogger().info("Zona AFK pronta.");
    }

    private void regole() {
        for (String g : new String[] {"doDaylightCycle", "advance_time", "doWeatherCycle", "advance_weather", "doMobSpawning", "spawn_mobs", "spawn_monsters", "mobGriefing", "mob_griefing"}) gamerule(g, false);
        for (String g : new String[] {"keepInventory", "keep_inventory", "doImmediateRespawn", "immediate_respawn"}) gamerule(g, true);
        try { mondo.setTime(18000); mondo.setStorm(false); mondo.setThundering(false); mondo.setClearWeatherDuration(20 * 3600); } catch (Throwable ignored) { }
    }

    private void gamerule(String nome, Object valore) {
        try {
            Object regola = Class.forName("org.bukkit.GameRule").getMethod("getByName", String.class).invoke(null, nome);
            if (regola == null) return;
            for (Method m : mondo.getClass().getMethods())
                if (m.getName().equals("setGameRule") && m.getParameterCount() == 2) { m.invoke(mondo, regola, valore); return; }
        } catch (Throwable ignored) { }
    }

    private Location arrivo() { return new Location(mondo, 0.5, Disegno.Y + 1, 23.5, 180f, -12f); }
    private boolean qui(org.bukkit.entity.Entity e) { return mondo != null && e.getWorld() == mondo; }

    // ---------------- comando ----------------
    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) { return List.of(); }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (s instanceof Player p) afk(p); else s.sendMessage("Solo in gioco.");
        return true;
    }

    private void afk(Player p) {
        if (qui(p)) { esci(p); return; }
        if (!pronta) { p.sendMessage(P + "§cLa zona è quasi pronta, riprova tra poco."); return; }
        if (p.isDead()) return;
        if (p.getWorld().getName().toLowerCase(Locale.ROOT).startsWith("duelli")) { p.sendMessage(P + "§cNon puoi durante un duel."); return; }
        if (System.currentTimeMillis() - colpi.getOrDefault(p.getUniqueId(), 0L) < COMBATTIMENTO) { p.sendMessage(P + "§cSei in combattimento."); return; }
        Location l = p.getLocation();
        p.leaveVehicle();
        if (!p.teleport(arrivo())) { p.sendMessage(P + "§cTeletrasporto bloccato."); return; }
        dati.setProperty(p.getUniqueId() + ".p", l.getWorld().getName() + ";" + l.getX() + ";" + l.getY() + ";" + l.getZ() + ";" + l.getYaw() + ";" + l.getPitch());
        salva();
        p.sendMessage(P + "Benvenuto nella zona AFK! Ogni ora qui prendi §a$200k§7.");
        p.sendMessage(P + "Per tornare dov'eri: §e/afk");
        suono(p, "minecraft:block.amethyst_block.chime");
    }

    private void esci(Player p) {
        Location l = null;
        String d = dati.getProperty(p.getUniqueId() + ".p");
        if (d != null) try {
            String[] x = d.split(";");
            World w = Bukkit.getWorld(x[0]);
            if (w != null) l = new Location(w, Double.parseDouble(x[1]), Double.parseDouble(x[2]), Double.parseDouble(x[3]), Float.parseFloat(x[4]), Float.parseFloat(x[5]));
        } catch (RuntimeException ignored) { }
        if (l == null) l = Bukkit.getWorlds().get(0).getSpawnLocation();
        p.setFallDistance(0);
        if (p.teleport(l)) p.sendMessage(P + "Bentornato! Il tempo fatto resta salvato.");
    }

    // ---------------- tempo e premio ----------------
    private void secondo() {
        for (Player p : Bukkit.getOnlinePlayers()) if (qui(p)) dentro.add(p.getUniqueId());
        Set<String> ip = new HashSet<>();
        for (Iterator<UUID> i = dentro.iterator(); i.hasNext(); ) {
            UUID u = i.next();
            Player p = Bukkit.getPlayer(u);
            if (p == null || !qui(p)) { i.remove(); continue; }
            if (p.getLocation().getY() < Disegno.Y - 45) { p.setFallDistance(0); p.teleport(arrivo()); }
            String mio = ip(p);
            if (mio != null && !ip.add(mio)) { barra(p, "§cSolo un account per connessione prende i soldi"); continue; }
            int t = secondi.computeIfAbsent(u, x -> leggi(x)) + 1;
            if (t >= ORA) { if (paga(p)) t = 0; else t = ORA; }
            secondi.put(u, t);
            int m = ORA - t;
            barra(p, "§6☀ §7Prossimi §a$200k §7tra §f" + String.format("%02d:%02d", m / 60, m % 60));
        }
        if (++giri % 60 == 0 && !dentro.isEmpty()) salva();
    }

    private int leggi(UUID u) { try { return Math.max(0, Integer.parseInt(dati.getProperty(u + ".t", "0"))); } catch (NumberFormatException e) { return 0; } }

    private boolean paga(Player p) {
        try {
            RegisteredServiceProvider<Economy> r = Bukkit.getServicesManager().getRegistration(Economy.class);
            if (r == null) return false;
            r.getProvider().depositPlayer(p, PREMIO);
        } catch (Throwable t) { getLogger().warning("premio a " + p.getName() + ": " + t); return false; }
        p.sendMessage(P + "§a+$200k §7per un'ora nella zona AFK!");
        suono(p, "minecraft:entity.player.levelup");
        getLogger().info(p.getName() + " ha preso 200k dalla zona AFK");
        return true;
    }

    /** null = IP interno, uguale per tutti: non si puo usare per riconoscere i doppi account */
    private static String ip(Player p) {
        try {
            InetAddress a = p.getAddress().getAddress();
            return a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isAnyLocalAddress() ? null : a.getHostAddress();
        } catch (Throwable t) { return null; }
    }

    private static void barra(Player p, String s) { try { p.sendActionBar(Component.text(s)); } catch (Throwable ignored) { } }
    private static void suono(Player p, String s) { try { p.playSound(p.getLocation(), s, 1f, 1f); } catch (Throwable ignored) { } }

    private void salva() {
        secondi.forEach((u, t) -> dati.setProperty(u + ".t", "" + t));
        try (Writer w = new FileWriter(new File(getDataFolder(), "dati.properties"))) { dati.store(w, "zona afk"); } catch (Exception e) { getLogger().warning("salva: " + e); }
    }

    // ---------------- protezioni ----------------
    private static boolean puo(Player p) { return p.isOp() && p.getGameMode() == GameMode.CREATIVE; }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void colpo(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v)) return;
        Player a = e.getDamager() instanceof Player x ? x : e.getDamager() instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player y ? y : null;
        if (a == null || a == v) return;
        long ora = System.currentTimeMillis();
        colpi.put(v.getUniqueId(), ora); colpi.put(a.getUniqueId(), ora);
    }
    @EventHandler public void esce(PlayerQuitEvent e) { colpi.remove(e.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.LOW) public void danno(EntityDamageEvent e) { if (qui(e.getEntity())) e.setCancelled(true); }
    @EventHandler public void fame(FoodLevelChangeEvent e) { if (qui(e.getEntity())) e.setCancelled(true); }
    @EventHandler public void rompe(BlockBreakEvent e) { if (qui(e.getPlayer()) && !puo(e.getPlayer())) e.setCancelled(true); }
    @EventHandler public void piazza(BlockPlaceEvent e) { if (qui(e.getPlayer()) && !puo(e.getPlayer())) e.setCancelled(true); }
    @EventHandler public void svuota(PlayerBucketEmptyEvent e) { if (qui(e.getPlayer()) && !puo(e.getPlayer())) e.setCancelled(true); }
    @EventHandler public void riempie(PlayerBucketFillEvent e) { if (qui(e.getPlayer()) && !puo(e.getPlayer())) e.setCancelled(true); }
    @EventHandler public void nasce(CreatureSpawnEvent e) { if (qui(e.getEntity())) e.setCancelled(true); }
    @EventHandler public void scoppia(EntityExplodeEvent e) { if (qui(e.getEntity())) e.setCancelled(true); }
    @EventHandler public void scoppia(BlockExplodeEvent e) { if (e.getBlock().getWorld() == mondo) e.setCancelled(true); }
    /** con qualcosa in mano non si cambiano i blocchi (barche, accendini, cristalli); a mano vuota ci si puo sedere */
    @EventHandler public void usa(PlayerInteractEvent e) {
        if (qui(e.getPlayer()) && !puo(e.getPlayer()) && e.getClickedBlock() != null && e.getItem() != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void comando(PlayerCommandPreprocessEvent e) {
        String c = e.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        if (c.contains(":")) c = c.substring(c.indexOf(':') + 1);
        if (c.equals("afk") || c.equals("eafk")) { e.setCancelled(true); afk(e.getPlayer()); }
        else if ((c.equals("sethome") || c.equals("edithome")) && qui(e.getPlayer())) { e.setCancelled(true); e.getPlayer().sendMessage(P + "§cQui non puoi mettere una home."); }
    }
}
