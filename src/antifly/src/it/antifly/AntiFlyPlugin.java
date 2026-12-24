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

/** Anti fly, anti boat fly, anti elytra fly e anti speed leggeri: chi bara torna indietro. Nessun kick e nessun ban. */
public final class AntiFlyPlugin extends org.bukkit.plugin.java.JavaPlugin implements Listener {

    private static final class Dati {
        final Fisica fisica = new Fisica();
        Location terra;          // ultimo punto sicuro
        long liberoFino;         // fino a quando non controllo (spinte, teletrasporti...)
        double ultimaY = Double.NaN; int fermo;
        final Velocita vel = new Velocita(), velMezzo = new Velocita();
        final Mezzo mezzo = new Mezzo();
        Location buono;          // dov'era quando andava ancora a velocita normale
        final Elitra elitra = new Elitra(); final Velocita velElitra = new Velocita();
        Location buonoElitra; long spintaFino; int fermoElitra; double ultimoX, ultimoZ;
        long ghiaccio;           // ultima volta sul ghiaccio
        UUID idMezzo; Location ultimoMezzo, terraMezzo, buonoMezzo;
        long avviso; int volte;
        boolean mio;             // lo sto riportando a terra io
    }

    private final Map<UUID, Dati> dati = new HashMap<>();
    private boolean attivo, speed, barca, elitra;
    private long ultimoGiro;

    @Override
    public void onEnable() {
        attivo = acceso("attivo"); speed = acceso("speed"); barca = acceso("barca"); elitra = acceso("elytra");
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, this::fermiInAria, 40L, 10L);
        Bukkit.getScheduler().runTaskTimer(this, this::mezzi, 40L, 5L);
        getLogger().info(stato().replaceAll("§.", ""));
    }

    private boolean acceso(String k) { return !"false".equalsIgnoreCase(String.valueOf(getConfig().getString(k))); }
    private String stato() { return "§7fly " + si(attivo) + " §8| §7speed " + si(speed) + " §8| §7barca " + si(barca) + " §8| §7elytra " + si(elitra); }
    private static String si(boolean b) { return b ? "§aon" : "§coff"; }

    private Dati d(Player p) { return dati.computeIfAbsent(p.getUniqueId(), k -> new Dati()); }

    private void libera(Player p, long ms) {
        Dati d = d(p);
        d.liberoFino = Math.max(d.liberoFino, System.currentTimeMillis() + ms);
        d.spintaFino = Math.max(d.spintaFino, System.currentTimeMillis() + ms);
        d.fisica.azzera(); d.vel.azzera(); d.elitra.azzera(); d.fermo = 0;
    }

    // ================== CONTROLLO ==================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMuovi(PlayerMoveEvent e) {
        Location da = e.getFrom(), a = e.getTo();
        if (a == null) return;
        if (speed) corsa(e.getPlayer(), da, a);
        if (elitra) elitra(e.getPlayer(), da, a);
        if (!attivo) return;
        double dy = a.getY() - da.getY();
        if (dy == 0 && da.getX() == a.getX() && da.getZ() == a.getZ()) return; // ha solo girato la testa
        Player p = e.getPlayer();
        Dati d = d(p);
        if (puoVolare(p)) { d.fisica.azzera(); if (p.isGliding() || p.isRiptiding()) planato(d, p.isRiptiding()); return; }
        if (appoggiato(a)) { d.fisica.azzera(); d.fermo = 0; d.terra = a.clone(); return; }
        if (System.currentTimeMillis() < d.liberoFino) return;
        if (d.fisica.passo(dy, bedrock(p) ? 1.8 : 0.9)) aTerra(p, d);
    }

    /** ha appena smesso di planare: gli altri controlli aspettano, quello dell'elytra no */
    private static void planato(Dati d, boolean tridente) {
        long f = System.currentTimeMillis() + 1500;
        d.liberoFino = Math.max(d.liberoFino, f);
        if (tridente) d.spintaFino = Math.max(d.spintaFino, f);
        d.vel.azzera(); d.fermo = 0;
    }

    // ================== ELYTRA ==================

    private void elitra(Player p, Location da, Location a) {
        Dati d = d(p);
        GameMode g = p.getGameMode();
        long ora = System.currentTimeMillis();
        if (!p.isGliding() || g == GameMode.CREATIVE || g == GameMode.SPECTATOR || p.getAllowFlight() || p.isDead()) {
            d.elitra.azzera(); d.velElitra.azzera(); d.buonoElitra = null; d.fermoElitra = 0; return;
        }
        if (d.buonoElitra == null || d.buonoElitra.getWorld() != a.getWorld()) d.buonoElitra = da.clone();
        double dx = a.getX() - da.getX(), dy = a.getY() - da.getY(), dz = a.getZ() - da.getZ();
        // in picchiata si arriva a 67 blocchi al secondo, anche con i razzi
        if (d.velElitra.passo(Math.sqrt(dx * dx + dz * dz), 85, ora)) { truccata(p, d, "va troppo veloce con l'elytra"); return; }
        if (ora < d.spintaFino || bedrock(p) || p.isInWater() || p.hasPotionEffect(PotionEffectType.LEVITATION) || p.hasPotionEffect(PotionEffectType.SLOW_FALLING)) {
            d.elitra.azzera(); return;
        }
        if (dx == 0 && dy == 0 && dz == 0) return; // ha solo girato la testa
        if (d.elitra.passo(dx, dy, dz, a.getYaw(), a.getPitch())) truccata(p, d, "vola con l'elytra truccata");
    }

    private void truccata(Player p, Dati d, String cosa) {
        Location t = d.buonoElitra != null ? d.buonoElitra : p.getLocation();
        d.elitra.azzera(); d.velElitra.azzera(); d.buonoElitra = null; d.fermoElitra = 0;
        Bukkit.getScheduler().runTask(this, () -> { if (p.isOnline()) p.setGliding(false); });
        riporta(p, d, t);
        avvisa(p, d, cosa);
    }

    /** razzo usato in volo: fino a 3 secondi e mezzo di spinta vera */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRazzo(com.destroystokyo.paper.event.player.PlayerElytraBoostEvent e) {
        Dati d = d(e.getPlayer());
        d.spintaFino = Math.max(d.spintaFino, System.currentTimeMillis() + 3800);
        d.elitra.azzera();
    }

    // ================== SPEED A PIEDI ==================

    private void corsa(Player p, Location da, Location a) {
        double dx = a.getX() - da.getX(), dz = a.getZ() - da.getZ();
        if (dx == 0 && dz == 0) return;
        Dati d = d(p);
        long ora = System.currentTimeMillis();
        GameMode g = p.getGameMode();
        if (g == GameMode.CREATIVE || g == GameMode.SPECTATOR || p.getAllowFlight() || p.isDead() || p.isInsideVehicle()
            || p.isGliding() || p.isRiptiding() || p.hasPotionEffect(PotionEffectType.DOLPHINS_GRACE) || ora < d.liberoFino) {
            d.vel.azzera(); return;
        }
        if (ghiaccio(a, 0.4)) d.ghiaccio = ora;
        // correre e saltare = 55 volte l'attributo velocita; +50% di margine
        double limite = attributo(p) * 55 * 1.5;
        if (ora - d.ghiaccio < 2500) limite *= 2.2;
        if (bedrock(p)) limite *= 1.3;
        if (d.vel.passo(Math.sqrt(dx * dx + dz * dz), limite, ora)) {
            Location t = d.buono;
            if (t == null || t.getWorld() != p.getWorld()) t = da;
            riporta(p, d, t);
            avvisa(p, d, "va troppo veloce");
        } else if (d.vel.pieno() && appoggiato(a)) d.buono = a.clone();
    }

    /** velocita vera del giocatore (pozioni, anima, plugin), contata sempre come se corresse */
    private static double attributo(Player p) {
        try {
            double v = p.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).getValue();
            return Math.max(0.13, p.isSprinting() ? v : v * 1.3);
        } catch (Throwable t) { return 0.22; }
    }

    private static boolean ghiaccio(Location l, double r) {
        World w = l.getWorld();
        if (w == null) return true;
        for (int by = giu(l.getY() - 2.2); by <= giu(l.getY()); by++)
            for (int bx = giu(l.getX() - r); bx <= giu(l.getX() + r); bx++) for (int bz = giu(l.getZ() - r); bz <= giu(l.getZ() + r); bz++) {
                String n = w.getBlockAt(bx, by, bz).getType().name();
                if (n.equals("ICE") || n.endsWith("_ICE")) return true;
            }
        return false;
    }

    // ================== BARCHE E ANIMALI ==================

    private void mezzi() {
        long ora = System.currentTimeMillis();
        boolean lag = ora - ultimoGiro > 1200; // il server si e' bloccato: ricomincio da capo
        ultimoGiro = ora;
        if (lag) for (Dati d : dati.values()) { d.vel.azzera(); d.velElitra.azzera(); d.elitra.azzera(); d.velMezzo.azzera(); d.mezzo.azzera(); }
        if (!barca && !speed) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            Dati d = d(p);
            Entity v = p.getVehicle();
            if (v == null || p.getGameMode() == GameMode.CREATIVE || !controllato(v) || v.getPassengers().isEmpty() || !v.getPassengers().get(0).equals(p)
                || v.isInsideVehicle() || legato(v)) { d.idMezzo = null; continue; }
            Location l = v.getLocation();
            Location prima = d.ultimoMezzo;
            if (!v.getUniqueId().equals(d.idMezzo) || prima == null || prima.getWorld() != l.getWorld()) {
                d.idMezzo = v.getUniqueId(); d.mezzo.azzera(); d.velMezzo.azzera();
                d.terraMezzo = null; d.buonoMezzo = l; d.ultimoMezzo = l; continue;
            }
            d.ultimoMezzo = l;
            boolean su = appoggiatoMezzo(l);
            if (su) d.terraMezzo = l;
            boolean magia = v instanceof org.bukkit.entity.LivingEntity e
                && (e.hasPotionEffect(PotionEffectType.LEVITATION) || e.hasPotionEffect(PotionEffectType.SLOW_FALLING));
            if (barca && d.mezzo.passo(su || magia || !v.hasGravity(), l.getY(), ora)) {
                Location t = d.terraMezzo != null ? d.terraMezzo : sotto(l);
                if (t != null) { scendi(p, d, v, t); avvisa(p, d, "vola con " + nome(v)); }
                continue;
            }
            if (!speed) continue;
            if (ghiaccio(l, 1.0)) d.ghiaccio = ora;
            double dx = l.getX() - prima.getX(), dz = l.getZ() - prima.getZ();
            // barca 8 b/s in acqua e 72 sul ghiaccio blu, cavallo 14,5 (circa 20 con la velocita)
            double limite = ora - d.ghiaccio < 4000 ? 90 : nome(v).equals("la barca") ? 16 : 34;
            if (d.velMezzo.passo(Math.sqrt(dx * dx + dz * dz), limite, ora)) {
                scendi(p, d, v, d.buonoMezzo != null ? d.buonoMezzo : prima); avvisa(p, d, "va troppo veloce con " + nome(v));
            } else if (d.velMezzo.pieno() && su) d.buonoMezzo = l;
        }
    }

    private static String nome(Entity v) {
        String n = v.getType().name();
        return n.contains("BOAT") || n.contains("RAFT") ? "la barca" : "l'animale";
    }

    private static boolean controllato(Entity v) {
        String n = v.getType().name();
        for (String k : new String[] {"BOAT", "RAFT", "HORSE", "DONKEY", "MULE", "CAMEL", "PIG", "STRIDER", "LLAMA", "NAUTILUS"}) if (n.contains(k)) return true;
        return false;
    }

    /** appesa a un guinzaglio (ghast felice): puo stare in aria */
    private static boolean legato(Entity v) {
        try { return Boolean.TRUE.equals(v.getClass().getMethod("isLeashed").invoke(v)); } catch (Throwable t) { return false; }
    }

    private static boolean appoggiatoMezzo(Location l) {
        World w = l.getWorld();
        for (int by = giu(l.getY() - 0.7); by <= giu(l.getY() + 0.6); by++)
            for (int bx = giu(l.getX() - 0.95); bx <= giu(l.getX() + 0.95); bx++) for (int bz = giu(l.getZ() - 0.95); bz <= giu(l.getZ() + 0.95); bz++)
                if (!w.getBlockAt(bx, by, bz).isEmpty()) return true;
        return false;
    }

    /** lo fa scendere e rimette lui e il mezzo nel posto sicuro */
    private void scendi(Player p, Dati d, Entity v, Location t) {
        d.idMezzo = null;
        v.eject();
        v.teleport(t);
        riporta(p, d, t);
    }

    private void riporta(Player p, Dati d, Location t) {
        Location dest = t.clone();
        dest.setYaw(p.getLocation().getYaw()); dest.setPitch(p.getLocation().getPitch());
        d.volte++;
        Bukkit.getScheduler().runTask(this, () -> { if (p.isOnline() && !p.isDead()) { d.mio = true; try { p.teleport(dest); } finally { d.mio = false; } } });
    }

    private void avvisa(Player p, Dati d, String cosa) {
        long ora = System.currentTimeMillis();
        if (ora - d.avviso < 10_000) return; // un avviso ogni 10 secondi
        d.avviso = ora;
        getLogger().info(p.getName() + " " + cosa + " (" + d.volte + " volte, ping " + p.getPing() + "ms)");
        String m = "§5§lAntiFly §8» §f" + p.getName() + " §7" + cosa + " §8(§f" + d.volte + "§8) §7ping §f" + p.getPing() + "ms";
        for (Player s : Bukkit.getOnlinePlayers()) if (staff(s)) s.sendMessage(m);
    }

    // ================== VOLO ==================

    /** chi resta immobile in aria non manda movimenti: lo guardo ogni mezzo secondo */
    private void fermiInAria() {
        if (!attivo && !elitra) return;
        long ora = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Dati d = d(p);
            Location l = p.getLocation();
            // con l'elytra aperta e' impossibile restare immobili in aria
            if (elitra && p.isGliding() && ora > d.spintaFino && p.getGameMode() != GameMode.CREATIVE && p.getGameMode() != GameMode.SPECTATOR && !p.getAllowFlight()
                && l.getX() == d.ultimoX && l.getZ() == d.ultimoZ && l.getY() == d.ultimaY && p.getPing() < 800 && !appoggiato(l)) {
                if (++d.fermoElitra >= 6) truccata(p, d, "vola con l'elytra truccata");
            } else d.fermoElitra = 0;
            d.ultimoX = l.getX(); d.ultimoZ = l.getZ();
            boolean uguale = Math.abs(l.getY() - d.ultimaY) < 0.01;
            d.ultimaY = l.getY();
            if (!attivo || !uguale || ora < d.liberoFino || puoVolare(p) || appoggiato(l)) { d.fermo = 0; continue; }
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
        // conta solo se ci sta davvero sopra: averne una vicino non basta
        org.bukkit.util.BoundingBox io = p.getBoundingBox();
        org.bukkit.util.BoundingBox piedi = new org.bukkit.util.BoundingBox(io.getMinX() - 0.4, io.getMinY() - 0.7, io.getMinZ() - 0.4, io.getMaxX() + 0.4, io.getMinY() + 0.3, io.getMaxZ() + 0.4);
        for (Entity e : p.getNearbyEntities(4, 4, 4)) {
            if (!e.getBoundingBox().overlaps(piedi)) continue;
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
        avvisa(p, d, "sembra volare");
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
        d.idMezzo = null;
        if (!d.mio) d.buono = null;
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
        boolean tutto = a.length == 1;
        if (tutto || a.length == 2) {
            String v = a[a.length - 1].toLowerCase(Locale.ROOT), k = tutto ? "" : a[0].toLowerCase(Locale.ROOT);
            if (v.equals("on") || v.equals("off")) {
                boolean b = v.equals("on");
                if (tutto || k.equals("fly")) attivo = b;
                if (tutto || k.equals("speed")) speed = b;
                if (tutto || k.equals("barca")) barca = b;
                if (tutto || k.equals("elytra")) elitra = b;
                getConfig().set("attivo", String.valueOf(attivo)); getConfig().set("speed", String.valueOf(speed)); getConfig().set("barca", String.valueOf(barca)); getConfig().set("elytra", String.valueOf(elitra));
                saveConfig();
                for (Dati d : dati.values()) { d.fisica.azzera(); d.vel.azzera(); d.velMezzo.azzera(); d.mezzo.azzera(); d.elitra.azzera(); d.velElitra.azzera(); d.fermo = 0; }
            }
        }
        s.sendMessage("§5§lAntiFly §8» " + stato());
        s.sendMessage("§8/antifly on|off §7tutto, §8/antifly fly|speed|barca|elytra on|off §7uno solo");
        return true;
    }
}
