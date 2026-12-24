package it.extra;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public final class ExtraPlugin extends org.bukkit.plugin.java.JavaPlugin implements Listener {

    private static final Set<String> VAULT_OK = Set.of("mattix4382", "_d4nyy_");
    final Map<Block, Integer> alambicchi = new HashMap<>(); // alambicco -> tick rimasti da controllare
    private boolean esplosioneNostra = false;
    private final Disc disc = new Disc(this);

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        Bukkit.getPluginManager().registerEvents(this, this);
        try { Class.forName("org.bukkit.event.inventory.BrewingStartEvent"); Bukkit.getPluginManager().registerEvents(new Pozioni(this), this); }
        catch (Throwable ignored) { }
        // pozioni istantanee: ogni 2 tick porta a 1 il tempo degli alambicchi toccati di recente
        Bukkit.getScheduler().runTaskTimer(this, this::tickAlambicchi, 2L, 2L);
        Bukkit.getScheduler().runTaskLater(this, this::unbanTutti, 60L);
    }

    // ---------------- unban di tutti (una volta sola) ----------------
    private void unbanTutti() {
        File flag = new File(getDataFolder(), "unban-fatto.txt");
        if (flag.exists()) return;
        int n = 0, ip = 0;
        try {
            File f = new File("banned-players.json");
            if (f.exists()) {
                Matcher m = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"").matcher(Files.readString(f.toPath()));
                List<String> nomi = new ArrayList<>(); while (m.find()) nomi.add(m.group(1));
                for (String s : nomi) { try { Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "minecraft:pardon " + s); n++; } catch (Throwable ignored) { } }
            }
            File g = new File("banned-ips.json");
            if (g.exists()) {
                Matcher m = Pattern.compile("\"ip\"\\s*:\\s*\"([^\"]+)\"").matcher(Files.readString(g.toPath()));
                List<String> ips = new ArrayList<>(); while (m.find()) ips.add(m.group(1));
                for (String s : ips) { try { Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "minecraft:pardon-ip " + s); ip++; } catch (Throwable ignored) { } }
            }
            Files.writeString(flag.toPath(), "sbannati " + n + " giocatori e " + ip + " ip\n");
            getLogger().info("Unban fatto: " + n + " giocatori, " + ip + " IP");
        } catch (Throwable e) { getLogger().warning("Unban fallito: " + e); try { Files.writeString(flag.toPath(), "fallito\n"); } catch (Throwable ignored) { } }
    }

    // ---------------- pozioni istantanee ----------------
    private void segna(Inventory inv) {
        if (inv == null) return;
        try {
            String tipo = String.valueOf(inv.getType());
            if (!tipo.equals("BREWING")) return;
            Location l = inv.getLocation(); if (l == null) return;
            alambicchi.put(l.getBlock(), 200);
        } catch (Throwable ignored) {}
    }
    @EventHandler(priority = EventPriority.MONITOR) public void click(InventoryClickEvent e) { segna(e.getInventory()); }
    /** appena parte una pozione: tempo a 1 tick (listener a parte: l'evento non esiste su tutte le versioni) */
    public static final class Pozioni implements Listener {
        private final ExtraPlugin pl;
        Pozioni(ExtraPlugin pl) { this.pl = pl; }
        @EventHandler(priority = EventPriority.HIGHEST)
        public void inizioPozione(org.bukkit.event.inventory.BrewingStartEvent e) {
            for (String m : new String[]{"setBrewingTime", "setRecipeBrewTime", "setTotalBrewTime"}) {
                try { e.getClass().getMethod(m, int.class).invoke(e, 1); } catch (Throwable ignored) { }
            }
            try { pl.alambicchi.put(e.getBlock(), 200); } catch (Throwable ignored) { }
        }
    }

    // ---------------- oggetti a terra: durano 15 minuti invece di 5 (per le farm) ----------------
    private final Map<UUID, Integer> rinvii = new HashMap<>();
    @EventHandler(priority = EventPriority.HIGHEST)
    public void despawn(org.bukkit.event.entity.ItemDespawnEvent e) {
        UUID u = e.getEntity().getUniqueId();
        int n = rinvii.getOrDefault(u, 0);
        if (n >= 2) { rinvii.remove(u); return; }
        rinvii.put(u, n + 1);
        e.setCancelled(true);
        if (rinvii.size() > 20000) rinvii.clear();
    }

    // ---------------- spawn sparso per i giocatori nuovi ----------------
    @EventHandler(priority = EventPriority.HIGHEST)
    public void nuovo(org.bukkit.event.player.PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (p.hasPlayedBefore()) return;
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline()) return;
            World w = Bukkit.getWorlds().get(0);
            Random r = new Random();
            for (int prova = 0; prova < 15; prova++) {
                double ang = r.nextDouble() * Math.PI * 2, dist = 400 + r.nextDouble() * 2600;
                int x = (int) (Math.cos(ang) * dist), z = (int) (Math.sin(ang) * dist);
                Block b = w.getHighestBlockAt(x, z);
                String t = b.getType().name();
                if (t.contains("WATER") || t.contains("LAVA") || t.contains("LEAVES") || t.contains("ICE") || t.contains("CACTUS") || t.contains("MAGMA")) continue;
                p.teleport(new Location(w, x + 0.5, b.getY() + 1, z + 0.5));
                p.sendMessage("§6§lBenvenuto! §7Sei partito in un posto tutto tuo. Buona fortuna!");
                return;
            }
        }, 20L);
    }
    @EventHandler(priority = EventPriority.MONITOR) public void drag(InventoryDragEvent e) { segna(e.getInventory()); }
    @EventHandler(priority = EventPriority.MONITOR) public void hopper(InventoryMoveItemEvent e) { segna(e.getDestination()); }

    private void tickAlambicchi() {
        if (alambicchi.isEmpty()) return;
        Iterator<Map.Entry<Block, Integer>> it = alambicchi.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            int t = en.getValue() - 2;
            if (t <= 0) { it.remove(); continue; }
            en.setValue(t);
            try {
                Object st = en.getKey().getState();
                Method gt = st.getClass().getMethod("getBrewingTime");
                int tempo = (int) gt.invoke(st);
                if (tempo > 1) {
                    st.getClass().getMethod("setBrewingTime", int.class).invoke(st, 1);
                    st.getClass().getMethod("update").invoke(st);
                    en.setValue(200);
                }
            } catch (Throwable ex) { it.remove(); }
        }
    }

    // ---------------- ancore che esplodono nel mondo normale + tnt minecart con leva/bottone ----------------
    @EventHandler(priority = EventPriority.HIGHEST)
    public void interazione(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block b = e.getClickedBlock(); if (b == null) return;
        String tipo = b.getType().name();
        if (tipo.equals("LEVER") || tipo.endsWith("_BUTTON")) {
            Bukkit.getScheduler().runTaskLater(this, () -> accendiCarrelli(b), 2L);
            return;
        }
        if (!tipo.equals("RESPAWN_ANCHOR")) return;
        World w = b.getWorld();
        if (w.getName().equalsIgnoreCase("duelli")) return;
        if (String.valueOf(w.getEnvironment()).equals("NETHER")) return;
        if (e.getHand() != null && e.getHand().name().equals("OFF_HAND")) return;
        int cariche;
        try { Object d = b.getBlockData(); cariche = (int) d.getClass().getMethod("getCharges").invoke(d); }
        catch (Throwable ex) { return; }
        ItemStack in = e.getItem();
        String mano = in == null ? "AIR" : in.getType().name();
        if (e.getPlayer().getGameMode() != org.bukkit.GameMode.SPECTATOR && e.useInteractedBlock() == org.bukkit.event.Event.Result.DENY) return; // es. non ha ancora fatto il login
        if (cariche == 0) return;                          // scarica: la carica il gioco normale
        if (mano.equals("GLOWSTONE") && cariche < 4) return; // la sta caricando
        if (e.getPlayer().isSneaking() && in != null && in.getType().isBlock()) return; // sta piazzando un blocco
        e.setCancelled(true);
        Location c = b.getLocation().add(0.5, 0.5, 0.5);
        b.setType(org.bukkit.Material.AIR, false);
        esplosioneNostra = true;
        try { w.createExplosion(c, 5f, true, true); } finally { esplosioneNostra = false; }
    }

    // se un altro plugin blocca l'esplosione dell'ancora, la riattiviamo
    @EventHandler(priority = EventPriority.HIGHEST)
    public void esplodi(BlockExplodeEvent e) { if (esplosioneNostra) e.setCancelled(false); }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void danno(EntityDamageEvent e) { if (esplosioneNostra) e.setCancelled(false); }

    private void accendiCarrelli(Block b) {
        Location c = b.getLocation().add(0.5, 0.5, 0.5);
        for (Entity en : b.getWorld().getNearbyEntities(c, 2.5, 2.5, 2.5)) {
            if (!en.getType().name().equals("TNT_MINECART")) continue;
            try { en.getClass().getMethod("ignite").invoke(en); }
            catch (Throwable ex) {
                Location l = en.getLocation(); en.remove();
                b.getWorld().createExplosion(l, 4f, false, true);
            }
        }
    }

    // ---------------- /vault ----------------
    public static final class Pagina implements InventoryHolder {
        final UUID uuid; final int n; Inventory inv;
        Pagina(UUID u, int n) { this.uuid = u; this.n = n; }
        public Inventory getInventory() { return inv; }
    }

    private File file(UUID u) { File d = new File(getDataFolder(), "vault"); d.mkdirs(); return new File(d, u + ".yml"); }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (cmd.getName().equalsIgnoreCase("disc")) {
            if (!(s instanceof Player pl)) { s.sendMessage("Solo in gioco."); return true; }
            return disc.comando(pl, a);
        }
        if (!(s instanceof Player p) || !VAULT_OK.contains(p.getName().toLowerCase())) {
            s.sendMessage("§cComando sconosciuto."); return true;
        }
        int n = 1;
        if (a.length > 0) try { n = Math.max(1, Integer.parseInt(a[0])); } catch (NumberFormatException ex) { p.sendMessage("§eUso: /vault <numero>"); return true; }
        Pagina pg = new Pagina(p.getUniqueId(), n);
        Inventory inv = Bukkit.createInventory(pg, 54, net.kyori.adventure.text.Component.text("Vault " + n));
        pg.inv = inv;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file(p.getUniqueId()));
        List<?> l = y.getList("p" + n);
        if (l != null) for (int i = 0; i < Math.min(54, l.size()); i++) if (l.get(i) instanceof ItemStack it) inv.setItem(i, it);
        p.openInventory(inv);
        p.sendMessage("§7Vault " + n + " §8(/vault <numero> per le altre pagine)");
        return true;
    }

    @EventHandler
    public void chiudi(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Pagina pg)) return;
        salvaPagina(pg, e.getInventory());
    }

    /** a plugin spento la chiusura non arriva: salvo qui le pagine ancora aperte */
    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) try {
            Inventory inv = p.getOpenInventory().getTopInventory();
            if (inv.getHolder() instanceof Pagina pg) { salvaPagina(pg, inv); inv.clear(); p.closeInventory(); }
        } catch (Throwable t) { getLogger().warning("Pagina di " + p.getName() + " non salvata: " + t); }
    }

    private void salvaPagina(Pagina pg, Inventory inv) {
        File f = file(pg.uuid);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        y.set("p" + pg.n, Arrays.asList(inv.getContents()));
        try {
            java.nio.file.Path tmp = new File(f.getPath() + ".tmp").toPath();
            java.nio.file.Files.writeString(tmp, y.saveToString(), java.nio.charset.StandardCharsets.UTF_8);
            java.nio.file.Files.move(tmp, f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception ex) { getLogger().warning("Vault non salvato: " + ex); }
    }
}
