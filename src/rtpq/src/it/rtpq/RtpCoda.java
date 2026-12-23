package it.rtpq;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** /rtpq: due giocatori in coda finiscono insieme nello stesso posto a caso */
public final class RtpCoda extends org.bukkit.plugin.java.JavaPlugin implements Listener {
    private static final String P = "§5§lRTPQ §8» §7";
    private static final int MIN = 500, MAX = 5000, ATTESA = 5, PROVE = 25;
    private static final long COMBATTIMENTO = 15_000, AVVISO = 60_000;

    private final LinkedHashSet<UUID> coda = new LinkedHashSet<>();
    private final Set<UUID> inPartenza = new HashSet<>();
    private final Map<UUID, Long> colpi = new HashMap<>(), avvisi = new HashMap<>();
    private final Random r = new Random();

    @Override
    public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
        // /rtp passa da HuskHomes a noi quando tutti i plugin sono partiti: cosi i suggerimenti sono i nostri
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
                Bukkit.getCommandMap().getKnownCommands().put("rtp", getCommand("rtp"));
                for (Player p : Bukkit.getOnlinePlayers()) p.updateCommands();
            } catch (Throwable t) { getLogger().warning("/rtp resta quello di HuskHomes nei suggerimenti: " + t); }
        }, 20L);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        if (c.getName().equalsIgnoreCase("rtp") && a.length == 1)
            for (String m : new String[] {"normale", "nether", "end"}) if (m.startsWith(a[0].toLowerCase(Locale.ROOT))) out.add(m);
        return out;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Solo in gioco."); return true; }
        if (c.getName().equalsIgnoreCase("rtp")) {
            World.Environment dove = mondo("/rtp " + String.join(" ", a));
            if (dove == null) p.sendMessage(R + "Scrivi §d/rtp§7, §d/rtp nether §7o §d/rtp end");
            else rtp(p, dove);
            return true;
        }
        UUID u = p.getUniqueId();
        if (inPartenza.contains(u)) { p.sendMessage(P + "§cStai già per partire."); return true; }
        if (coda.remove(u)) { p.sendMessage(P + "§cSei uscito dalla coda."); return true; }
        String no = motivo(p);
        if (no != null) { p.sendMessage(P + "§c" + no); return true; }
        coda.add(u);
        if (coda.size() < 2) {
            p.sendMessage(P + "§aSei in coda! §7Aspetto un altro giocatore. §8(/rtpq per uscire)");
            long ora = System.currentTimeMillis();
            if (ora - avvisi.getOrDefault(u, 0L) >= AVVISO) {
                avvisi.put(u, ora);
                for (Player q : Bukkit.getOnlinePlayers())
                    if (!q.getUniqueId().equals(u)) q.sendMessage(P + "§f" + p.getName() + " §7cerca uno sfidante! Scrivi §d/rtpq");
            }
        }
        abbina();
        return true;
    }

    /** perché non può andare in coda o partire (null = può) */
    private String motivo(Player p) {
        if (p.isDead()) return "Sei morto.";
        if (p.getGameMode() != GameMode.SURVIVAL) return "Devi essere in survival.";
        if (p.getWorld().getName().toLowerCase(Locale.ROOT).startsWith("duelli")) return "Non puoi farlo durante un duel.";
        if (System.currentTimeMillis() - colpi.getOrDefault(p.getUniqueId(), 0L) < COMBATTIMENTO) return "Sei in combattimento.";
        return null;
    }

    /** prende i primi due della coda che possono partire */
    private void abbina() {
        while (coda.size() >= 2) {
            Player x = null, y = null;
            for (UUID u : new ArrayList<>(coda)) {
                Player p = Bukkit.getPlayer(u);
                String no = p == null ? "" : motivo(p);
                if (no != null) {
                    coda.remove(u);
                    if (p != null) p.sendMessage(P + "§cSei uscito dalla coda: " + no);
                    continue;
                }
                if (x == null) x = p; else { y = p; break; }
            }
            if (y == null) return;
            coda.remove(x.getUniqueId()); coda.remove(y.getUniqueId());
            inPartenza.add(x.getUniqueId()); inPartenza.add(y.getUniqueId());
            x.sendMessage(P + "§aTrovato: §f" + y.getName() + "§a! §7Cerco un posto...");
            y.sendMessage(P + "§aTrovato: §f" + x.getName() + "§a! §7Cerco un posto...");
            cerca(x.getUniqueId(), y.getUniqueId(), 0);
        }
    }

    // ---------------- ricerca del posto (chunk caricati senza bloccare il server) ----------------
    private void cerca(UUID a, UUID b, int prova) {
        if (!pronti(a, b)) return;
        if (prova >= PROVE) { annulla(a, b, "Non ho trovato un posto sicuro, riprova."); return; }
        World w = Bukkit.getWorlds().get(0);
        Location centro = w.getWorldBorder().getCenter();
        double max = Math.min(MAX, w.getWorldBorder().getSize() / 2 - 64), min = Math.min(MIN, max / 2);
        if (max < 32) { annulla(a, b, "Il mondo è troppo piccolo."); return; }
        // raggio con la radice: posti sparsi in modo uguale; diviso radice di 2 non serve, il cerchio sta nel bordo
        double ang = r.nextDouble() * Math.PI * 2, d = Math.sqrt(min * min + r.nextDouble() * (max * max - min * min));
        int cx = ((int) Math.floor(centro.getX() + Math.cos(ang) * d)) >> 4, cz = ((int) Math.floor(centro.getZ() + Math.sin(ang) * d)) >> 4;
        CompletableFuture.allOf(w.getChunkAtAsync(cx, cz, true), w.getChunkAtAsync(cx + 1, cz, true)).whenComplete((v, err) -> {
            if (!isEnabled()) return;
            Bukkit.getScheduler().runTask(this, () -> {
                // 20 blocchi di distanza, uno di fronte all'altro
                Location la = err != null ? null : posto(w, cx * 16 + 2, cz * 16 + 8, -90f);
                Location lb = la == null ? null : posto(w, cx * 16 + 22, cz * 16 + 8, 90f);
                if (lb == null || Math.abs(la.getY() - lb.getY()) > 6) { cerca(a, b, prova + 1); return; }
                conta(a, b, la, lb, ATTESA);
            });
        });
    }

    private static Location posto(World w, int x, int z, float yaw) {
        Block b = w.getHighestBlockAt(x, z);
        String t = b.getType().name();
        for (String no : new String[] {"AIR", "WATER", "LAVA", "LEAVES", "ICE", "CACTUS", "MAGMA", "POWDER_SNOW", "FIRE", "KELP", "SEAGRASS", "DRIPSTONE", "BAMBOO", "TRAPDOOR"})
            if (t.contains(no)) return null;
        return new Location(w, x + 0.5, b.getY() + 1, z + 0.5, yaw, 0f);
    }

    // ---------------- conto alla rovescia e partenza ----------------
    private void conta(UUID a, UUID b, Location la, Location lb, int sec) {
        if (!pronti(a, b)) return;
        Player x = Bukkit.getPlayer(a), y = Bukkit.getPlayer(b);
        if (sec > 0) {
            x.sendMessage(P + "§7Parti tra §d" + sec); y.sendMessage(P + "§7Parti tra §d" + sec);
            Bukkit.getScheduler().runTaskLater(this, () -> conta(a, b, la, lb, sec - 1), 20L);
            return;
        }
        Location prima = x.getLocation();
        x.leaveVehicle(); y.leaveVehicle();
        if (!x.teleport(la)) { annulla(a, b, "Teletrasporto bloccato."); return; }
        if (!y.teleport(lb)) { x.teleport(prima); annulla(a, b, "Teletrasporto bloccato."); return; }
        inPartenza.remove(a); inPartenza.remove(b);
        for (Player p : new Player[] {x, y}) {
            p.setNoDamageTicks(60);
            p.sendMessage(P + "§aSiete arrivati! §7Il tuo avversario è §f" + (p == x ? y : x).getName() + "§7, a 20 blocchi da te.");
            p.playSound(p.getLocation(), "minecraft:entity.enderman.teleport", 1f, 1f);
        }
    }

    /** controlla che possano ancora partire; se uno no, l'altro torna primo in coda */
    private boolean pronti(UUID a, UUID b) {
        Player x = Bukkit.getPlayer(a), y = Bukkit.getPlayer(b);
        String nx = x == null ? "è uscito" : motivo(x), ny = y == null ? "è uscito" : motivo(y);
        if (nx == null && ny == null) return true;
        inPartenza.remove(a); inPartenza.remove(b);
        if (x != null && nx != null) x.sendMessage(P + "§cAnnullato: " + nx);
        if (y != null && ny != null) y.sendMessage(P + "§cAnnullato: " + ny);
        if (nx == null) primo(x); else if (ny == null) primo(y);
        return false;
    }

    private void primo(Player p) {
        List<UUID> resto = new ArrayList<>(coda);
        coda.clear(); coda.add(p.getUniqueId()); coda.addAll(resto);
        p.sendMessage(P + "§eL'altro non può più partire: §7sei di nuovo primo in coda.");
        abbina();
    }

    private void annulla(UUID a, UUID b, String perche) {
        for (UUID u : new UUID[] {a, b}) {
            inPartenza.remove(u);
            Player p = Bukkit.getPlayer(u);
            if (p != null) p.sendMessage(P + "§c" + perche);
        }
    }

    // ---------------- /rtp end, /rtp nether, /rtp normale ----------------
    private static final String R = "§5§lRTP §8» §7";
    private final Set<UUID> cercando = new HashSet<>();

    /** /rtp da solo porta sempre nel mondo normale, anche se sei nel Nether o nell'End */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void comandoRtp(PlayerCommandPreprocessEvent e) {
        World.Environment dove = mondo(e.getMessage());
        if (dove == null) return;
        e.setCancelled(true);
        rtp(e.getPlayer(), dove);
    }

    private void rtp(Player p, World.Environment dove) {
        String no = p.isDead() ? "Sei morto."
            : p.getWorld().getName().toLowerCase(Locale.ROOT).startsWith("duelli") ? "Non puoi farlo durante un duel."
            : System.currentTimeMillis() - colpi.getOrDefault(p.getUniqueId(), 0L) < COMBATTIMENTO ? "Sei in combattimento."
            : inPartenza.contains(p.getUniqueId()) ? "Stai già per partire con /rtpq." : null;
        if (no != null) { p.sendMessage(R + "§c" + no); return; }
        World w = null;
        for (World x : Bukkit.getWorlds()) if (x.getEnvironment() == dove && !x.getName().toLowerCase(Locale.ROOT).startsWith("duelli") && !x.getName().contains("sistemaend")) { w = x; break; }
        if (w == null) { p.sendMessage(R + "§cQuesto mondo non esiste."); return; }
        if (!cercando.add(p.getUniqueId())) { p.sendMessage(R + "§cSto già cercando un posto."); return; }
        p.sendMessage(R + "Cerco un posto sicuro...");
        cercaRtp(p.getUniqueId(), w, 0);
    }

    static World.Environment mondo(String messaggio) {
        String[] a = messaggio.trim().toLowerCase(Locale.ROOT).split("\\s+");
        if (a.length > 2 || !(a[0].equals("/rtp") || a[0].equals("/huskhomes:rtp") || a[0].equals("/rtpcoda:rtp"))) return null;
        if (a.length == 1) return World.Environment.NORMAL;
        return switch (a[1]) {
            case "end", "theend", "the_end", "world_the_end" -> World.Environment.THE_END;
            case "nether", "world_nether" -> World.Environment.NETHER;
            case "normale", "normal", "overworld", "mondo", "world" -> World.Environment.NORMAL;
            default -> null;
        };
    }

    private void cercaRtp(UUID u, World w, int prova) {
        Player p = Bukkit.getPlayer(u);
        if (p == null || p.isDead()) { cercando.remove(u); return; }
        if (prova >= 60) { cercando.remove(u); p.sendMessage(R + "§cNon ho trovato un posto sicuro, riprova."); return; }
        World.Environment tipo = w.getEnvironment();
        // nell'End si parte da 1500: più vicino c'è solo l'isola del drago e il vuoto
        double min = tipo == World.Environment.THE_END ? 1500 : tipo == World.Environment.NETHER ? 300 : 500;
        double max = tipo == World.Environment.NETHER ? 6000 : 20000;
        max = Math.min(max, w.getWorldBorder().getSize() / 2 - 64);
        if (max < 32) { cercando.remove(u); p.sendMessage(R + "§cIl mondo è troppo piccolo."); return; }
        min = Math.min(min, max / 2);
        Location c = w.getWorldBorder().getCenter();
        double ang = r.nextDouble() * Math.PI * 2, d = Math.sqrt(min * min + r.nextDouble() * (max * max - min * min));
        int cx = ((int) Math.floor(c.getX() + Math.cos(ang) * d)) >> 4, cz = ((int) Math.floor(c.getZ() + Math.sin(ang) * d)) >> 4;
        w.getChunkAtAsync(cx, cz, true).whenComplete((v, err) -> {
            if (!isEnabled()) return;
            Bukkit.getScheduler().runTask(this, () -> {
                Location l = null;
                // 9 colonne del chunk, lontane dal bordo per non caricare quelli vicini
                if (err == null) for (int i = 0; i < 9 && l == null; i++) {
                    int x = cx * 16 + 3 + i % 3 * 5, z = cz * 16 + 3 + i / 3 * 5;
                    l = tipo == World.Environment.NETHER ? postoNether(w, x, z) : tipo == World.Environment.THE_END ? postoEnd(w, x, z) : posto(w, x, z, 0f);
                }
                if (l == null) { cercaRtp(u, w, prova + 1); return; }
                cercando.remove(u);
                Player q = Bukkit.getPlayer(u);
                if (q == null || q.isDead()) return;
                if (System.currentTimeMillis() - colpi.getOrDefault(u, 0L) < COMBATTIMENTO) { q.sendMessage(R + "§cAnnullato: sei in combattimento."); return; }
                q.leaveVehicle();
                if (!q.teleport(l)) { q.sendMessage(R + "§cTeletrasporto bloccato."); return; }
                q.setNoDamageTicks(60);
                q.sendMessage(R + "§aArrivato! §7X §f" + l.getBlockX() + " §7Y §f" + l.getBlockY() + " §7Z §f" + l.getBlockZ());
                q.playSound(q.getLocation(), "minecraft:entity.enderman.teleport", 1f, 1f);
            });
        });
    }

    private static Location postoEnd(World w, int x, int z) {
        Block b = w.getHighestBlockAt(x, z);
        if (!b.getType().name().equals("END_STONE")) return null;
        return new Location(w, x + 0.5, b.getY() + 1, z + 0.5, 0f, 0f);
    }

    private static final Set<String> PAVIMENTO = Set.of("NETHERRACK", "SOUL_SAND", "SOUL_SOIL", "BASALT", "BLACKSTONE", "CRIMSON_NYLIUM", "WARPED_NYLIUM", "GRAVEL", "NETHER_WART_BLOCK", "WARPED_WART_BLOCK");

    /** sotto il tetto: pavimento solido, due blocchi d'aria e niente lava o fuoco intorno */
    private static Location postoNether(World w, int x, int z) {
        for (int y = 110; y > 31; y--) {
            if (!PAVIMENTO.contains(w.getBlockAt(x, y, z).getType().name())) continue;
            if (!w.getBlockAt(x, y + 1, z).getType().isAir() || !w.getBlockAt(x, y + 2, z).getType().isAir()) continue;
            boolean ok = true;
            for (int dx = -2; dx <= 2 && ok; dx++) for (int dz = -2; dz <= 2 && ok; dz++) for (int dy = 0; dy <= 2 && ok; dy++) {
                String t = w.getBlockAt(x + dx, y + dy, z + dz).getType().name();
                if (t.contains("LAVA") || t.contains("FIRE") || t.equals("MAGMA_BLOCK")) ok = false;
            }
            if (ok) return new Location(w, x + 0.5, y + 1, z + 0.5, 0f, 0f);
        }
        return null;
    }

    // ---------------- combattimento e uscita ----------------
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void colpo(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v)) return;
        Entity d = e.getDamager();
        Player k = d instanceof Player q ? q : d instanceof Projectile f && f.getShooter() instanceof Player q2 ? q2 : null;
        if (k == null || k.getUniqueId().equals(v.getUniqueId())) return;
        long ora = System.currentTimeMillis();
        colpi.put(v.getUniqueId(), ora); colpi.put(k.getUniqueId(), ora);
    }

    @EventHandler
    public void esce(PlayerQuitEvent e) {
        UUID u = e.getPlayer().getUniqueId();
        coda.remove(u); colpi.remove(u); cercando.remove(u);
    }
}
