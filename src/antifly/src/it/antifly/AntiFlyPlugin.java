package it.antifly;

import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.*;
import org.bukkit.potion.PotionEffectType;

/** Anti fly leggero: chi vola senza permesso torna a terra. Nessun kick e nessun ban. */
public final class AntiFlyPlugin extends org.bukkit.plugin.java.JavaPlugin implements Listener {

    private static final class Dati {
        final Fisica fisica = new Fisica();
        Location terra;          // ultimo punto sicuro
        long liberoFino;         // fino a quando non controllo (spinte, teletrasporti...)
        double ultimaY = Double.NaN; int fermo;
        long avviso; int volte;
        boolean mio;             // lo sto riportando a terra io
    }

    private final Map<UUID, Dati> dati = new HashMap<>();
    private boolean attivo;

    @Override
    public void onEnable() {
        attivo = !"false".equalsIgnoreCase(String.valueOf(getConfig().getString("attivo")));
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, this::fermiInAria, 40L, 10L);
        getLogger().info("Anti fly " + (attivo ? "attivo." : "spento."));
    }

    private Dati d(Player p) { return dati.computeIfAbsent(p.getUniqueId(), k -> new Dati()); }

    private void libera(Player p, long ms) {
        Dati d = d(p);
        d.liberoFino = Math.max(d.liberoFino, System.currentTimeMillis() + ms);
        d.fisica.azzera(); d.fermo = 0;
    }

    // ================== CONTROLLO ==================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMuovi(PlayerMoveEvent e) {
        if (!attivo) return;
        Location da = e.getFrom(), a = e.getTo();
        if (a == null) return;
        double dy = a.getY() - da.getY();
        if (dy == 0 && da.getX() == a.getX() && da.getZ() == a.getZ()) return; // ha solo girato la testa
        Player p = e.getPlayer();
        Dati d = d(p);
        if (puoVolare(p)) { d.fisica.azzera(); if (p.isGliding() || p.isRiptiding()) libera(p, 1500); return; }
        if (appoggiato(a)) { d.fisica.azzera(); d.fermo = 0; d.terra = a.clone(); return; }
        if (System.currentTimeMillis() < d.liberoFino) return;
        if (d.fisica.passo(dy, bedrock(p) ? 1.8 : 0.9)) aTerra(p, d);
    }

    /** chi resta immobile in aria non manda movimenti: lo guardo ogni mezzo secondo */
    private void fermiInAria() {
        if (!attivo) return;
        long ora = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Dati d = d(p);
            Location l = p.getLocation();
            boolean uguale = Math.abs(l.getY() - d.ultimaY) < 0.01;
            d.ultimaY = l.getY();
            if (!uguale || ora < d.liberoFino || puoVolare(p) || appoggiato(l)) { d.fermo = 0; continue; }
            if (++d.fermo >= 6) aTerra(p, d);
        }
    }

    private static boolean bedrock(Player p) { return p.getUniqueId().getMostSignificantBits() == 0; }

    private static boolean puoVolare(Player p) {
        GameMode g = p.getGameMode();
        return g == GameMode.CREATIVE || g == GameMode.SPECTATOR || p.getAllowFlight() || p.isDead()
            || p.isInsideVehicle() || p.isGliding() || p.isRiptiding() || p.isClimbing() || p.isSwimming() || p.isSleeping()
            || p.hasPotionEffect(PotionEffectType.LEVITATION) || p.hasPotionEffect(PotionEffectType.SLOW_FALLING);
    }

    /** c'e' qualcosa (blocco, acqua, ragnatela, miele...) sotto o attorno ai piedi */
    private static boolean appoggiato(Location l) {
        World w = l.getWorld();
        if (w == null) return true;
        double x = l.getX(), y = l.getY(), z = l.getZ();
        int x1 = giu(x - 0.4), x2 = giu(x + 0.4), z1 = giu(z - 0.4), z2 = giu(z + 0.4);
        for (int by = giu(y - 0.6), su = giu(y + 0.1); by <= su; by++)
            for (int bx = x1; bx <= x2; bx++) for (int bz = z1; bz <= z2; bz++)
                if (!w.getBlockAt(bx, by, bz).isEmpty()) return true;
        // corpo dentro acqua, ragnatela, neve, oppure di fianco al miele
        for (int by = giu(y + 0.1) + 1, su = giu(y + 1.5); by <= su; by++)
            for (int bx = x1; bx <= x2; bx++) for (int bz = z1; bz <= z2; bz++) {
                Block b = w.getBlockAt(bx, by, bz);
                if (b.isEmpty()) continue;
                String n = b.getType().name();
                if (b.isLiquid() || n.equals("COBWEB") || n.equals("POWDER_SNOW") || n.equals("HONEY_BLOCK") || n.equals("BUBBLE_COLUMN")) return true;
            }
        return false;
    }
    private static int giu(double v) { return (int) Math.floor(v); }

    /** barche, shulker e ghast felici: ci si puo stare sopra */
    private static boolean sopraEntita(Player p) {
        for (Entity e : p.getNearbyEntities(4, 4, 4)) {
            String n = e.getType().name();
            if (n.contains("BOAT") || n.contains("RAFT") || n.contains("SHULKER") || n.contains("GHAST") || n.contains("MINECART") || n.contains("CUSHION")) return true;
        }
        return false;
    }

    /** primo blocco sotto i piedi */
    private static Location sotto(Location l) {
        for (int y = giu(l.getY()), n = 0; n < 400; y--, n++)
            if (!l.getWorld().getBlockAt(giu(l.getX()), y, giu(l.getZ())).isEmpty()) { Location r = l.clone(); r.setY(y + 1); return r; }
        return null;
    }

    private void aTerra(Player p, Dati d) {
        d.fisica.azzera(); d.fermo = 0;
        Location t = d.terra;
        if (sopraEntita(p)) return;
        if (t == null || t.getWorld() != p.getWorld()) t = sotto(p.getLocation());
        if (t == null) return; // sotto c'e il vuoto: niente posto sicuro
        Location dest = t.clone();
        dest.setYaw(p.getLocation().getYaw()); dest.setPitch(p.getLocation().getPitch());
        d.volte++;
        Bukkit.getScheduler().runTask(this, () -> { if (p.isOnline() && !puoVolare(p)) { d.mio = true; try { p.teleport(dest); } finally { d.mio = false; } } });
        long ora = System.currentTimeMillis();
        if (ora - d.avviso < 10_000) return; // un avviso ogni 10 secondi
        d.avviso = ora;
        String m = "§5§lAntiFly §8» §f" + p.getName() + " §7sembra volare §8(§f" + d.volte + "§8) §7ping §f" + p.getPing() + "ms";
        getLogger().info(p.getName() + " riportato a terra (" + d.volte + " volte, ping " + p.getPing() + "ms)");
        for (Player s : Bukkit.getOnlinePlayers()) if (staff(s)) s.sendMessage(m);
    }

    // ================== SPINTE E TELETRASPORTI NORMALI ==================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpinta(PlayerVelocityEvent e) { libera(e.getPlayer(), 1500); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDanno(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p) libera(p, 1000);
        // mazza e lancia spingono chi colpisce
        if (e instanceof EntityDamageByEntityEvent x && x.getDamager() instanceof Player p) {
            String n = p.getInventory().getItemInMainHand().getType().name();
            if (n.equals("MACE") || n.endsWith("_SPEAR")) libera(p, 1500);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onVento(ProjectileHitEvent e) {
        if (!e.getEntity().getType().name().contains("WIND_CHARGE")) return;
        for (Entity v : e.getEntity().getNearbyEntities(8, 8, 8)) if (v instanceof Player p) libera(p, 1500);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Dati d = d(e.getPlayer());
        libera(e.getPlayer(), d.mio ? 400 : 2000);
        if (!d.mio) d.terra = e.getTo() != null && appoggiato(e.getTo()) ? e.getTo().clone() : null;
    }

    @EventHandler
    public void onRinasci(PlayerRespawnEvent e) { libera(e.getPlayer(), 3000); d(e.getPlayer()).terra = null; }

    @EventHandler
    public void onEntra(PlayerJoinEvent e) { dati.remove(e.getPlayer().getUniqueId()); libera(e.getPlayer(), 5000); }

    @EventHandler
    public void onEsci(PlayerQuitEvent e) { dati.remove(e.getPlayer().getUniqueId()); }

    // ================== COMANDO ==================

    private static boolean staff(CommandSender s) {
        return s.isOp() || s.getName().equalsIgnoreCase("Mattix4382") || s.getName().equalsIgnoreCase("_D4NYY_");
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!staff(s)) { s.sendMessage("§cNon hai il permesso."); return true; }
        if (a.length == 1 && (a[0].equalsIgnoreCase("on") || a[0].equalsIgnoreCase("off"))) {
            attivo = a[0].equalsIgnoreCase("on");
            getConfig().set("attivo", String.valueOf(attivo)); saveConfig();
            for (Dati d : dati.values()) { d.fisica.azzera(); d.fermo = 0; }
        }
        s.sendMessage("§5§lAntiFly §8» §7" + (attivo ? "§aattivo" : "§cspento") + " §8(§7/antifly on|off§8)");
        return true;
    }
}
