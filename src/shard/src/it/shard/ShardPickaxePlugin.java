package it.shard;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Shard Pickaxe 3x3 e 5x5: scavano un quadrato centrato sul blocco rotto,
 * con effetto viola e suono di ametista. Durano 3 giorni e poi spariscono.
 *
 * Shard Axe: taglia tutto l'albero con un colpo. Dura 3 giorni.
 *
 * /shardpickaxe give <giocatore> <3|5|axe>   (console o op)
 */
public final class ShardPickaxePlugin extends JavaPlugin implements Listener {

    private static final long DURATA_MS = 3L * 24 * 60 * 60 * 1000;
    private static final DateTimeFormatter FORMATO =
            DateTimeFormatter.ofPattern("dd/MM 'alle' HH:mm").withZone(ZoneId.of("Europe/Rome"));
    private static final Set<String> VIETATI = new HashSet<>(Arrays.asList(
            "BEDROCK", "BARRIER", "END_PORTAL", "END_PORTAL_FRAME", "END_GATEWAY", "NETHER_PORTAL",
            "COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK", "REPEATING_COMMAND_BLOCK", "STRUCTURE_BLOCK", "JIGSAW",
            "SPAWNER", "TRIAL_SPAWNER", "VAULT", "REINFORCED_DEEPSLATE", "LIGHT",
            "CHEST", "TRAPPED_CHEST", "BARREL", "ENDER_CHEST", "WATER", "LAVA"));

    /** tipo salvato nell'oggetto: 3 e 5 sono i picconi, 1 e' l'ascia */
    private static final int ASCIA = 1;
    private static final int MAX_TRONCHI = 400;   // l'albero piu' grande
    private static final int LARGO = 8;           // quanto lontano (di lato) cerco i rami
    private static final int MIN_FOGLIE = 4;      // meno foglie naturali = e' una casa, non un albero

    private NamespacedKey chiaveTipo, chiaveScadenza;
    private final Set<UUID> staScavando = new HashSet<>();
    private Particle particella;

    @Override
    public void onEnable() {
        chiaveTipo = new NamespacedKey(this, "tipo");
        chiaveScadenza = new NamespacedKey(this, "scadenza");
        try { particella = Particle.valueOf("WITCH"); } catch (Throwable t) {
            try { particella = Particle.valueOf("PORTAL"); } catch (Throwable ignored) { particella = null; }
        }
        Bukkit.getPluginManager().registerEvents(this, this);
        // ogni 30 secondi controllo se qualche piccone è scaduto
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                controlla(p, p.getInventory());
                try { controlla(p, p.getEnderChest()); } catch (Throwable ignored) { }
                aggiornaLore(p);
            }
        }, 200L, 600L);
        // ogni secondo: tempo rimasto nella barra sopra la hotbar
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                ItemStack i = p.getInventory().getItemInMainHand();
                int t = tipo(i);
                if (t == 0) continue;
                long resta = scadenza(i) - System.currentTimeMillis();
                if (resta <= 0) continue;
                String colore = resta < 3600_000L ? "§c" : "§f";
                try {
                    p.sendActionBar(net.kyori.adventure.text.Component.text(
                            "§d✦ " + nome(t) + " §7- tempo rimasto: " + colore + tempo(resta, true)));
                } catch (Throwable ignored) { }
            }
        }, 40L, 20L);
    }

    // ================== COMANDO ==================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("shardpickaxe.admin")) { sender.sendMessage("§cNon hai il permesso."); return true; }
        if (args.length < 3 || !args[0].equalsIgnoreCase("give")) {
            sender.sendMessage("§eUso: /shardpickaxe give <giocatore> <3|5|axe>");
            return true;
        }
        Player t = Bukkit.getPlayerExact(args[1]);
        if (t == null) { sender.sendMessage("§cGiocatore non online."); return true; }
        int tipo = args[2].equalsIgnoreCase("axe") ? ASCIA : args[2].startsWith("5") ? 5 : 3;
        for (org.bukkit.inventory.ItemStack r : t.getInventory().addItem(crea(tipo)).values()) t.getWorld().dropItemNaturally(t.getLocation(), r);
        t.sendMessage("§d✦ §fHai ricevuto " + (tipo == ASCIA ? "la" : "lo") + " §d§l" + nome(tipo) + "§f! Dura §d3 giorni§f.");
        suono(t.getLocation(), t, 1.2f);
        sender.sendMessage("§aDato: " + nome(tipo) + " a " + t.getName() + ".");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) out.add("give");
        else if (args.length == 2) for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        else if (args.length == 3) { out.add("3"); out.add("5"); out.add("axe"); }
        return out;
    }

    private static String nome(int tipo) { return tipo == ASCIA ? "Shard Axe" : "Shard Pickaxe " + tipo + "x" + tipo; }

    private ItemStack crea(int tipo) {
        Material m = Material.matchMaterial(tipo == ASCIA ? "netherite_axe" : "netherite_pickaxe");
        ItemStack i = ItemStack.of(m, 1);
        incanta(i, "efficiency", 5);
        if (tipo == ASCIA) { incanta(i, "unbreaking", 3); incanta(i, "mending", 1); }
        long scade = System.currentTimeMillis() + DURATA_MS;
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName("§d§l" + nome(tipo));
        meta.setLore(righe(tipo, scade));
        if (tipo != ASCIA) meta.setUnbreakable(true); // l'ascia si consuma: ha unbreaking e mending
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(chiaveTipo, PersistentDataType.INTEGER, tipo);
        pdc.set(chiaveScadenza, PersistentDataType.LONG, scade);
        i.setItemMeta(meta);
        return i;
    }

    private static List<String> righe(int tipo, long scade) {
        List<String> lore = new ArrayList<>();
        if (tipo == ASCIA) lore.add("§7Taglia §dtutto l'albero §7con un colpo");
        else lore.add("§7Scava §d" + tipo + "x" + tipo + " §7blocchi alla volta");
        lore.add("");
        long resta = scade - System.currentTimeMillis();
        lore.add("§7Tempo rimasto: " + (resta < 3600_000L ? "§c" : "§f") + tempo(Math.max(0, resta), false));
        lore.add("§7Scade il §f" + FORMATO.format(Instant.ofEpochMilli(scade)));
        lore.add(tipo == ASCIA ? "§8Dopo 3 giorni si distrugge da sola" : "§8Dopo 3 giorni si distrugge da solo");
        return lore;
    }

    /** es. 5h 12m 03s (oppure 5h 12m senza secondi) */
    private static String tempo(long ms, boolean secondi) {
        long s = ms / 1000;
        long g = s / 86400, h = (s % 86400) / 3600, m = (s % 3600) / 60, sec = s % 60;
        String out = g > 0 ? g + "g " + h + "h " + m + "m" : h > 0 ? h + "h " + m + "m" : m + "m";
        if (secondi) out += " " + (sec < 10 ? "0" : "") + sec + "s";
        return out;
    }

    private long scadenza(ItemStack i) {
        ItemMeta m = i.getItemMeta();
        if (m == null) return 0;
        Long s = m.getPersistentDataContainer().get(chiaveScadenza, PersistentDataType.LONG);
        return s == null ? 0 : s;
    }

    /** Aggiorna la riga "Tempo rimasto" dei picconi nell'inventario. */
    private void aggiornaLore(Player p) {
        Inventory inv = p.getInventory();
        ItemStack[] c = inv.getContents();
        for (int s = 0; s < c.length; s++) {
            ItemStack i = c[s];
            int t = tipo(i);
            if (t == 0) continue;
            ItemMeta meta = i.getItemMeta();
            if (t != ASCIA && !"NETHERITE_PICKAXE".equals(i.getType().name())) { // vecchi 3x3 in diamante -> netherite
                ItemStack n = ItemStack.of(Material.matchMaterial("netherite_pickaxe"), 1);
                n.setItemMeta(meta);
                i = n;
                inv.setItem(s, i);
                meta = i.getItemMeta();
            }
            List<String> nuove = righe(t, scadenza(i));
            List<String> vecchie = meta.getLore();
            if (nuove.equals(vecchie)) continue;
            meta.setLore(nuove);
            i.setItemMeta(meta);
            inv.setItem(s, i);
        }
    }

    private static void incanta(ItemStack i, String k, int lv) {
        if (incanto(k) instanceof org.bukkit.enchantments.Enchantment e) i.addUnsafeEnchantment(e, lv);
    }

    private static Object incanto(String k) {
        try {
            Class<?> reg = Class.forName("org.bukkit.Registry");
            Object en = reg.getField("ENCHANTMENT").get(null);
            return reg.getMethod("get", NamespacedKey.class).invoke(en, NamespacedKey.minecraft(k));
        } catch (Throwable t) { return null; }
    }

    // ================== RICONOSCERE IL PICCONE ==================

    /** 0 = non è uno shard pickaxe, altrimenti 3 o 5 */
    private int tipo(ItemStack i) {
        if (i == null || i.isEmpty()) return 0;
        ItemMeta m = i.getItemMeta();
        if (m == null) return 0;
        Integer t = m.getPersistentDataContainer().get(chiaveTipo, PersistentDataType.INTEGER);
        return t == null ? 0 : t;
    }

    private boolean scaduto(ItemStack i) {
        ItemMeta m = i.getItemMeta();
        if (m == null) return false;
        Long s = m.getPersistentDataContainer().get(chiaveScadenza, PersistentDataType.LONG);
        return s != null && System.currentTimeMillis() >= s;
    }

    /** Toglie i picconi scaduti da un inventario. */
    private void controlla(Player proprietario, Inventory inv) {
        if (inv == null) return;
        ItemStack[] c = inv.getContents();
        for (int s = 0; s < c.length; s++) {
            int t = tipo(c[s]);
            if (t != 0 && scaduto(c[s])) {
                inv.setItem(s, null);
                if (proprietario != null) {
                    proprietario.sendMessage(t == ASCIA ? "§d✦ §7La tua §d§lShard Axe §7è scaduta e si è frantumata."
                            : "§d✦ §7Il tuo §d§lShard Pickaxe §7è scaduto e si è frantumato.");
                    try { proprietario.playSound(proprietario.getLocation(), "minecraft:block.amethyst_block.break", 1f, 0.8f); } catch (Throwable ignored) { }
                }
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onApri(InventoryOpenEvent e) {
        HumanEntity h = e.getPlayer();
        controlla(h instanceof Player p ? p : null, e.getInventory());
    }

    // ================== SCAVO ==================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRompi(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (staScavando.contains(p.getUniqueId())) return; // blocchi rotti da noi
        ItemStack attrezzo = p.getInventory().getItemInMainHand();
        int tipo = tipo(attrezzo);
        if (tipo == 0) return;
        if (scaduto(attrezzo)) {
            e.setCancelled(true);
            controlla(p, p.getInventory());
            return;
        }
        if (tipo == ASCIA) { taglia(p, e.getBlock(), attrezzo); return; }
        Block centro = e.getBlock();
        int r = tipo / 2; // 1 per il 3x3, 2 per il 5x5
        Location occhi = p.getLocation();
        float pitch = occhi.getPitch();
        double yaw = ((occhi.getYaw() % 360) + 360) % 360;
        boolean pavimento = pitch > 50 || pitch < -50;          // guarda su o giù: quadrato orizzontale
        boolean versoX = (yaw >= 45 && yaw < 135) || (yaw >= 225 && yaw < 315);

        List<Block> blocchi = new ArrayList<>();
        for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) {
            if (a == 0 && b == 0) continue;
            Block x;
            if (pavimento) x = centro.getRelative(a, 0, b);
            else if (versoX) x = centro.getRelative(0, a, b);
            else x = centro.getRelative(a, b, 0);
            if (puoRompere(x)) blocchi.add(x);
        }

        effetto(centro);
        staScavando.add(p.getUniqueId());
        try {
            for (Block x : blocchi) {
                // chiedo agli altri plugin se quel blocco si può rompere (protezioni, duelli, ecc.)
                BlockBreakEvent prova = new BlockBreakEvent(x, p);
                Bukkit.getPluginManager().callEvent(prova);
                if (prova.isCancelled()) continue;
                effetto(x);
                x.breakNaturally(attrezzo);
            }
        } finally {
            staScavando.remove(p.getUniqueId());
        }
        suono(centro.getLocation(), null, 1.6f);
    }

    // ================== ALBERI ==================

    /** oak_log -> oak_log, crimson_stem -> crimson_stem, tutto il resto null */
    static String tronco(String n) {
        if (n.startsWith("STRIPPED_")) return null;
        if (n.endsWith("_LOG") || n.equals("CRIMSON_STEM") || n.equals("WARPED_STEM")) return n;
        return null;
    }

    /** foglie cresciute da sole (quelle piazzate a mano non contano), o la chioma dei funghi del Nether */
    private static boolean fogliaNaturale(Block b) {
        String n = b.getType().name();
        if (n.equals("NETHER_WART_BLOCK") || n.equals("WARPED_WART_BLOCK")) return true;
        if (!n.endsWith("_LEAVES")) return false;
        return b.getBlockData() instanceof org.bukkit.block.data.type.Leaves l && !l.isPersistent();
    }

    private void taglia(Player p, Block centro, ItemStack ascia) {
        String specie = tronco(centro.getType().name());
        if (specie == null) return; // non e' un tronco: si comporta da ascia normale
        Location o = centro.getLocation();
        int ox = o.getBlockX(), oz = o.getBlockZ();
        // tutti i tronchi uguali attaccati (anche in diagonale)
        Map<Location, Block> tronchi = new LinkedHashMap<>();
        Map<Location, Block> foglie = new LinkedHashMap<>();
        ArrayDeque<Block> coda = new ArrayDeque<>();
        tronchi.put(o, centro);
        coda.add(centro);
        while (!coda.isEmpty() && tronchi.size() < MAX_TRONCHI) {
            Block b = coda.poll();
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
                if (x == 0 && y == 0 && z == 0) continue;
                Block v = b.getRelative(x, y, z);
                Location l = v.getLocation();
                if (Math.abs(l.getBlockX() - ox) > LARGO || Math.abs(l.getBlockZ() - oz) > LARGO) continue;
                if (specie.equals(v.getType().name())) {
                    if (tronchi.size() < MAX_TRONCHI && tronchi.putIfAbsent(l, v) == null) coda.add(v);
                } else if (!foglie.containsKey(l) && fogliaNaturale(v)) foglie.put(l, v);
            }
        }
        if (foglie.size() < MIN_FOGLIE) return; // casa o tronchi piazzati: rompe solo quello colpito
        tronchi.remove(o); // quello colpito lo rompe il gioco

        Map<Material, Integer> bottino = new LinkedHashMap<>();
        effetto(centro);
        int n = 0;
        staScavando.add(p.getUniqueId());
        try {
            for (Block x : tronchi.values()) {
                BlockBreakEvent prova = new BlockBreakEvent(x, p);
                Bukkit.getPluginManager().callEvent(prova);
                if (prova.isCancelled() || !specie.equals(x.getType().name())) continue; // protetto, o gia' tolto da un altro plugin
                for (ItemStack d : x.getDrops(ascia)) bottino.merge(d.getType(), d.getAmount(), Integer::sum);
                if (n++ < 60) effetto(x);
                x.setType(Material.AIR);
            }
        } finally {
            staScavando.remove(p.getUniqueId());
        }
        // tutto il legno cade in un punto solo, vicino a chi taglia
        for (Map.Entry<Material, Integer> b : bottino.entrySet()) {
            int q = b.getValue();
            while (q > 0) {
                int s = Math.min(64, q);
                centro.getWorld().dropItemNaturally(o, ItemStack.of(b.getKey(), s));
                q -= s;
            }
        }
        suono(o, null, 1.6f);
        String nf = null;
        for (Block f : foglie.values()) { nf = f.getType().name(); if (nf.endsWith("_LEAVES")) break; }
        if (nf != null && nf.endsWith("_LEAVES")) {
            List<Block> semi = new ArrayList<>(foglie.values());
            // aspetto che il gioco capisca quali foglie sono rimaste senza tronco: cosi' non tocco gli alberi vicini
            Bukkit.getScheduler().runTaskLater(this, () -> cadonoFoglie(semi, 6), 15L);
        }
    }

    /** toglie solo le foglie rimaste senza tronco (distanza 7), con i drop normali: alberelli, mele, bastoncini */
    private void cadonoFoglie(List<Block> partenza, int passi) {
        Map<Location, Block> viste = new LinkedHashMap<>();
        List<Block> bordo = new ArrayList<>();
        for (Block b : partenza) if (viste.putIfAbsent(b.getLocation(), b) == null) bordo.add(b);
        for (int i = 0; i < passi && viste.size() < 900; i++) {
            List<Block> nuovo = new ArrayList<>();
            for (Block b : bordo) for (int[] d : LATI) {
                Block v = b.getRelative(d[0], d[1], d[2]);
                Location l = v.getLocation();
                if (viste.containsKey(l) || !fogliaNaturale(v)) continue;
                viste.put(l, v);
                nuovo.add(v);
            }
            bordo = nuovo;
        }
        List<Block> tutte = new ArrayList<>(viste.values());
        int gruppo = 60; // poche per volta, per non laggare
        for (int i = 0; i < tutte.size(); i += gruppo) {
            List<Block> parte = tutte.subList(i, Math.min(tutte.size(), i + gruppo));
            Bukkit.getScheduler().runTaskLater(this, () -> {
                for (Block b : parte)
                    if (b.getType().name().endsWith("_LEAVES") && b.getBlockData() instanceof org.bukkit.block.data.type.Leaves l
                        && !l.isPersistent() && l.getDistance() >= 7) b.breakNaturally();
            }, 1L + i / gruppo);
        }
    }

    private static final int[][] LATI = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private boolean puoRompere(Block b) {
        Material m = b.getType();
        if (m == null || m.isAir()) return false;
        String n = m.name();
        if (VIETATI.contains(n) || n.endsWith("SHULKER_BOX") || n.endsWith("_BED")) return false;
        try {
            float h = m.getHardness();
            if (h < 0 || h > 50) return false;
        } catch (Throwable ignored) { }
        return true;
    }

    private void effetto(Block b) {
        if (particella == null) return;
        try {
            Location l = b.getLocation();
            Location c = new Location(l.getWorld(), l.getX() + 0.5, l.getY() + 0.5, l.getZ() + 0.5);
            b.getWorld().spawnParticle(particella, c, 6, 0.3, 0.3, 0.3, 0.02);
        } catch (Throwable ignored) { }
    }

    private void suono(Location l, Player solo, float tono) {
        try {
            if (solo != null) solo.playSound(l, "minecraft:block.amethyst_block.chime", 1f, tono);
            else l.getWorld().playSound(l, "minecraft:block.amethyst_block.chime", 1f, tono);
        } catch (Throwable ignored) { }
    }
}
