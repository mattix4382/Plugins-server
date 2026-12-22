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
    private final Map<UUID, long[]> carica = new HashMap<>();   // {inizio, ultimo click}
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
        return Arrays.asList("§7Tieni premuto click destro per tirare,", "§7lascia per buttare fuori il fumo", "", "§7Utilizzi rimasti: §f" + usi + "§7/" + UTILIZZI);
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
        if (c == null) carica.put(p.getUniqueId(), new long[]{ora, ora});
        else c[1] = ora;                                     // sta ancora tenendo premuto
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
            soffia(p, forza);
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
}
