package it.ecsicura;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Ender chest sicura.
 * - Ogni giocatore ha 54 slot. Un solo inventario condiviso (giocatore + staff vedono lo stesso, niente doppioni).
 * - Salvataggio: alla chiusura, ogni 60s, all'uscita e allo spegnimento. Scrittura atomica (file .tmp -> rename) + copia .bak.
 * - Backup zip di tutte le casse ogni 30 minuti (tiene gli ultimi 48).
 * - Se un file non si legge, la cassa NON si apre (mai sostituita con una vuota).
 * - Al primo avvio importa tutto da CustomEnderChest (H2) senza toccare i file originali.
 */
public final class EcSicura extends JavaPlugin implements Listener {

    static final int SLOT = 54;
    static final String P = "§5§lEC §8» §r";
    static final Set<String> STAFF = new HashSet<>(Arrays.asList("mattix4382", "_d4nyy_"));
    static final Set<String> COMANDI = new HashSet<>(Arrays.asList(
            "ec", "echest", "enderchest", "cec", "customenderchest", "customec",
            "eec", "eechest", "eenderchest", "endersee", "eendersee"));

    static final class Cassa implements InventoryHolder {
        final UUID id; String nome; Inventory inv; final List<ItemStack> extra = new ArrayList<>();
        Cassa(UUID id, String nome) { this.id = id; this.nome = nome; }
        public Inventory getInventory() { return inv; }
    }

    private File dirDati, dirBackup;
    private final Map<UUID, Cassa> casse = new HashMap<>();
    private final Set<UUID> rotte = new HashSet<>();      // file illeggibili o import fallito: non si aprono
    private ExecutorService io;
    private boolean bloccato;
    private String motivo = "";

    // ================== AVVIO / SPEGNIMENTO ==================

    @Override
    public void onEnable() {
        dirDati = new File(getDataFolder(), "dati");
        dirBackup = new File(getDataFolder(), "backup");
        dirDati.mkdirs(); dirBackup.mkdirs();
        io = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "EcSicura-IO"); return t; });
        caricaRotte();
        try { importaDaCustomEnderChest(); }
        catch (Throwable t) { blocca("import da CustomEnderChest fallito: " + t); getLogger().log(java.util.logging.Level.SEVERE, "Import fallito", t); }
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, this::salvaAperte, 1200L, 1200L);
        Bukkit.getScheduler().runTaskTimer(this, () -> io.submit(this::backupZip), 36000L, 36000L);
        io.submit(this::backupZip);
        getLogger().info(bloccato ? "BLOCCATO: " + motivo : "Pronto. Casse salvate in " + dirDati.getPath());
    }

    @Override
    public void onDisable() {
        // chiudi le casse aperte (il cursore torna nell'inventario del giocatore) e salva tutto
        for (Cassa c : new ArrayList<>(casse.values()))
            if (c.inv != null) for (HumanEntity h : new ArrayList<>(c.inv.getViewers())) h.closeInventory();
        for (UUID id : new ArrayList<>(coperchi.keySet())) abbassa(id);
        Map<UUID, String[]> testi = new HashMap<>();
        for (Cassa c : casse.values()) { String[] t = testo(c); if (t != null) testi.put(c.id, t); }
        io.shutdown();
        try { io.awaitTermination(30, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        for (Map.Entry<UUID, String[]> e : testi.entrySet()) scrivi(e.getKey(), e.getValue());
        getLogger().info("Salvate " + testi.size() + " ender chest.");
    }

    private void blocca(String m) { bloccato = true; motivo = m; getLogger().severe("EcSicura BLOCCATO: " + m); }

    // ================== COMANDI ==================

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onComando(PlayerCommandPreprocessEvent e) {
        String msg = e.getMessage();
        if (!msg.startsWith("/")) return;
        String[] a = msg.substring(1).trim().split("\\s+");
        if (a.length == 0) return;
        String lab = a[0].toLowerCase(Locale.ROOT);
        int c = lab.indexOf(':'); if (c >= 0) lab = lab.substring(c + 1);
        if (!COMANDI.contains(lab)) return;
        e.setCancelled(true);
        esegui(e.getPlayer(), Arrays.copyOfRange(a, 1, a.length));
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (s instanceof Player p) esegui(p, a);
        else s.sendMessage("Solo in gioco.");
        return true;
    }

    static boolean staff(Player p) { return p.isOp() || STAFF.contains(p.getName().toLowerCase(Locale.ROOT)); }

    private void esegui(Player p, String[] a) {
        boolean st = staff(p);
        if (!st || a.length == 0) {
            // niente /ec: la ender chest si apre solo dal blocco
            p.sendMessage(P + "§7Apri un §5blocco Ender Chest§7 per usare la tua ender chest.");
            return;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "info" -> {
                p.sendMessage(P + (bloccato ? "§cBLOCCATO: §f" + motivo : "§aTutto ok."));
                p.sendMessage(P + "§7Casse in memoria: §f" + casse.size() + " §7- illeggibili: §f" + rotte.size());
                File m = new File(getDataFolder(), "importato.yml");
                if (m.exists()) p.sendMessage(P + "§7Import: §f" + YamlConfiguration.loadConfiguration(m).getString("risultato", "?"));
            }
            case "vanilla" -> {
                if (a.length < 2) { p.sendMessage(P + "§7Uso: §f/ec vanilla <giocatore> §7(online)"); return; }
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t == null) { p.sendMessage(P + "§cDeve essere online."); return; }
                p.openInventory(t.getEnderChest());
                p.sendMessage(P + "§7Ender chest §fvanilla §7di §f" + t.getName() + "§7.");
            }
            case "vecchia" -> {
                if (a.length < 2) { p.sendMessage(P + "§7Uso: §f/ec vecchia <giocatore>"); return; }
                apriVecchia(p, a[1]);
            }
            case "view", "open", "vedi" -> {
                if (a.length < 2) { p.sendMessage(P + "§7Uso: §f/ec view <giocatore>"); return; }
                apriAltro(p, a[1]);
            }
            default -> apriAltro(p, a[0]); // /ec <giocatore>
        }
    }

    private void apriAltro(Player p, String nome) {
        Player t = Bukkit.getPlayerExact(nome);
        if (t != null) {
            assorbi(t);
            apri(p, t.getUniqueId(), t.getName());
            return;
        }
        UUID id = null; String n = nome;
        if (t != null) { id = t.getUniqueId(); n = t.getName(); }
        else {
            for (Cassa c : casse.values()) if (c.nome != null && c.nome.equalsIgnoreCase(nome)) { id = c.id; n = c.nome; }
            if (id == null) {
                OfflinePlayer o = Bukkit.getOfflinePlayerIfCached(nome);
                if (o != null) { id = o.getUniqueId(); if (o.getName() != null) n = o.getName(); }
            }
            if (id == null) id = cercaNome(nome);
        }
        if (id == null) { p.sendMessage(P + "§cGiocatore non trovato."); return; }
        apri(p, id, n);
    }

    /** cerca il nome nei file salvati */
    private UUID cercaNome(String nome) {
        File[] fs = dirDati.listFiles((d, f) -> f.endsWith(".yml"));
        if (fs == null) return null;
        for (File f : fs) {
            String n = YamlConfiguration.loadConfiguration(f).getString("nome");
            if (n != null && n.equalsIgnoreCase(nome)) {
                try { return UUID.fromString(f.getName().substring(0, f.getName().length() - 4)); } catch (Exception ignored) { }
            }
        }
        return null;
    }

    private void apri(Player p, UUID id, String nome) {
        if (bloccato) {
            p.sendMessage(P + "§cEnder chest in manutenzione per qualche minuto. I tuoi oggetti sono al sicuro.");
            if (staff(p)) p.sendMessage(P + "§7Motivo: §f" + motivo);
            return;
        }
        Cassa c = prendi(id, nome);
        if (c == null) {
            p.sendMessage(P + "§cQuesta ender chest non si apre per sicurezza (file da controllare). Avvisa lo staff: gli oggetti non sono persi.");
            return;
        }
        // oggetti in più (oltre i 54 slot): entrano appena c'è posto
        if (!c.extra.isEmpty()) {
            Iterator<ItemStack> it = c.extra.iterator();
            while (it.hasNext()) {
                ItemStack x = it.next();
                int libero = c.inv.firstEmpty();
                if (libero < 0) break;
                c.inv.setItem(libero, x); it.remove();
            }
            if (!c.extra.isEmpty()) p.sendMessage(P + "§eHai ancora §f" + c.extra.size() + " §eoggetti in attesa: libera spazio e riapri.");
            salva(c);
        }
        p.openInventory(c.inv);
        if (!id.equals(p.getUniqueId())) p.sendMessage(P + "§7Stai vedendo l'ender chest di §f" + c.nome + "§7 (modifiche in tempo reale).");
    }

    // ================== EVENTI ==================

    // ender chest grande (54 slot): il blocco apre la cassa di EcSicura.
    // Gli oggetti finiti nella ender chest normale vengono spostati dentro (niente si perde).
    @EventHandler(priority = EventPriority.HIGH)
    public void onBlocco(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block b = e.getClickedBlock();
        if (b == null || b.getType() != Material.ENDER_CHEST) return;
        // bloccato da un altro plugin (es. non ha ancora fatto il login); lo spettatore ha sempre il blocco negato dal gioco
        if (e.getPlayer().getGameMode() != org.bukkit.GameMode.SPECTATOR && e.useInteractedBlock() == org.bukkit.event.Event.Result.DENY) return;
        if (e.getPlayer().isSneaking() && e.getItem() != null) return; // per piazzare blocchi accanto
        e.setCancelled(true);
        Player p = e.getPlayer();
        assorbi(p);
        apri(p, p.getUniqueId(), p.getName());
        if (p.getGameMode() != org.bukkit.GameMode.SPECTATOR && p.getOpenInventory().getTopInventory().getHolder() instanceof Cassa) alza(p, b);
    }

    // ================== COPERCHIO (animazione + suono come vanilla) ==================

    /** chi sta usando quale blocco: il coperchio scende quando esce l'ultimo */
    private final Map<UUID, Block> coperchi = new HashMap<>();

    private void alza(Player p, Block b) {
        abbassa(p.getUniqueId());
        boolean gia = coperchi.containsValue(b);
        coperchi.put(p.getUniqueId(), b);
        if (!gia) muovi(b, true);
    }

    private void abbassa(UUID id) {
        Block b = coperchi.remove(id);
        if (b != null && !coperchi.containsValue(b)) muovi(b, false);
    }

    private void muovi(Block b, boolean su) {
        try {
            if (b.getType() == Material.ENDER_CHEST && b.getState() instanceof org.bukkit.block.EnderChest ec) { if (su) ec.open(); else ec.close(); }
        } catch (Throwable t) { getLogger().warning("Animazione ender chest: " + t); }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntra(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> { if (p.isOnline()) assorbi(p); }, 40L);
    }

    /** sposta tutto dalla ender chest normale alla cassa grande. Prima salva la cassa, poi svuota la normale. */
    private void assorbi(Player p) {
        if (bloccato) return;
        Inventory ec = p.getEnderChest();
        boolean qualcosa = false;
        for (ItemStack x : ec.getContents()) if (x != null && !x.getType().isAir()) { qualcosa = true; break; }
        if (!qualcosa) return;
        Cassa c = prendi(p.getUniqueId(), p.getName());
        if (c == null) return;
        if (!c.inv.getViewers().isEmpty()) return;
        int n = 0;
        ItemStack[] cont = ec.getContents();
        for (ItemStack x : cont) {
            if (x == null || x.getType().isAir()) continue;
            int libero = c.inv.firstEmpty();
            if (libero >= 0) c.inv.setItem(libero, x); else c.extra.add(x);
            n++;
        }
        String[] t = testo(c);
        if (t == null) { // non riesco a salvare: annullo e lascio tutto nella ender chest normale
            casse.remove(c.id);
            return;
        }
        scrivi(c.id, t);           // salvataggio subito, prima di svuotare
        ec.clear();
        try { p.saveData(); } catch (Throwable ignored) { }
        getLogger().info("Spostati " + n + " oggetti dalla ender chest normale alla grande per " + p.getName());
    }

    static boolean vuota(Cassa c) { return conta(c) == 0; }
    static int conta(Cassa c) {
        int n = c.extra.size();
        for (ItemStack i : c.inv.getContents()) if (i != null && !i.getType().isAir()) n++;
        return n;
    }

    /** staff: apre quello che resta della vecchia EC (anche offline) */
    private void apriVecchia(Player p, String nome) {
        Player t = Bukkit.getPlayerExact(nome);
        UUID id = t != null ? t.getUniqueId() : null; String n = t != null ? t.getName() : nome;
        if (id == null) {
            for (Cassa c : casse.values()) if (c.nome != null && c.nome.equalsIgnoreCase(nome)) { id = c.id; n = c.nome; }
            if (id == null) id = cercaNome(nome);
        }
        if (id == null) { p.sendMessage(P + "§cNessuna vecchia ender chest per " + nome + "."); return; }
        apri(p, id, n);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChiudi(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Cassa c) {
            salva(c);
            abbassa(e.getPlayer().getUniqueId());
            if (isEnabled()) Bukkit.getScheduler().runTask(this, () -> {
                // cassa e inventario si salvano insieme: con un crash niente si duplica e niente sparisce
                if (e.getPlayer() instanceof Player p && p.isOnline()) try { p.saveData(); } catch (Throwable ignored) { }
                scarica(c);
            });
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(InventoryClickEvent e) { /* salvataggio ogni 60s mentre e aperta */ }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDrag(InventoryDragEvent e) { }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEsci(PlayerQuitEvent e) {
        Cassa c = casse.get(e.getPlayer().getUniqueId());
        if (c != null) { salva(c); if (isEnabled()) Bukkit.getScheduler().runTask(this, () -> scarica(c)); }
    }

    /** toglie dalla memoria se nessuno la guarda e il padrone e offline (gia salvata) */
    private void scarica(Cassa c) {
        if (c.inv != null && !c.inv.getViewers().isEmpty()) return;
        if (Bukkit.getPlayer(c.id) != null) return;
        salva(c);
        casse.remove(c.id);
    }

    private void salvaAperte() {
        for (Cassa c : casse.values()) if (c.inv != null && !c.inv.getViewers().isEmpty()) {
            salva(c);
            for (HumanEntity h : new ArrayList<>(c.inv.getViewers())) if (h instanceof Player p) try { p.saveData(); } catch (Throwable ignored) { }
        }
    }

    // ================== CARICA / SALVA ==================

    private File file(UUID id) { return new File(dirDati, id + ".yml"); }

    /** salvataggi non ancora scritti sul disco: chi riapre subito legge questi, non il file vecchio */
    private final Map<UUID, String[]> inAttesa = new java.util.concurrent.ConcurrentHashMap<>();

    private Cassa prendi(UUID id, String nome) {
        Cassa c = casse.get(id);
        if (c != null) { if (nome != null && Bukkit.getPlayer(id) != null) c.nome = nome; return c; }
        if (rotte.contains(id)) return null;
        c = new Cassa(id, nome);
        c.inv = Bukkit.createInventory(c, SLOT, "Ender Chest" + (nome != null ? " di " + nome : ""));
        File f = file(id);
        String[] fresco = inAttesa.get(id);
        if (fresco != null && leggiTesto(c, fresco[0], "salvataggio in attesa")) { casse.put(id, c); return c; }
        if (f.exists() || new File(dirDati, id + ".yml.bak").exists()) {
            boolean ok = leggi(c, f) || leggi(c, new File(dirDati, id + ".yml.bak"));
            if (!ok) { segnaRotta(id, "file illeggibile"); return null; }
        }
        casse.put(id, c);
        return c;
    }

    private boolean leggi(Cassa c, File f) {
        if (!f.exists()) return false;
        try { return leggiTesto(c, new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8), f.getName()); }
        catch (IOException t) { getLogger().severe("Non riesco a leggere " + f.getName() + ": " + t); return false; }
    }

    private boolean leggiTesto(Cassa c, String txt, String da) {
        try {
            YamlConfiguration y = new YamlConfiguration();
            y.loadFromString(txt);
            if (!y.contains("items")) return false;
            ItemStack[] items = decodifica(y.getString("items", ""));
            ItemStack[] ex = decodifica(y.getString("extra", ""));
            if (c.nome == null) c.nome = y.getString("nome");
            ItemStack[] dentro = new ItemStack[SLOT];
            for (int i = 0; i < items.length; i++) {
                if (items[i] == null) continue;
                if (i < SLOT) dentro[i] = items[i]; else c.extra.add(items[i]);
            }
            for (ItemStack x : ex) if (x != null) c.extra.add(x);
            c.inv.setContents(dentro);
            return true;
        } catch (Throwable t) {
            getLogger().severe("Non riesco a leggere " + da + ": " + t);
            c.extra.clear();
            return false;
        }
    }

    /** prepara il testo (sul thread del server) e lo scrive in background */
    private void salva(Cassa c) {
        String[] t = testo(c);
        if (t == null) return;
        UUID id = c.id;
        if (io.isShutdown()) { scrivi(id, t); return; }
        inAttesa.put(id, t);
        io.submit(() -> { try { scrivi(id, t); } finally { inAttesa.remove(id, t); } });
    }

    private String[] testo(Cassa c) {
        try {
            YamlConfiguration y = new YamlConfiguration();
            y.set("nome", c.nome);
            y.set("salvato", System.currentTimeMillis());
            y.set("items", codifica(c.inv.getContents()));
            y.set("extra", codifica(c.extra.toArray(new ItemStack[0])));
            return new String[]{y.saveToString()};
        } catch (Throwable t) {
            getLogger().severe("Errore preparando il salvataggio di " + c.nome + " (" + c.id + "): " + t + " - il file vecchio resta.");
            return null;
        }
    }

    /** scrittura atomica: .tmp -> copia del vecchio in .bak -> rename */
    private synchronized void scrivi(UUID id, String[] t) {
        File f = file(id), tmp = new File(dirDati, id + ".yml.tmp"), bak = new File(dirDati, id + ".yml.bak");
        try {
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(t[0].getBytes(StandardCharsets.UTF_8));
                out.flush();
                FileChannel ch = out.getChannel(); ch.force(true);
            }
            if (f.exists()) Files.copy(f.toPath(), bak.toPath(), StandardCopyOption.REPLACE_EXISTING);
            try { Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException ex) { Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING); }
        } catch (Throwable ex) {
            getLogger().severe("Salvataggio di " + id + " fallito: " + ex + " - il file vecchio resta.");
        }
    }

    // ================== CODIFICA (stesso formato di CustomEnderChest) ==================

    static String codifica(ItemStack[] items) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(bo);
        o.writeInt(items.length);
        for (ItemStack i : items) {
            if (i == null || i.getType().isAir() || i.getAmount() <= 0) { o.writeBoolean(false); continue; }
            byte[] b = i.serializeAsBytes();
            o.writeBoolean(true); o.writeInt(b.length); o.write(b);
        }
        o.flush();
        return Base64.getEncoder().encodeToString(bo.toByteArray());
    }

    /** lancia eccezione se anche un solo oggetto non si legge (cosi non si perde niente) */
    static ItemStack[] decodifica(String s) throws IOException {
        if (s == null || s.isEmpty()) return new ItemStack[0];
        byte[] bytes = Base64.getDecoder().decode(s.trim());
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        int n = in.readInt();
        if (n < 0 || n > 4096) return legacy(bytes);
        ItemStack[] r = new ItemStack[n];
        for (int i = 0; i < n; i++) {
            if (!in.readBoolean()) continue;
            int len = in.readInt();
            if (len < 0 || len > 5_000_000) throw new IOException("oggetto troppo grande allo slot " + i);
            byte[] b = new byte[len];
            in.readFully(b);
            r[i] = ItemStack.deserializeBytes(b);
        }
        return r;
    }

    static ItemStack[] legacy(byte[] bytes) throws IOException {
        try (org.bukkit.util.io.BukkitObjectInputStream in = new org.bukkit.util.io.BukkitObjectInputStream(new ByteArrayInputStream(bytes))) {
            Object o = in.readObject();
            if (o instanceof ItemStack[] a) return a;
            throw new IOException("formato vecchio sconosciuto");
        } catch (ClassNotFoundException e) { throw new IOException(e); }
    }

    // ================== ROTTE ==================

    private File fileRotte() { return new File(getDataFolder(), "da-controllare.yml"); }

    private void caricaRotte() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(fileRotte());
        for (String k : y.getKeys(false)) try { rotte.add(UUID.fromString(k)); } catch (Exception ignored) { }
    }

    private void segnaRotta(UUID id, String perche) {
        rotte.add(id);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(fileRotte());
        y.set(id.toString(), perche);
        try { y.save(fileRotte()); } catch (IOException ignored) { }
        getLogger().severe("Ender chest di " + id + " NON aperta (" + perche + "). Gli oggetti restano nei file, controlla.");
    }

    // ================== BACKUP ==================

    private void backupZip() {
        try {
            File[] fs = dirDati.listFiles((d, f) -> f.endsWith(".yml"));
            if (fs == null || fs.length == 0) return;
            String nome = "ec-" + new SimpleDateFormat("yyyy-MM-dd_HH-mm").format(new java.util.Date()) + ".zip";
            File zip = new File(dirBackup, nome);
            try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip))) {
                for (File f : fs) {
                    z.putNextEntry(new ZipEntry(f.getName()));
                    Files.copy(f.toPath(), z);
                    z.closeEntry();
                }
            }
            File[] tutti = dirBackup.listFiles((d, f) -> f.startsWith("ec-") && f.endsWith(".zip"));
            if (tutti != null && tutti.length > 48) {
                Arrays.sort(tutti, Comparator.comparing(File::getName));
                for (int i = 0; i < tutti.length - 48; i++) tutti[i].delete();
            }
        } catch (Throwable t) { getLogger().warning("Backup zip fallito: " + t); }
    }

    // ================== IMPORT DA CUSTOMENDERCHEST ==================

    private void importaDaCustomEnderChest() throws Exception {
        File marker = new File(getDataFolder(), "importato.yml");
        if (marker.exists()) return;
        File cecDir = new File(getDataFolder().getParentFile(), "CustomEnderChest");
        File db = new File(cecDir, "data/enderchests.mv.db");
        if (!db.exists()) {
            YamlConfiguration y = new YamlConfiguration();
            y.set("risultato", "niente da importare (database CustomEnderChest non trovato)");
            y.save(marker);
            return;
        }
        if (Bukkit.getPluginManager().getPlugin("CustomEnderChest") != null) {
            blocca("CustomEnderChest e ancora installato: toglilo dalla cartella plugins e riavvia (i dati vengono importati da soli).");
            return;
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new File(cecDir, "config.yml"));
        String tipo = cfg.getString("storage.type", "h2");
        if (!"h2".equalsIgnoreCase(tipo)) { blocca("CustomEnderChest usa '" + tipo + "', non h2: import da fare a mano."); return; }
        String tab = cfg.getString("storage.table_name", "custom_enderchests");
        if (!tab.matches("[A-Za-z0-9_]+")) tab = "custom_enderchests";

        // 1) copia di sicurezza di tutta la cartella dati di CustomEnderChest (gli originali non si toccano)
        String quando = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new java.util.Date());
        File copia = new File(getDataFolder(), "import-backup/" + quando);
        copiaCartella(new File(cecDir, "data").toPath(), copia.toPath());
        File copiaDb = new File(copia, "enderchests.mv.db");
        // lavoro su una seconda copia, cosi anche la copia di sicurezza resta intatta
        File lavoro = new File(getDataFolder(), "import-temp");
        cancella(lavoro.toPath());
        lavoro.mkdirs();
        File dbLavoro = new File(lavoro, "enderchests.mv.db");
        Files.copy(copiaDb.toPath(), dbLavoro.toPath(), StandardCopyOption.REPLACE_EXISTING);

        // 2) driver H2 (scaricato da Paper tramite "libraries" nel plugin.yml)
        caricaH2(cecDir);
        Map<UUID, String> nomi = new LinkedHashMap<>();
        Map<UUID, List<ItemStack>> roba = new LinkedHashMap<>();
        List<String> falliti = new ArrayList<>();
        int[] cont = new int[2]; // righe, overflow
        List<String> fonti = new ArrayList<>();
        // a) database attuale (se rovinato si prova il recupero)
        try {
            int n = leggiDb(dbLavoro, new File(lavoro, "attuale"), tab, nomi, roba, falliti, cont);
            fonti.add("database attuale: " + n + " casse");
        } catch (Throwable t) {
            getLogger().warning("Database attuale non leggibile: " + t);
            fonti.add("database attuale: illeggibile (" + t.getClass().getSimpleName() + ")");
        }
        // b) ultimo backup di CustomEnderChest che si apre: aggiunge solo chi manca
        File[] zips = new File(cecDir, "backups").listFiles((d, f) -> f.startsWith("backup_") && f.endsWith(".zip"));
        if (zips != null && zips.length > 0) {
            Arrays.sort(zips, Comparator.comparing(File::getName).reversed());
            int prove = 0;
            for (File z : zips) {
                if (prove++ >= 10) break;
                try {
                    File dir = new File(lavoro, "bk" + prove);
                    File mv = estraiBackup(z, dir);
                    if (mv == null) continue;
                    Map<UUID, String> n2 = new LinkedHashMap<>();
                    Map<UUID, List<ItemStack>> r2 = new LinkedHashMap<>();
                    List<String> f2 = new ArrayList<>();
                    int[] c2 = new int[2];
                    int n = leggiDb(mv, new File(dir, "db"), tab, n2, r2, f2, c2);
                    int aggiunti = 0;
                    for (Map.Entry<UUID, List<ItemStack>> e : r2.entrySet()) {
                        if (roba.containsKey(e.getKey())) continue;
                        roba.put(e.getKey(), e.getValue());
                        nomi.put(e.getKey(), n2.get(e.getKey()));
                        falliti.remove(e.getKey().toString());
                        aggiunti++;
                    }
                    fonti.add(z.getName() + ": " + n + " casse, aggiunte " + aggiunti);
                    break;
                } catch (Throwable t) {
                    getLogger().warning("Backup " + z.getName() + " non leggibile: " + t);
                    fonti.add(z.getName() + ": illeggibile");
                }
            }
        }
        for (String f : fonti) getLogger().info("Import - " + f);
        if (roba.isEmpty() && falliti.isEmpty()) {
            blocca("nessun dato leggibile ne nel database ne nei backup di CustomEnderChest: " + fonti);
            return;
        }
        int righe = cont[0], overflow = cont[1];

        // 3) scrive i file (mai sopra un file che esiste gia)
        int scritti = 0, oggetti = 0;
        for (Map.Entry<UUID, List<ItemStack>> e : roba.entrySet()) {
            UUID id = e.getKey();
            if (falliti.contains(id.toString())) continue;
            if (file(id).exists()) continue;
            Cassa c = new Cassa(id, nomi.get(id));
            c.inv = Bukkit.createInventory(c, SLOT, "Ender Chest");
            ItemStack[] dentro = new ItemStack[SLOT];
            List<ItemStack> l = e.getValue();
            for (int i = 0; i < l.size(); i++) {
                ItemStack x = l.get(i);
                if (x == null) continue;
                oggetti++;
                if (i < SLOT && dentro[i] == null) dentro[i] = x; else c.extra.add(x);
            }
            c.inv.setContents(dentro);
            String[] t = testo(c);
            if (t == null) { falliti.add(id.toString()); continue; }
            scrivi(id, t);
            // controllo: rileggo il file e conto gli oggetti
            Cassa prova = new Cassa(id, null);
            prova.inv = Bukkit.createInventory(prova, SLOT, "x");
            if (!leggi(prova, file(id))) { falliti.add(id.toString()); file(id).delete(); continue; }
            scritti++;
        }
        for (String u : falliti) try { segnaRotta(UUID.fromString(u), "import fallito, dati originali in import-backup"); } catch (Exception ignored) { }

        String ris = "righe " + righe + ", casse importate " + scritti + ", oggetti " + oggetti + " (di cui overflow " + overflow + "), fallite " + falliti.size();
        YamlConfiguration y = new YamlConfiguration();
        y.set("risultato", ris);
        y.set("quando", quando);
        y.set("falliti", falliti);
        y.set("fonti", fonti);
        y.save(marker);
        getLogger().info("Import da CustomEnderChest: " + ris);
        try { cancella(lavoro.toPath()); } catch (Throwable ignored) { }
    }

    // H2 di CustomEnderChest: e "rinominato" dentro il suo jar, quindi serve proprio quello per leggere il database
    private ClassLoader h2Loader;
    private String h2Pkg = "org.h2";
    private java.sql.Driver h2Driver;

    private void caricaH2(File cecDir) throws Exception {
        List<File> jar = new ArrayList<>();
        File[] a = getDataFolder().listFiles((d, f) -> f.toLowerCase(Locale.ROOT).endsWith(".jar"));
        if (a != null) jar.addAll(Arrays.asList(a));
        File[] b = getDataFolder().getParentFile().listFiles((d, f) -> f.toLowerCase(Locale.ROOT).startsWith("customenderchest") && f.endsWith(".jar"));
        if (b != null) jar.addAll(Arrays.asList(b));
        for (File j : jar) {
            try {
                ClassLoader cl = new java.net.URLClassLoader(new java.net.URL[]{j.toURI().toURL()}, getClass().getClassLoader());
                Class<?> c = Class.forName("org.maiminhdung.customenderchest.lib.h2.Driver", true, cl);
                h2Loader = cl; h2Pkg = "org.maiminhdung.customenderchest.lib.h2";
                h2Driver = (java.sql.Driver) c.getDeclaredConstructor().newInstance();
                getLogger().info("Uso l'H2 di CustomEnderChest da " + j.getName());
                return;
            } catch (Throwable ignored) { }
        }
        getLogger().warning("Jar di CustomEnderChest non trovato in plugins/EcSicura: uso H2 normale (potrebbe non leggere il database).");
        h2Loader = getClass().getClassLoader();
        h2Driver = (java.sql.Driver) Class.forName("org.h2.Driver", true, h2Loader).getDeclaredConstructor().newInstance();
    }

    private Connection connetti(String url) throws SQLException {
        Properties pr = new Properties();
        pr.setProperty("user", "sa"); pr.setProperty("password", "");
        Connection c = h2Driver.connect(url, pr);
        if (c == null) throw new SQLException("driver H2 non accetta " + url);
        return c;
    }

    /** apre un .mv.db (copia) e legge tutte le casse; se e rovinato usa lo strumento di recupero di H2 */
    private int leggiDb(File mvDb, File dir, String tab, Map<UUID, String> nomi, Map<UUID, List<ItemStack>> roba,
                        List<String> falliti, int[] cont) throws Exception {
        dir.mkdirs();
        File base = new File(dir, "enderchests.mv.db");
        if (!base.getCanonicalPath().equals(mvDb.getCanonicalPath()))
            Files.copy(mvDb.toPath(), base.toPath(), StandardCopyOption.REPLACE_EXISTING);
        String url = "jdbc:h2:" + new File(dir, "enderchests").getAbsolutePath() + ";MODE=MySQL";
        try {
            return leggiTabelle(url, tab, nomi, roba, falliti, cont);
        } catch (Throwable primo) {
            getLogger().warning("Database rovinato (" + primo.getMessage() + "), provo il recupero...");
            Class<?> rec = Class.forName(h2Pkg + ".tools.Recover", true, h2Loader);
            rec.getMethod("execute", String.class, String.class).invoke(null, dir.getAbsolutePath(), "enderchests");
            File sql = new File(dir, "enderchests.h2.sql");
            if (!sql.exists()) throw new IOException("recupero senza risultato");
            File rdir = new File(dir, "recuperato");
            rdir.mkdirs();
            String url2 = "jdbc:h2:" + new File(rdir, "rec").getAbsolutePath();
            Class<?> rs = Class.forName(h2Pkg + ".tools.RunScript", true, h2Loader);
            rs.getMethod("execute", String.class, String.class, String.class, String.class, java.nio.charset.Charset.class, boolean.class)
                    .invoke(null, url2, "sa", "", sql.getAbsolutePath(), StandardCharsets.UTF_8, true);
            int n = leggiTabelle(url2, tab, nomi, roba, falliti, cont);
            getLogger().info("Recupero riuscito: " + n + " casse.");
            return n;
        }
    }

    private int leggiTabelle(String url, String tab, Map<UUID, String> nomi, Map<UUID, List<ItemStack>> roba,
                             List<String> falliti, int[] cont) throws Exception {
        Map<UUID, String> n1 = new LinkedHashMap<>();
        Map<UUID, List<ItemStack>> r1 = new LinkedHashMap<>();
        List<String> f1 = new ArrayList<>();
        int righe = 0, over = 0;
        try (Connection con = connetti(url)) {
            try (Statement st = con.createStatement(); ResultSet rs = st.executeQuery("SELECT player_uuid, player_name, chest_data FROM " + tab)) {
                while (rs.next()) {
                    righe++;
                    String u = rs.getString(1);
                    try {
                        UUID id = UUID.fromString(u);
                        n1.put(id, rs.getString(2));
                        List<ItemStack> l = r1.computeIfAbsent(id, k -> new ArrayList<>());
                        for (ItemStack i : decodifica(rs.getString(3))) l.add(i);
                    } catch (Throwable t) { f1.add(u); getLogger().severe("Import: non leggo la cassa di " + u + ": " + t); }
                }
            }
            try (Statement st = con.createStatement(); ResultSet rs = st.executeQuery("SELECT player_uuid, overflow_data FROM " + tab + "_overflow")) {
                while (rs.next()) {
                    String u = rs.getString(1);
                    try {
                        UUID id = UUID.fromString(u);
                        List<ItemStack> l = r1.computeIfAbsent(id, k -> new ArrayList<>());
                        for (ItemStack i : decodifica(rs.getString(2))) if (i != null) { l.add(i); over++; }
                    } catch (Throwable t) { f1.add(u); getLogger().severe("Import: non leggo l'overflow di " + u + ": " + t); }
                }
            } catch (SQLException noTab) { getLogger().info("Import: nessuna tabella overflow."); }
        }
        nomi.putAll(n1); roba.putAll(r1);
        for (String f : f1) if (!falliti.contains(f)) falliti.add(f);
        cont[0] += righe; cont[1] += over;
        return r1.size();
    }

    /** backup_xxx.zip -> data/h2_database_backup.zip -> enderchests.mv.db */
    private static File estraiBackup(File zip, File dir) throws IOException {
        dir.mkdirs();
        File interno = new File(dir, "interno.zip");
        boolean trovato = false;
        try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new FileInputStream(zip))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                if (e.getName().endsWith(".zip")) { Files.copy(z, interno.toPath(), StandardCopyOption.REPLACE_EXISTING); trovato = true; break; }
                if (e.getName().endsWith(".mv.db")) {
                    File out = new File(dir, "enderchests.mv.db");
                    Files.copy(z, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    return out;
                }
            }
        }
        if (!trovato) return null;
        try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new FileInputStream(interno))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                if (e.getName().endsWith(".mv.db")) {
                    File out = new File(dir, "enderchests.mv.db");
                    Files.copy(z, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    return out;
                }
            }
        }
        return null;
    }

    private static void cancella(Path p) throws IOException {
        if (!Files.exists(p)) return;
        try (java.util.stream.Stream<Path> s = Files.walk(p)) {
            List<Path> l = new ArrayList<>();
            s.forEach(l::add);
            Collections.reverse(l);
            for (Path x : l) Files.deleteIfExists(x);
        }
    }

    private static void copiaCartella(Path da, Path a) throws IOException {
        try (java.util.stream.Stream<Path> s = Files.walk(da)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                Path dest = a.resolve(da.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(dest);
                else { Files.createDirectories(dest.getParent()); Files.copy(p, dest, StandardCopyOption.REPLACE_EXISTING); }
            }
        }
    }
}
