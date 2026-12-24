package it.negozio;

import java.io.File;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.SpawnerSpawnEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Spawner del server: non fanno uscire mob, producono direttamente i drop (anche se nessuno è vicino).
 * Ogni spawner ripaga il suo prezzo in circa 6 settimane di attivita (se vendi tutto).
 * Click destro = menu con i drop, "Vendi tutto" e "Raccogli tutto". Si rompono con qualsiasi piccone.
 */
final class Spawner implements Listener {

    /** tipo, nome, prezzo, mob, drop con la loro parte di valore */
    enum Tipo {
        ZOMBIE("Zombie", 500, "ZOMBIE", "rotten_flesh", 1.0),
        RAGNO("Ragno", 2000, "SPIDER", "string", 0.6, "spider_eye", 0.4),
        CREEPER("Creeper", 1000, "CREEPER", "gunpowder", 1.0),
        SCHELETRO("Scheletro", 3000, "SKELETON", "bone", 0.7, "arrow", 0.3),
        GOLEM("Golem di ferro", 3000, "IRON_GOLEM", "iron_ingot", 1.0);

        final String nome, mob; final double prezzo; final String[] drop; final double[] parte;
        Tipo(String nome, double prezzo, String mob, Object... d) {
            this.nome = nome; this.prezzo = prezzo; this.mob = mob;
            drop = new String[d.length / 2]; parte = new double[d.length / 2];
            for (int i = 0; i < drop.length; i++) { drop[i] = (String) d[i * 2]; parte[i] = (Double) d[i * 2 + 1]; }
        }
        static Tipo da(String s) {
            if (s == null) return null;
            for (Tipo t : values()) if (t.name().equalsIgnoreCase(s)) return t;
            return switch (s.toLowerCase(Locale.ROOT)) {
                case "spider" -> RAGNO; case "skeleton", "skelly" -> SCHELETRO; case "iron_golem", "irongolem" -> GOLEM;
                default -> null;
            };
        }
    }

    static final class Dati {
        Tipo tipo; UUID padrone; String nomePadrone; int quanti = 1;
        final Map<String, Long> roba = new TreeMap<>();      // materiale -> quanti
        final Map<String, Double> parziale = new HashMap<>();  // pezzi non ancora interi
    }

    static final class Menu implements InventoryHolder {
        final String chiave; int pagina; Inventory inv;
        Menu(String k, int p) { chiave = k; pagina = p; }
        public Inventory getInventory() { return inv; }
    }

    /** ore di produzione che lo spawner può tenere dentro prima di fermarsi */

    private final NegozioPlugin plugin;
    private final NamespacedKey chiaveItem;
    private final Map<String, Dati> spawner = new HashMap<>();
    private final File file;
    private boolean sporco;

    Spawner(NegozioPlugin plugin) {
        this.plugin = plugin;
        this.chiaveItem = new NamespacedKey(plugin, "spawner");
        this.file = new File(plugin.getDataFolder(), "spawner.yml");
        carica();
        // ogni minuto producono tutti, anche quelli lontani dai giocatori
        Bukkit.getScheduler().runTaskTimer(plugin, this::produci, 1200L, 1200L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> { if (sporco) salva(); }, 6000L, 6000L);
    }

    // ================== OGGETTO ==================

    ItemStack oggetto(Tipo t, int n) {
        ItemStack i = ItemStack.of(Material.SPAWNER, Math.max(1, Math.min(64, n)));
        ItemMeta m = i.getItemMeta();
        m.setDisplayName("§d§lSpawner " + t.nome);
        List<String> lore = new ArrayList<>();
        lore.add("§7Non fa uscire mob: produce §fdirettamente i drop§7.");
        lore.add("§7Lavora sempre, anche se sei lontano.");
        lore.add("§7Rende circa §a" + NegozioPlugin.soldi(NegozioPlugin.netto(orarioLordo(t))) + "§7 all'ora.");
        lore.add("");
        lore.add("§eClick destro sullo spawner: §fmenu dei drop");
        lore.add("§eSi rompe con qualsiasi piccone.");
        m.setLore(lore);
        m.getPersistentDataContainer().set(chiaveItem, PersistentDataType.STRING, t.name());
        i.setItemMeta(m);
        return i;
    }

    Tipo tipoDi(ItemStack i) {
        if (i == null || i.getType() != Material.SPAWNER) return null;
        ItemMeta m = i.getItemMeta();
        if (m == null) return null;
        return Tipo.da(m.getPersistentDataContainer().get(chiaveItem, PersistentDataType.STRING));
    }

    boolean dai(Player p, Tipo t, int n) {
        // a pile da 64: senza limite di quanti
        for (int rimasti = n; rimasti > 0; rimasti -= 64) {
            Map<Integer, ItemStack> resto = p.getInventory().addItem(oggetto(t, Math.min(64, rimasti)));
            for (ItemStack r : resto.values()) p.getWorld().dropItemNaturally(p.getLocation(), r);
        }
        return true;
    }

    // ================== PRODUZIONE ==================

    /** quanto vale 1 drop: 50 volte meno di prima, perche ne escono 50 volte di piu (profitto uguale) */
    private double prezzo(String mat) { return valoreDrop(plugin, mat) / CalcoloDrop.MOLT; }

    static double valoreDrop(NegozioPlugin plugin, String mat) {
        Material m = Material.matchMaterial(mat);
        double v = m == null ? -1 : plugin.valoreVecchio(m);
        // il ferro vale di piu se lo trasformi in secchi: conto quello, cosi lo spawner resta a 6 settimane
        if (mat.equals("iron_ingot")) return Math.max(v, 3086);
        if (v > 0) return v;
        return switch (mat) { case "rotten_flesh" -> 6; case "string" -> 15; case "spider_eye" -> 18; case "gunpowder" -> 40;
            case "bone" -> 30; case "arrow" -> 3; case "iron_ingot" -> 100; default -> 1; };
    }

    /** quanti pezzi al minuto di quel drop (per 1 spawner) */
    /** ore di attivita per ripagare lo spawner (6 settimane) */
    static final double ORE_RIPAGA = 42 * 24;
    /** valore lordo prodotto all'ora da 1 spawner: venduto (meno la tassa) ripaga il prezzo in ORE_RIPAGA */
    private double orarioLordo(Tipo t) { return plugin.prezzoSpawnerPagato(t) / ORE_RIPAGA / (1 - NegozioPlugin.TASSA); }
    private double alMinuto(Tipo t, int i) { return orarioLordo(t) * t.parte[i] / prezzo(t.drop[i]) / 60.0; }

    private void produci() {
        for (Dati d : spawner.values()) {
            for (int i = 0; i < d.tipo.drop.length; i++) {
                String mat = d.tipo.drop[i];
                double add = alMinuto(d.tipo, i) * d.quanti;
                long ora = d.roba.getOrDefault(mat, 0L);
                double tot = d.parziale.getOrDefault(mat, 0.0) + add;
                long interi = (long) Math.floor(tot);
                d.parziale.put(mat, tot - interi);
                if (interi > 0) d.roba.put(mat, ora + interi);
            }
        }
        if (!spawner.isEmpty()) sporco = true;
    }

    private double valore(Dati d) {
        double v = 0;
        for (Map.Entry<String, Long> e : d.roba.entrySet()) v += prezzo(e.getKey()) * e.getValue();
        return v;
    }

    // ================== EVENTI DEL BLOCCO ==================

    static String chiave(Block b) { return b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ(); }

    private boolean puo(Player p, Dati d) {
        return true; // nessun proprietario: chiunque può usare, rubare o rompere
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPiazza(BlockPlaceEvent e) {
        Tipo t = tipoDi(e.getItemInHand());
        if (t == null) return;
        Block b = e.getBlockPlaced();
        Dati d = new Dati();
        d.tipo = t; d.padrone = e.getPlayer().getUniqueId(); d.nomePadrone = e.getPlayer().getName();
        spawner.put(chiave(b), d);
        Bukkit.getScheduler().runTask(plugin, () -> aspetto(b, t));
        salva();
        e.getPlayer().sendMessage("§d✦ §fSpawner " + t.nome + " piazzato! §7Click destro per vedere i drop.");
    }

    /** lo spawner mostra il mob giusto ma non lo fa mai uscire */
    private static void aspetto(Block b, Tipo t) {
        try {
            BlockState s = b.getState();
            if (s instanceof CreatureSpawner cs) {
                try { cs.setSpawnedType(EntityType.valueOf(t.mob)); } catch (Throwable ignored) { }
                try { cs.setRequiredPlayerRange(0); } catch (Throwable ignored) { }
                cs.update(true, false);
            }
        } catch (Throwable ignored) { }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawn(SpawnerSpawnEvent e) {
        try {
            CreatureSpawner cs = e.getSpawner();
            if (cs != null && spawner.containsKey(chiave(cs.getBlock()))) e.setCancelled(true);
        } catch (Throwable ignored) { }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRompi(BlockBreakEvent e) {
        Block b = e.getBlock();
        Dati d = spawner.get(chiave(b));
        if (d == null) return;
        Player p = e.getPlayer();
        if (!puo(p, d)) {
            e.setCancelled(true);
            p.sendMessage("§cQuesto spawner è di §f" + d.nomePadrone + "§c.");
            return;
        }
        e.setDropItems(false);
        e.setExpToDrop(0);
        spawner.remove(chiave(b));
        // prima ridò i drop dentro, poi lo spawner
        raccogli(p, d);
        dai(p, d.tipo, d.quanti);
        salva();
        p.sendMessage("§d✦ §fHai preso " + (d.quanti > 1 ? d.quanti + " spawner " : "lo spawner ") + d.tipo.nome + ".");
    }

    @EventHandler(ignoreCancelled = true)
    public void onEsplosione(EntityExplodeEvent e) { e.blockList().removeIf(b -> spawner.containsKey(chiave(b))); }

    @EventHandler(ignoreCancelled = true)
    public void onEsplosioneBlocco(BlockExplodeEvent e) { e.blockList().removeIf(b -> spawner.containsKey(chiave(b))); }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        if (e.getPlayer().getGameMode() != org.bukkit.GameMode.SPECTATOR && e.useInteractedBlock() == org.bukkit.event.Event.Result.DENY) return; // bloccato da un altro plugin (es. non ha ancora fatto il login)
        Dati d = spawner.get(chiave(e.getClickedBlock()));
        if (d == null) return;
        Player p = e.getPlayer();
        ItemStack mano = e.getItem();
        if (p.isSneaking() && mano != null && mano.getType() != Material.SPAWNER) return; // shift + blocco = piazza normalmente
        e.setCancelled(true);
        if (!puo(p, d)) { p.sendMessage("§cQuesto spawner è di §f" + d.nomePadrone + "§c."); return; }
        // aggiungi spawner uguali sopra (si impilano)
        Tipo t = tipoDi(mano);
        if (t != null && t == d.tipo) {
            int metti;
            if (p.isSneaking()) {
                // shift: mette TUTTI gli spawner di quel tipo che hai nell'inventario
                metti = 0;
                ItemStack[] c = p.getInventory().getContents();
                for (int i = 0; i < c.length; i++) {
                    if (c[i] != null && tipoDi(c[i]) == t) { metti += c[i].getAmount(); p.getInventory().setItem(i, null); }
                }
            } else {
                metti = 1;
                mano.setAmount(mano.getAmount() - 1);
            }
            d.quanti += metti;
            salva();
            p.sendMessage("§d✦ §fOra ci sono §d" + d.quanti + " §fspawner " + d.tipo.nome + " in questo blocco.");
            return;
        }
        apri(p, chiave(e.getClickedBlock()), 0);
    }

    // ================== MENU ==================

    private static ItemStack icona(Material m, String nome, String... lore) {
        ItemStack i = ItemStack.of(m);
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(nome);
        meta.setLore(Arrays.asList(lore));
        i.setItemMeta(meta);
        return i;
    }

    private void apri(Player p, String k, int pagina) {
        Dati d = spawner.get(k);
        if (d == null) { p.closeInventory(); return; }
        // pile da 64 senza limite: creo solo quelle della pagina aperta
        long totPile = 0;
        for (Map.Entry<String, Long> e : d.roba.entrySet()) {
            Material m = Material.matchMaterial(e.getKey());
            if (m == null || e.getValue() <= 0) continue;
            int max = Math.max(1, m.getMaxStackSize());
            totPile += (e.getValue() + max - 1) / max;
        }
        int pagine = (int) Math.max(1, Math.min(Integer.MAX_VALUE, (totPile + 44) / 45));
        pagina = Math.max(0, Math.min(pagina, pagine - 1));
        List<ItemStack> pile = new ArrayList<>();
        long salta = (long) pagina * 45;
        for (Map.Entry<String, Long> e : d.roba.entrySet()) {
            if (pile.size() >= 45) break;
            Material m = Material.matchMaterial(e.getKey());
            if (m == null || e.getValue() <= 0) continue;
            int max = Math.max(1, m.getMaxStackSize());
            long n = (e.getValue() + max - 1) / max;
            if (salta >= n) { salta -= n; continue; }
            for (long j = salta; j < n && pile.size() < 45; j++) {
                long resta = e.getValue() - j * max;
                pile.add(ItemStack.of(m, (int) Math.min(max, resta)));
            }
            salta = 0;
        }
        Menu h = new Menu(k, pagina);
        Inventory inv = Bukkit.createInventory(h, 54, "§8Spawner " + d.tipo.nome + (d.quanti > 1 ? " §8x" + d.quanti : "") + " §8(" + (pagina + 1) + "/" + pagine + ")");
        h.inv = inv;
        for (int i = 0; i < pile.size(); i++) inv.setItem(i, pile.get(i));
        ItemStack vetro = icona(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 45; i < 54; i++) inv.setItem(i, vetro);
        if (pagina > 0) inv.setItem(45, icona(Material.ARROW, "§e« Pagina precedente"));
        if (pagina < pagine - 1) inv.setItem(53, icona(Material.ARROW, "§ePagina successiva »"));
        List<String> info = new ArrayList<>();
        info.add("§7Spawner: §f" + d.quanti);
        for (int i = 0; i < d.tipo.drop.length; i++)
            info.add("§7" + Ordini.nome(Material.matchMaterial(d.tipo.drop[i])) + ": §f" + String.format(java.util.Locale.ROOT, "%.1f", alMinuto(d.tipo, i) * 60 * d.quanti) + "§7/ora");
        info.add("§7Rende: §a" + NegozioPlugin.soldi(NegozioPlugin.netto(orarioLordo(d.tipo) * d.quanti)) + "§7/ora");
        info.add("§7Nessun limite: accumula per sempre.");
        inv.setItem(47, icona(Material.SPAWNER, "§d§lSpawner " + d.tipo.nome, info.toArray(new String[0])));
        inv.setItem(49, icona(Material.EMERALD, "§a§lVendi tutto", "§7Valore: §a" + NegozioPlugin.soldi(NegozioPlugin.netto(valore(d))) + " §7(tassa " + NegozioPlugin.TASSA_TXT + ")"));
        inv.setItem(51, icona(Material.CHEST, "§6§lRaccogli tutto", "§7Mette i drop nel tuo inventario"));
        p.openInventory(inv);
    }

    @EventHandler
    public void onMenu(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Dati d = spawner.get(h.chiave);
        if (d == null) { p.closeInventory(); return; }
        int s = e.getRawSlot();
        if (s < 0 || s >= 54) return;
        if (s == 45 && h.pagina > 0) { apri(p, h.chiave, h.pagina - 1); return; }
        if (s == 53) { apri(p, h.chiave, h.pagina + 1); return; }
        if (s == 49) {
            double v = valore(d);
            if (v <= 0) { p.sendMessage("§7Lo spawner è vuoto."); return; }
            if (plugin.economia() == null) { p.sendMessage("§cIl sistema dei soldi non è disponibile."); return; }
            d.roba.clear();
            plugin.economia().depositPlayer(p, NegozioPlugin.netto(v)); NegozioPlugin.venduto(p, NegozioPlugin.netto(v));
            plugin.pagaTassa(v - NegozioPlugin.netto(v));
            salva();
            p.sendMessage("§aHai venduto i drop dello spawner per §f" + NegozioPlugin.soldi(NegozioPlugin.netto(v)) + "§a. §7(tassa " + NegozioPlugin.TASSA_TXT + ")");
            apri(p, h.chiave, 0);
            return;
        }
        if (s == 51) { raccogli(p, d); salva(); apri(p, h.chiave, 0); return; }
        if (s < 45) {
            ItemStack x = e.getCurrentItem();
            if (x == null || x.getType() == Material.AIR) return;
            String mat = x.getType().name().toLowerCase(Locale.ROOT);
            long ha = d.roba.getOrDefault(mat, 0L);
            int prendi = (int) Math.min(ha, x.getAmount());
            if (prendi <= 0) return;
            int avanzati = 0;
            for (ItemStack r : p.getInventory().addItem(ItemStack.of(x.getType(), prendi)).values()) avanzati += r.getAmount();
            long presi = prendi - avanzati;
            if (presi <= 0) { p.sendMessage("§cHai l'inventario pieno."); return; }
            if (ha - presi <= 0) d.roba.remove(mat); else d.roba.put(mat, ha - presi);
            salva();
            apri(p, h.chiave, h.pagina);
        }
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    /** mette tutti i drop nell'inventario; quello che non ci sta resta nello spawner */
    private void raccogli(Player p, Dati d) {
        long totale = 0;
        for (String mat : new ArrayList<>(d.roba.keySet())) {
            Material m = Material.matchMaterial(mat);
            long ha = d.roba.get(mat);
            if (m == null) { d.roba.remove(mat); continue; }
            long rimasti = ha;
            int max = Math.max(1, m.getMaxStackSize());
            while (rimasti > 0) {
                int n = (int) Math.min(max, rimasti);
                int avanzati = 0;
                for (ItemStack r : p.getInventory().addItem(ItemStack.of(m, n)).values()) avanzati += r.getAmount();
                rimasti -= (n - avanzati);
                if (avanzati > 0) break;
            }
            totale += ha - rimasti;
            if (rimasti <= 0) d.roba.remove(mat); else d.roba.put(mat, rimasti);
        }
        if (!d.roba.isEmpty()) {
            // se sto rompendo lo spawner, quello che non ci sta va per terra
            if (!spawner.containsValue(d) && plugin.economia() != null) {
                // spawner rotto e inventario pieno: il resto viene venduto da solo (niente lag per oggetti a terra)
                double v = valore(d);
                d.roba.clear();
                if (v > 0) {
                    plugin.economia().depositPlayer(p, NegozioPlugin.netto(v)); NegozioPlugin.venduto(p, NegozioPlugin.netto(v));
                    plugin.pagaTassa(v - NegozioPlugin.netto(v));
                    p.sendMessage("§eInventario pieno: il resto dei drop è stato venduto per §f" + NegozioPlugin.soldi(NegozioPlugin.netto(v)) + " §7(tassa " + NegozioPlugin.TASSA_TXT + ")");
                }
            } else if (!spawner.containsValue(d)) {
                for (Map.Entry<String, Long> e : d.roba.entrySet()) {
                    Material m = Material.matchMaterial(e.getKey());
                    long r = e.getValue();
                    while (m != null && r > 0) { int n = (int) Math.min(m.getMaxStackSize(), r); p.getWorld().dropItemNaturally(p.getLocation(), ItemStack.of(m, n)); r -= n; }
                }
                d.roba.clear();
            } else p.sendMessage("§eInventario pieno: una parte dei drop è rimasta nello spawner.");
        }
        if (totale > 0) p.sendMessage("§6Hai raccolto §f" + totale + " §6oggetti.");
    }

    // ================== COMANDO ==================

    boolean comando(CommandSender s, String[] args) {
        if (!s.hasPermission("negozio.admin")) { s.sendMessage("§cNon hai il permesso."); return true; }
        if (args.length >= 3 && args[0].equalsIgnoreCase("give")) {
            Player t = Bukkit.getPlayerExact(args[1]);
            Tipo tipo = Tipo.da(args[2]);
            int n = 1;
            try { if (args.length > 3) n = Integer.parseInt(args[3]); } catch (NumberFormatException ignored) { }
            if (t == null) { s.sendMessage("§cGiocatore non online."); return true; }
            if (tipo == null) { s.sendMessage("§cTipi: zombie, ragno, creeper, scheletro, golem"); return true; }
            dai(t, tipo, n);
            s.sendMessage("§aDato " + n + " spawner " + tipo.nome + " a " + t.getName() + ".");
            return true;
        }
        s.sendMessage("§eUso: /spawner give <giocatore> <zombie|ragno|creeper|scheletro|golem> [quanti]");
        return true;
    }

    // ================== SALVATAGGIO ==================

    private void carica() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sez = y.getConfigurationSection("spawner");
        if (sez == null) return;
        // la prima volta con i drop x50: moltiplico anche quelli gia dentro, cosi valgono gli stessi soldi
        boolean vecchio = y.getInt("versione") < 2;
        if (vecchio) {
            try { java.nio.file.Files.copy(file.toPath(), new File(plugin.getDataFolder(), "spawner-prima-x50.yml").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
            catch (Exception ex) { plugin.getLogger().warning("Copia di spawner.yml non riuscita: " + ex); }
        }
        for (String id : sez.getKeys(false)) {
            ConfigurationSection c = sez.getConfigurationSection(id);
            if (c == null) continue;
            try {
                Dati d = new Dati();
                d.tipo = Tipo.da(c.getString("tipo"));
                if (d.tipo == null) continue;
                d.padrone = UUID.fromString(c.getString("padrone"));
                d.nomePadrone = c.getString("nome");
                d.quanti = Math.max(1, c.getInt("quanti"));
                ConfigurationSection r = c.getConfigurationSection("roba");
                if (r != null) for (String m : r.getKeys(false)) d.roba.put(m, (long) (r.getDouble(m) * (vecchio ? CalcoloDrop.MOLT : 1)));
                spawner.put(c.getString("posto"), d);
            } catch (Exception ex) { plugin.getLogger().warning("Spawner non valido: " + id); }
        }
        if (vecchio) salva();
        plugin.getLogger().info("Spawner caricati: " + spawner.size());
    }

    void salva() {
        sporco = false;
        YamlConfiguration y = new YamlConfiguration();
        y.set("versione", 2);
        int i = 0;
        for (Map.Entry<String, Dati> e : spawner.entrySet()) {
            String b = "spawner.s" + (i++);
            Dati d = e.getValue();
            y.set(b + ".posto", e.getKey());
            y.set(b + ".tipo", d.tipo.name());
            y.set(b + ".padrone", d.padrone.toString());
            y.set(b + ".nome", d.nomePadrone);
            y.set(b + ".quanti", d.quanti);
            for (Map.Entry<String, Long> r : d.roba.entrySet()) y.set(b + ".roba." + r.getKey(), r.getValue());
        }
        try { NegozioPlugin.scrivi(file, y.saveToString()); } catch (Exception ex) { plugin.getLogger().warning("Non riesco a salvare spawner.yml: " + ex); }
    }
}
