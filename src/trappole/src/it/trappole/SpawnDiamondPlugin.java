package it.trappole;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

/**
 * /spawndiamond : mette 2x2 diamanti 4 blocchi davanti a te.
 * /spawndebris  : mette 2x2 ancient debris 4 blocchi davanti a te.
 * /xray         : vedi tutti i minerali (la pietra intorno a te diventa vetro, solo per te).
 * Solo per Mattix4382 e _D4NYY_.
 */
public final class SpawnDiamondPlugin extends JavaPlugin implements Listener {

    private static final Set<String> PADRONI = Set.of("mattix4382", "_d4nyy_");
    private static final int RAGGIO = 20;

    /** blocchi che con /xray diventano vetro */
    private static final Set<String> NASCOSTI = Set.of(
            "STONE", "DEEPSLATE", "COBBLED_DEEPSLATE", "TUFF", "GRANITE", "DIORITE", "ANDESITE", "CALCITE",
            "DIRT", "COARSE_DIRT", "ROOTED_DIRT", "GRAVEL", "SAND", "RED_SAND", "SANDSTONE", "RED_SANDSTONE",
            "CLAY", "TERRACOTTA", "SMOOTH_BASALT", "DRIPSTONE_BLOCK", "MOSS_BLOCK",
            "NETHERRACK", "BASALT", "BLACKSTONE", "SOUL_SAND", "SOUL_SOIL", "MAGMA_BLOCK", "END_STONE", "BEDROCK");

    /** per ogni giocatore con /xray attivo: blocchi già trasformati e ultimo centro */
    private static final class Stato {
        final Set<Long> cambiati = new HashSet<>();
        String mondo; int cx, cy, cz;
    }
    private final Map<UUID, Stato> attivi = new HashMap<>();
    private BlockData vetro;

    @Override
    public void onEnable() {
        vetro = Bukkit.createBlockData(Material.matchMaterial("glass"));
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Map.Entry<UUID, Stato> e : new ArrayList<>(attivi.entrySet())) {
                Player p = Bukkit.getPlayer(e.getKey());
                if (p == null) { attivi.remove(e.getKey()); continue; }
                aggiorna(p, e.getValue(), false);
            }
        }, 40L, 40L);
    }

    @Override
    public void onDisable() {
        for (Map.Entry<UUID, Stato> e : attivi.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null) ripristina(p, e.getValue());
        }
        attivi.clear();
    }

    private static boolean ePadrone(CommandSender s) {
        return s instanceof Player p && PADRONI.contains(p.getName().toLowerCase(Locale.ROOT));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!ePadrone(sender)) { sender.sendMessage("§cComando sconosciuto."); return true; }
        Player p = (Player) sender;
        if (command.getName().equalsIgnoreCase("xray")) { xray(p); return true; }
        if (command.getName().equalsIgnoreCase("cleardebris")) { pulisci(p, args, Set.of(Material.matchMaterial("ancient_debris")), "ancient debris", "/cleardebris"); return true; }
        if (command.getName().equalsIgnoreCase("cleardiamond")) { pulisci(p, args, Set.of(Material.matchMaterial("diamond_ore"), Material.matchMaterial("deepslate_diamond_ore")), "diamanti", "/cleardiamond"); return true; }
        if (command.getName().equalsIgnoreCase("spawndebris")) { spawnTrappola(p, true); return true; }
        spawnTrappola(p, false);
        return true;
    }

    // ================== /spawndiamond ==================

    private void spawnTrappola(Player p, boolean debris) {
        Location l = p.getLocation();
        double yaw = ((l.getYaw() % 360) + 360) % 360;
        int dx = 0, dz = 0;
        if (yaw >= 315 || yaw < 45) dz = 1;
        else if (yaw < 135) dx = -1;
        else if (yaw < 225) dz = -1;
        else dx = 1;
        int lx = -dz, lz = dx;
        Block piedi = p.getWorld().getBlockAt(l.getBlockX(), l.getBlockY(), l.getBlockZ());
        Block base = piedi.getRelative(dx * 4, 0, dz * 4);
        Material m = Material.matchMaterial(debris ? "ancient_debris" : (base.getY() < 0 ? "deepslate_diamond_ore" : "diamond_ore"));
        // mai sopra una cassa (perderebbe tutto quello che c'e dentro) o la bedrock
        for (int lato = 0; lato <= 1; lato++) for (int su = 0; su <= 1; su++) {
            Block q = base.getRelative(lx * lato, su, lz * lato);
            boolean roccia = q.getType().name().equals("BEDROCK");
            if (roccia || q.getState() instanceof org.bukkit.inventory.InventoryHolder) {
                p.sendMessage("§c◆ Lì c'è " + (roccia ? "la bedrock" : "una cassa o simili") + ": spostati un po'.");
                return;
            }
        }
        for (int lato = 0; lato <= 1; lato++)
            for (int su = 0; su <= 1; su++)
                base.getRelative(lx * lato, su, lz * lato).setType(m);
        if (debris) p.sendMessage("§6◆ §7Ancient debris trappola messi a 4 blocchi davanti a te §8(" + base.getX() + " " + base.getY() + " " + base.getZ() + ")");
        else p.sendMessage("§b◆ §7Diamanti trappola messi a 4 blocchi davanti a te §8(" + base.getX() + " " + base.getY() + " " + base.getZ() + ")");
    }

    // ================== /cleardebris ==================

    /** Toglie i blocchi 2x2 di ancient debris (quelli messi con /spawndebris) intorno a te. */
    private void pulisci(Player p, String[] args, Set<Material> tipi, String nome, String cmd) {
        int raggio = 40;
        if (args.length >= 1) {
            try { raggio = Math.max(5, Math.min(100, Integer.parseInt(args[0]))); }
            catch (NumberFormatException e) { p.sendMessage("§cUso: §f" + cmd + " [raggio] §7(da 5 a 100, normale 40)"); return; }
        }
        World w = p.getWorld();
        Location l = p.getLocation();
        int x0 = l.getBlockX(), y0 = l.getBlockY(), z0 = l.getBlockZ();
        int yMin = Math.max(w.getMinHeight(), y0 - 32), yMax = Math.min(w.getMaxHeight() - 1, y0 + 32);

        // 1) trovo tutti i debris vicini
        Set<Long> trovati = new HashSet<>();
        for (int x = x0 - raggio; x <= x0 + raggio; x++)
            for (int z = z0 - raggio; z <= z0 + raggio; z++)
                for (int y = yMin; y <= yMax; y++)
                    if (tipi.contains(w.getBlockAt(x, y, z).getType())) trovati.add(chiave(x, y, z));

        // 2) tengo solo quelli che formano un quadrato 2x2 in piedi (la forma di /spawndebris)
        Set<Long> finti = new HashSet<>();
        List<int[]> blocchi = new ArrayList<>();
        int[][] lati = {{1, 0}, {0, 1}};
        for (int x = x0 - raggio; x <= x0 + raggio; x++)
            for (int z = z0 - raggio; z <= z0 + raggio; z++)
                for (int y = yMin; y <= yMax; y++) {
                    if (!trovati.contains(chiave(x, y, z))) continue;
                    for (int[] a : lati) {
                        int ax = a[0], az = a[1];
                        if (trovati.contains(chiave(x + ax, y, z + az)) && trovati.contains(chiave(x, y + 1, z))
                                && trovati.contains(chiave(x + ax, y + 1, z + az))) {
                            int[][] q = {{x, y, z}, {x + ax, y, z + az}, {x, y + 1, z}, {x + ax, y + 1, z + az}};
                            for (int[] b : q) if (finti.add(chiave(b[0], b[1], b[2]))) blocchi.add(b);
                        }
                    }
                }

        // 3) li sostituisco con il blocco che c'è più spesso intorno (pietra, netherrack, aria...)
        int[][] vicini = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
        for (int[] b : blocchi) {
            Map<Material, Integer> conta = new HashMap<>();
            for (int r = 1; r <= 2; r++)
                for (int[] v : vicini) {
                    int vx = b[0] + v[0] * r, vy = b[1] + v[1] * r, vz = b[2] + v[2] * r;
                    if (finti.contains(chiave(vx, vy, vz))) continue;
                    Material m = w.getBlockAt(vx, vy, vz).getType();
                    if (tipi.contains(m)) continue;
                    conta.merge(m, 1, Integer::sum);
                }
            Material scelto = Material.matchMaterial(w.getName().endsWith("_nether") ? "netherrack" : "stone");
            int max = 0;
            for (Map.Entry<Material, Integer> e : conta.entrySet())
                if (e.getValue() > max) { max = e.getValue(); scelto = e.getKey(); }
            w.getBlockAt(b[0], b[1], b[2]).setType(scelto);
        }
        p.sendMessage("§6◆ §7Tolti §f" + blocchi.size() + " §7blocchi di " + nome + " finti (2x2) entro §f" + raggio + " §7blocchi da te.");
    }

    // ================== /xray ==================

    private void xray(Player p) {
        Stato s = attivi.remove(p.getUniqueId());
        if (s != null) {
            ripristina(p, s);
            p.sendMessage("§b◆ §7X-ray §cdisattivato§7.");
            return;
        }
        s = new Stato();
        attivi.put(p.getUniqueId(), s);
        aggiorna(p, s, true);
        p.sendMessage("§b◆ §7X-ray §aattivato§7: la pietra intorno a te (raggio " + RAGGIO + ") è vetro, solo per te. Riscrivi §f/xray §7per spegnerlo.");
    }

    private static long chiave(int x, int y, int z) {
        return (((long) x & 0x3FFFFFF) << 38) | (((long) z & 0x3FFFFFF) << 12) | ((long) y & 0xFFF);
    }

    /** Trasforma in vetro (solo per quel giocatore) la pietra intorno, se si è spostato. */
    private void aggiorna(Player p, Stato s, boolean forza) {
        Location l = p.getLocation();
        World w = l.getWorld();
        int x0 = l.getBlockX(), y0 = l.getBlockY(), z0 = l.getBlockZ();
        boolean altroMondo = s.mondo == null || !s.mondo.equals(w.getName());
        int spostamento = Math.max(Math.abs(x0 - s.cx), Math.max(Math.abs(y0 - s.cy), Math.abs(z0 - s.cz)));
        if (!forza && !altroMondo && spostamento < 5) return;
        if (altroMondo || spostamento > 60 || s.cambiati.size() > 400_000) s.cambiati.clear();
        s.mondo = w.getName(); s.cx = x0; s.cy = y0; s.cz = z0;
        int yMin = Math.max(w.getMinHeight(), y0 - RAGGIO), yMax = Math.min(w.getMaxHeight() - 1, y0 + RAGGIO);
        for (int x = x0 - RAGGIO; x <= x0 + RAGGIO; x++)
            for (int z = z0 - RAGGIO; z <= z0 + RAGGIO; z++)
                for (int y = yMin; y <= yMax; y++) {
                    long k = chiave(x, y, z);
                    if (s.cambiati.contains(k)) continue;
                    Block b = w.getBlockAt(x, y, z);
                    if (!NASCOSTI.contains(b.getType().name())) continue;
                    p.sendBlockChange(new Location(w, x, y, z), vetro);
                    s.cambiati.add(k);
                }
    }

    /** Rimette i blocchi veri. */
    private void ripristina(Player p, Stato s) {
        World w = p.getWorld();
        if (s.mondo == null || !s.mondo.equals(w.getName())) return;
        for (long k : s.cambiati) {
            int x = (int) (k >> 38), z = (int) ((k << 26) >> 38), y = (int) ((k << 52) >> 52);
            Block b = w.getBlockAt(x, y, z);
            p.sendBlockChange(new Location(w, x, y, z), b.getBlockData());
        }
        s.cambiati.clear();
    }

    @EventHandler
    public void onEsce(PlayerQuitEvent e) {
        attivi.remove(e.getPlayer().getUniqueId());
    }
}
