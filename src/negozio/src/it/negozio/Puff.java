package it.negozio;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.*;

/** Puff: click destro = fumo bianco che va dritto e poi si allarga piano. 600 utilizzi. */
final class Puff implements Listener {

    static final int UTILIZZI = 600;
    private static final int DURATA = 22;      // tick di vita di ogni nuvoletta (~1 s)
    private static final int BASE_SOFFIO = 6;  // tick di fumo con un tiro corto

    private final NegozioPlugin plugin;
    private final NamespacedKey chiave;
    private final Map<UUID, Long> ultimo = new HashMap<>();
    private final Map<UUID, long[]> carica = new HashMap<>();   // {inizio, ultimo click, quanti click}
    private static final long RILASCIO = 300;   // ms senza click = ha lasciato
    private static final long MAX_TIRO = 3000;  // tiro massimo 3 s
    private final Particle fumo;

    Puff(NegozioPlugin plugin) {
        this.plugin = plugin;
        this.chiave = new NamespacedKey(plugin, "puff_usi");
        Particle p;
        try { p = Particle.valueOf("WHITE_SMOKE"); } catch (Throwable t) { p = Particle.valueOf("CLOUD"); }
        fumo = p;
        Bukkit.getScheduler().runTaskTimer(plugin, this::controlla, 2L, 2L);
    }

    boolean comando(CommandSender sender, String[] args) {
        if (!sender.hasPermission("negozio.admin")) { sender.sendMessage("§cNon hai il permesso."); return true; }
        if (args.length < 2 || !args[0].equalsIgnoreCase("give")) { sender.sendMessage("§eUso: /puff give <giocatore>"); return true; }
        Player t = Bukkit.getPlayerExact(args[1]);
        if (t == null) { sender.sendMessage("§cGiocatore non online."); return true; }
        for (ItemStack r : t.getInventory().addItem(crea(UTILIZZI)).values()) t.getWorld().dropItemNaturally(t.getLocation(), r);
        t.sendMessage("§f✦ Hai ricevuto la §f§lPuff§f! §7(" + UTILIZZI + " utilizzi)");
        sender.sendMessage("§aData la Puff a " + t.getName() + ".");
        return true;
    }

    private ItemStack crea(int usi) {
        ItemStack i = ItemStack.of(Material.matchMaterial("white_candle"), 1);
        ItemMeta m = i.getItemMeta();
        m.setDisplayName("§f§lPuff");
        m.getPersistentDataContainer().set(chiave, PersistentDataType.INTEGER, usi);
        m.setLore(lore(usi));
        i.setItemMeta(m);
        return i;
    }

    private static List<String> lore(int usi) {
        return Arrays.asList("§7Tieni premuto click destro per tirare,", "§7lascia per buttare fuori il fumo", "§72 click veloci: fai le §fO", "", "§7Utilizzi rimasti: §f" + usi + "§7/" + UTILIZZI);
    }

    @EventHandler
    public void onUsa(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        ItemStack i = p.getInventory().getItemInMainHand();
        if (i == null) return;
        ItemMeta m = i.getItemMeta();
        if (m == null) return;
        Integer usi = m.getPersistentDataContainer().get(chiave, PersistentDataType.INTEGER);
        if (usi == null) return;
        e.setCancelled(true); // non piazza la candela
        long ora = System.currentTimeMillis();
        Long prima = ultimo.get(p.getUniqueId());
        if (prima != null && ora - prima < 1000) return;   // pausa dopo un tiro
        long[] c = carica.get(p.getUniqueId());
        if (c == null) carica.put(p.getUniqueId(), new long[]{ora, ora, 1});
        else { if (ora - c[1] > 30) c[2]++; c[1] = ora; }   // sta tenendo premuto, o ha ricliccato (lo stesso click puo' arrivare doppio)
    }

    /** Controlla chi ha lasciato il click: piu' ha tirato, piu' fumo esce. */
    private void controlla() {
        long ora = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, long[]>> it = carica.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, long[]> en = it.next();
            long[] c = en.getValue();
            if (ora - c[1] < RILASCIO) continue;
            it.remove();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || !p.isOnline()) continue;
            ItemStack i = p.getInventory().getItemInMainHand();
            if (i == null) continue;
            ItemMeta m = i.getItemMeta();
            if (m == null) continue;
            Integer usi = m.getPersistentDataContainer().get(chiave, PersistentDataType.INTEGER);
            if (usi == null) continue;
            ultimo.put(p.getUniqueId(), ora);
            usi--;
            if (usi <= 0) {
                p.getInventory().setItemInMainHand(null);
                p.sendMessage("§7La tua §fPuff§7 è finita.");
            } else {
                m.getPersistentDataContainer().set(chiave, PersistentDataType.INTEGER, usi);
                m.setLore(lore(usi));
                i.setItemMeta(m);
                p.getInventory().setItemInMainHand(i);
            }
            double forza = Math.min(1.0, (c[1] - c[0]) / (double) MAX_TIRO);
            if (c[2] == 2) anelli(p);   // 2 click di fila = le "O"
            else soffia(p, forza);
        }
    }

    /** Nuvolette che partono dalla bocca, vanno dritte rallentando e si allargano piano. */
    private void soffia(Player p, double forza) {
        final int SOFFIO = BASE_SOFFIO + (int) Math.round(8 * forza);   // tiro lungo = esce piu' a lungo
        final double piu = 1 + 0.35 * forza;                              // e va un po' piu' lontano/largo
        final List<double[]> nuvole = new ArrayList<>(); // {eta}
        final Location[] bocca = new Location[SOFFIO];
        final Vector[] dir = new Vector[SOFFIO];
        final int[] tick = {0};
        final int[] id = new int[1];
        id[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int t = tick[0]++;
            if (t < SOFFIO && p.isOnline()) {
                Location occhi = p.getEyeLocation();
                Vector d = occhi.getDirection().normalize();
                bocca[t] = occhi.clone().add(0, -0.18, 0).add(d.clone().multiply(0.35));
                dir[t] = d;
            }
            boolean vive = false;
            for (int k = 0; k < SOFFIO; k++) {
                if (bocca[k] == null) continue;
                int eta = t - k;
                if (eta < 0 || eta > DURATA) continue;
                vive = true;
                double f = eta / (double) DURATA;              // 0 → 1
                double dist = 1.8 * piu * (1 - (1 - f) * (1 - f));   // veloce all'inizio, poi rallenta
                double larg = (0.02 + 0.32 * f * f) * piu;             // stretto, poi si allarga piano
                Location l = bocca[k].clone().add(dir[k].clone().multiply(dist)).add(0, 0.12 * f, 0);
                World w = l.getWorld();
                int n = (f < 0.6 ? 2 : 1) + (int) Math.round(forza * (f < 0.6 ? 2 : 1));                       // meno fumo alla fine
                w.spawnParticle(fumo, l, n, larg, larg * 0.7, larg, 0.0);
            }
            if (!vive && t >= SOFFIO) Bukkit.getScheduler().cancelTask(id[0]);
        }, 0L, 1L).getTaskId();
    }

    private static final int ANELLI = 3, PAUSA_ANELLI = 7, PUNTI = 18;

    /** Le "O": 3 anelli di fumo, uno dietro l'altro, che vanno avanti e si allargano piano. */
    private void anelli(Player p) {
        final double[][] a = new double[ANELLI][];   // {x,y,z, dx,dy,dz, velocita', salita, raggio, allargamento}
        final World[] mondo = new World[ANELLI];
        final int[] tick = {0};
        final int[] id = new int[1];
        id[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int t = tick[0]++;
            if (t % PAUSA_ANELLI == 0 && t / PAUSA_ANELLI < ANELLI && p.isOnline()) {
                Location o = p.getEyeLocation();
                Vector d = o.getDirection().normalize();
                int k = t / PAUSA_ANELLI;
                mondo[k] = o.getWorld();
                a[k] = new double[]{o.getX() + d.getX() * 0.6, o.getY() - 0.12 + d.getY() * 0.6, o.getZ() + d.getZ() * 0.6,
                        d.getX(), d.getY(), d.getZ(), 0.16, -0.03, 0.15, 0.018};
            }
            for (int k = 0; k < ANELLI; k++) {
                double[] r = a[k];
                int eta = t - k * PAUSA_ANELLI;
                if (r == null || eta > 16) continue;
                if (eta % 2 == 0) disegna(mondo[k], r, eta);
                // stesso movimento che il gioco da' al fumo, cosi' l'anello resta unito
                r[7] += 0.004;
                r[0] += r[3] * r[6]; r[1] += r[4] * r[6] + r[7]; r[2] += r[5] * r[6];
                r[8] += r[9];
                r[6] *= 0.96; r[7] *= 0.96; r[9] *= 0.96;
            }
            if (t > ANELLI * PAUSA_ANELLI + 16) Bukkit.getScheduler().cancelTask(id[0]);
        }, 0L, 1L).getTaskId();
    }

    private void disegna(World w, double[] r, int eta) {
        double dx = r[3], dy = r[4], dz = r[5];
        double o = Math.sqrt(dx * dx + dz * dz);
        double ux = o < 0.01 ? 1 : -dz / o, uz = o < 0.01 ? 0 : dx / o;                 // asse orizzontale dell'anello
        double vx = -uz * dy, vy = uz * dx - ux * dz, vz = ux * dy;                      // asse verticale (u x d)
        for (int i = 0; i < PUNTI; i++) {
            double g = 2 * Math.PI * (i + (eta % 4) / 4.0) / PUNTI, c = Math.cos(g), s = Math.sin(g);
            double rx = ux * c + vx * s, ry = vy * s, rz = uz * c + vz * s;
            Location l = new Location(w, r[0] + rx * r[8], r[1] + ry * r[8], r[2] + rz * r[8]);
            // quantita' 0 = una nuvoletta con questa velocita'
            w.spawnParticle(fumo, l, 0, dx * r[6] + rx * r[9], dy * r[6] + r[7] + ry * r[9], dz * r[6] + rz * r[9], 1.0);
        }
    }
}
