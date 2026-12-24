package it.negozio;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.util.*;

/**
 * Ordini stile DonutSMP:
 *  /order                         -> lista di tutti gli ordini (clicca per consegnare)
 *  /order crea <oggetto> <quantità> <prezzo cad.>  -> crei un ordine (i soldi vengono messi da parte)
 *  /order miei                    -> i tuoi ordini: ritira gli oggetti o annulla
 */
public final class Ordini implements Listener {

    static final int MAX_ORDINI = 5;

    static final class Ordine {
        int id; UUID padrone; String nomePadrone; Material mat; int quantita; double prezzo; int consegnati; int ritirati;
        int mancanti() { return Math.max(0, quantita - consegnati); }
        int daRitirare() { return Math.max(0, consegnati - ritirati); }
        boolean completo() { return consegnati >= quantita; }
    }

    static final class MenuLista implements InventoryHolder {
        Inventory inv; int pagina; final Map<Integer, Integer> slotOrdine = new HashMap<>();
        public Inventory getInventory() { return inv; }
    }
    static final class MenuConsegna implements InventoryHolder {
        Inventory inv; int id;
        public Inventory getInventory() { return inv; }
    }
    static final class MenuMiei implements InventoryHolder {
        Inventory inv; final Map<Integer, Integer> slotOrdine = new HashMap<>();
        public Inventory getInventory() { return inv; }
    }

    private final NegozioPlugin plugin;
    private final File file;
    private final Map<Integer, Ordine> ordini = new LinkedHashMap<>();
    private int prossimoId = 1;

    Ordini(NegozioPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "ordini.yml");
        carica();
    }

    // ================== SALVATAGGIO ==================

    private void carica() {
        ordini.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        prossimoId = Math.max(1, y.getInt("prossimo-id"));
        ConfigurationSection s = y.getConfigurationSection("ordini");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                Ordine o = new Ordine();
                o.id = Integer.parseInt(k);
                o.padrone = UUID.fromString(s.getString(k + ".padrone"));
                o.nomePadrone = s.getString(k + ".nome");
                o.mat = Material.matchMaterial(s.getString(k + ".oggetto"));
                o.quantita = s.getInt(k + ".quantita");
                o.prezzo = s.getDouble(k + ".prezzo");
                o.consegnati = s.getInt(k + ".consegnati");
                o.ritirati = s.getInt(k + ".ritirati");
                if (o.mat != null) ordini.put(o.id, o);
                prossimoId = Math.max(prossimoId, o.id + 1);
            } catch (Throwable t) {
                plugin.getLogger().warning("Ordine non valido in ordini.yml: " + k);
            }
        }
    }

    private void salva() {
        try {
            YamlConfiguration y = new YamlConfiguration();
            y.set("prossimo-id", prossimoId);
            for (Ordine o : ordini.values()) {
                String b = "ordini." + o.id + ".";
                y.set(b + "padrone", o.padrone.toString());
                y.set(b + "nome", o.nomePadrone);
                y.set(b + "oggetto", o.mat.name().toLowerCase(Locale.ROOT));
                y.set(b + "quantita", o.quantita);
                y.set(b + "prezzo", o.prezzo);
                y.set(b + "consegnati", o.consegnati);
                y.set(b + "ritirati", o.ritirati);
            }
            NegozioPlugin.scrivi(file, y.saveToString());
        } catch (Throwable t) {
            plugin.getLogger().warning("Impossibile salvare ordini.yml: " + t);
        }
    }

    // ================== COMANDO ==================

    boolean comando(Player p, String[] args) {
        if (plugin.economia() == null) { p.sendMessage("§cGli ordini non sono disponibili: manca il plugin dei soldi."); return true; }
        if (args.length == 0) { apriLista(p, 0); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("miei") || sub.equals("mine")) { apriMiei(p); return true; }
        if (sub.equals("crea") || sub.equals("create")) { crea(p, args); return true; }
        p.sendMessage("§d§lORDINI");
        p.sendMessage("§e/order §7- vedi gli ordini e consegna oggetti per guadagnare");
        p.sendMessage("§e/order crea <oggetto> <quantità> <prezzo> §7- es. §f/order crea sugar_cane 640 10");
        p.sendMessage("§e/order miei §7- ritira gli oggetti dei tuoi ordini o annullali");
        return true;
    }

    List<String> suggerimenti(String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : new String[]{"crea", "miei"}) if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("crea")) {
            String pre = args[1].toLowerCase(Locale.ROOT);
            if (pre.length() >= 1) for (Material m : Material.values()) {
                if (out.size() >= 40) break;
                String n = m.name().toLowerCase(Locale.ROOT);
                if (n.startsWith(pre) && m.isItem() && !m.isAir()) out.add(n);
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("crea")) {
            out.addAll(Arrays.asList("64", "640", "1000"));
        } else if (args.length == 4 && args[0].equalsIgnoreCase("crea")) {
            out.addAll(Arrays.asList("5", "10", "50"));
        }
        return out;
    }

    private void crea(Player p, String[] args) {
        if (args.length < 4) { p.sendMessage("§eUso: /order crea <oggetto> <quantità> <prezzo per 1>  §7(es. /order crea bone 1000 15)"); return; }
        Material m = Material.matchMaterial(args[1]);
        if (args[1].equalsIgnoreCase("mano") || args[1].equalsIgnoreCase("hand")) {
            ItemStack h = p.getInventory().getItemInMainHand();
            m = h == null ? null : h.getType();
        }
        if (m == null || m.isAir() || !m.isItem()) { p.sendMessage("§cOggetto non valido: §f" + args[1] + "§c. Usa il nome in inglese, es. §fsugar_cane§c."); return; }
        int q; double prezzo;
        try { q = Integer.parseInt(args[2]); } catch (Throwable t) { p.sendMessage("§cQuantità non valida."); return; }
        prezzo = leggiSoldi(args[3]);
        if (q < 1 || q > 1_000_000) { p.sendMessage("§cLa quantità deve essere tra 1 e 1.000.000."); return; }
        if (prezzo < 0.01) { p.sendMessage("§cPrezzo non valido. Esempi: §f10§c, §f2.5§c, §f1k"); return; }
        int miei = 0;
        for (Ordine o : ordini.values()) if (o.padrone.equals(p.getUniqueId()) && !o.completo()) miei++;
        if (miei >= MAX_ORDINI) { p.sendMessage("§cPuoi avere al massimo " + MAX_ORDINI + " ordini aperti."); return; }
        double totale = Math.round(q * prezzo * 100) / 100.0;
        if (!plugin.economia().has(p, totale)) { p.sendMessage("§cNon hai abbastanza soldi: servono §f" + NegozioPlugin.soldi(totale) + "§c."); return; }
        if (!plugin.economia().withdrawPlayer(p, totale).transactionSuccess()) { p.sendMessage("§cPagamento non riuscito."); return; }
        Ordine o = new Ordine();
        o.id = prossimoId++; o.padrone = p.getUniqueId(); o.nomePadrone = p.getName(); o.mat = m;
        o.quantita = q; o.prezzo = prezzo;
        ordini.put(o.id, o);
        salva();
        p.sendMessage("§d✦ §aOrdine creato: §f" + q + "x " + nome(m) + " §aa §f" + NegozioPlugin.soldi(prezzo) + " §acad. §7(totale " + NegozioPlugin.soldi(totale) + " messo da parte)");
    }

    private static double leggiSoldi(String s) {
        try {
            s = s.toLowerCase(Locale.ROOT).replace(",", ".").replace("$", "");
            double mol = 1;
            if (s.endsWith("k")) { mol = 1000; s = s.substring(0, s.length() - 1); }
            else if (s.endsWith("m")) { mol = 1_000_000; s = s.substring(0, s.length() - 1); }
            double v = Double.parseDouble(s) * mol;
            if (Double.isNaN(v) || Double.isInfinite(v) || v > 1e12) return -1;
            return Math.floor(v * 100) / 100.0;
        } catch (Throwable t) { return -1; }
    }

    static String nome(Material m) {
        String n = m.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    // ================== MENU LISTA ==================

    private List<Ordine> aperti() {
        List<Ordine> l = new ArrayList<>();
        for (Ordine o : ordini.values()) if (!o.completo()) l.add(o);
        Collections.reverse(l); // i più nuovi prima
        return l;
    }

    void apriLista(Player p, int pagina) {
        List<Ordine> l = aperti();
        int pagine = Math.max(1, (l.size() + 44) / 45);
        pagina = Math.max(0, Math.min(pagina, pagine - 1));
        MenuLista h = new MenuLista();
        h.pagina = pagina;
        Inventory inv = Bukkit.createInventory(h, 54, "§5§lOrdini §8(" + (pagina + 1) + "/" + pagine + ")");
        h.inv = inv;
        for (int i = 0; i < 45 && pagina * 45 + i < l.size(); i++) {
            Ordine o = l.get(pagina * 45 + i);
            List<String> lore = new ArrayList<>();
            lore.add("§7Da: §f" + o.nomePadrone);
            lore.add("§7Paga: §a" + NegozioPlugin.soldi(o.prezzo) + " §7per 1");
            lore.add("§7Consegnati: §f" + o.consegnati + "§7/§f" + o.quantita);
            lore.add("§7Guadagno massimo: §a" + NegozioPlugin.soldi(o.prezzo * o.mancanti()));
            lore.add("");
            lore.add(o.padrone.equals(p.getUniqueId()) ? "§8(è un tuo ordine)" : "§eClicca per consegnare!");
            inv.setItem(i, icona(o.mat, "§d" + nome(o.mat), lore));
            h.slotOrdine.put(i, o.id);
        }
        if (pagina > 0) inv.setItem(45, icona(Material.matchMaterial("arrow"), "§ePagina precedente", null));
        inv.setItem(48, icona(Material.matchMaterial("book"), "§bCome creare un ordine", Arrays.asList(
                "§7Scrivi:", "§f/order crea <oggetto> <quantità> <prezzo>", "§7es. §f/order crea bone 1000 15",
                "", "§7I soldi vengono messi da parte subito.", "§7Chi consegna viene pagato all'istante.")));
        inv.setItem(50, icona(Material.matchMaterial("chest"), "§aI miei ordini", Arrays.asList("§7Ritira gli oggetti o annulla")));
        if (pagina < pagine - 1) inv.setItem(53, icona(Material.matchMaterial("arrow"), "§ePagina successiva", null));
        p.openInventory(inv);
    }

    private static ItemStack icona(Material m, String nome, List<String> lore) {
        if (m == null) m = Material.matchMaterial("paper");
        ItemStack i = ItemStack.of(m, 1);
        ItemMeta meta = i.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(nome);
            if (lore != null) meta.setLore(lore);
            i.setItemMeta(meta);
        }
        return i;
    }

    // ================== MENU MIEI ==================

    void apriMiei(Player p) {
        MenuMiei h = new MenuMiei();
        Inventory inv = Bukkit.createInventory(h, 27, "§5§lI miei ordini");
        h.inv = inv;
        int s = 0;
        for (Ordine o : ordini.values()) {
            if (!o.padrone.equals(p.getUniqueId()) || s >= 18) continue;
            List<String> lore = new ArrayList<>();
            lore.add("§7Consegnati: §f" + o.consegnati + "§7/§f" + o.quantita + (o.completo() ? " §a✔ Completo" : ""));
            lore.add("§7Prezzo: §a" + NegozioPlugin.soldi(o.prezzo) + " §7per 1");
            lore.add("§7Da ritirare: §f" + o.daRitirare());
            lore.add("");
            lore.add("§eClick sinistro: §fritira gli oggetti");
            if (!o.completo()) lore.add("§cClick destro: §fannulla (ti ridò " + NegozioPlugin.soldi(o.prezzo * o.mancanti()) + ")");
            inv.setItem(s, icona(o.mat, "§d" + nome(o.mat), lore));
            h.slotOrdine.put(s, o.id);
            s++;
        }
        if (s == 0) inv.setItem(13, icona(Material.matchMaterial("barrier"), "§7Non hai ordini", Arrays.asList("§f/order crea <oggetto> <quantità> <prezzo>")));
        inv.setItem(22, icona(Material.matchMaterial("arrow"), "§eTorna agli ordini", null));
        p.openInventory(inv);
    }

    private void ritira(Player p, Ordine o) {
        int da = o.daRitirare();
        if (da <= 0) { p.sendMessage("§7Non c'è niente da ritirare in questo ordine."); }
        int max = Math.max(1, o.mat.getMaxStackSize());
        int dati = 0;
        while (da - dati > 0) {
            int n = Math.min(max, da - dati);
            Map<Integer, ItemStack> resto = p.getInventory().addItem(ItemStack.of(o.mat, n));
            int avanzati = 0;
            for (ItemStack r : resto.values()) avanzati += r.getAmount();
            dati += n - avanzati;
            if (avanzati > 0) { p.sendMessage("§eInventario pieno! Il resto rimane nell'ordine."); break; }
        }
        o.ritirati += dati;
        if (dati > 0) p.sendMessage("§aHai ritirato §f" + dati + "x " + nome(o.mat) + "§a.");
        if (o.completo() && o.daRitirare() == 0) {
            ordini.remove(o.id);
            p.sendMessage("§7Ordine concluso e rimosso.");
        }
        salva();
    }

    private void annulla(Player p, Ordine o) {
        if (o.completo()) { ritira(p, o); return; }
        double rimborso = Math.round(o.prezzo * o.mancanti() * 100) / 100.0;
        plugin.economia().depositPlayer(p, rimborso);
        o.quantita = o.consegnati; // l'ordine si chiude
        p.sendMessage("§eOrdine annullato. Ti ho ridato §f" + NegozioPlugin.soldi(rimborso) + "§e.");
        if (o.daRitirare() > 0) ritira(p, o);
        else { ordini.remove(o.id); salva(); }
    }

    // ================== EVENTI ==================

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        InventoryHolder holder = e.getInventory().getHolder();
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (holder instanceof MenuLista h) {
            e.setCancelled(true);
            int slot = e.getRawSlot();
            if (slot == 45) { apriDopo(p, () -> apriLista(p, h.pagina - 1)); return; }
            if (slot == 53) { apriDopo(p, () -> apriLista(p, h.pagina + 1)); return; }
            if (slot == 50) { apriDopo(p, () -> apriMiei(p)); return; }
            Integer id = h.slotOrdine.get(slot);
            if (id == null) return;
            Ordine o = ordini.get(id);
            if (o == null || o.completo()) { apriDopo(p, () -> apriLista(p, h.pagina)); return; }
            if (o.padrone.equals(p.getUniqueId())) { p.sendMessage("§cNon puoi consegnare al tuo stesso ordine."); return; }
            apriDopo(p, () -> apriConsegna(p, o));
        } else if (holder instanceof MenuMiei h) {
            e.setCancelled(true);
            int slot = e.getRawSlot();
            if (slot == 22) { apriDopo(p, () -> apriLista(p, 0)); return; }
            Integer id = h.slotOrdine.get(slot);
            if (id == null) return;
            Ordine o = ordini.get(id);
            if (o == null) return;
            if (e.isRightClick()) annulla(p, o); else ritira(p, o);
            apriDopo(p, () -> apriMiei(p));
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        InventoryHolder h = e.getInventory().getHolder();
        if (h instanceof MenuLista || h instanceof MenuMiei) e.setCancelled(true);
    }

    private void apriDopo(Player p, Runnable r) {
        Bukkit.getScheduler().runTask(plugin, () -> { p.closeInventory(); r.run(); });
    }

    private void apriConsegna(Player p, Ordine o) {
        MenuConsegna h = new MenuConsegna();
        h.id = o.id;
        Inventory inv = Bukkit.createInventory(h, 54, "§5Consegna " + nome(o.mat) + " §8(" + o.mancanti() + ")");
        h.inv = inv;
        p.openInventory(inv);
        p.sendMessage("§7Metti dentro §f" + nome(o.mat) + " §7e chiudi il menu. Paga §a" + NegozioPlugin.soldi(o.prezzo) + " §7per 1 (ne mancano §f" + o.mancanti() + "§7).");
    }

    @EventHandler
    public void onChiudi(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof MenuConsegna h)) return;
        if (!(e.getPlayer() instanceof Player p)) return;
        Inventory inv = e.getInventory();
        Ordine o = ordini.get(h.id);
        ItemStack[] cont = inv.getContents();
        List<ItemStack> daRidare = new ArrayList<>();
        int consegnati = 0;
        for (int i = 0; i < cont.length; i++) {
            ItemStack s = cont[i];
            if (s == null || s.getType().isAir()) continue;
            inv.setItem(i, null);
            if (o == null || o.completo() || !NegozioPlugin.eNormale(s, o.mat)) { daRidare.add(s); continue; }
            int prendi = Math.min(s.getAmount(), o.mancanti());
            o.consegnati += prendi;
            consegnati += prendi;
            if (prendi < s.getAmount()) { ItemStack r = s.clone(); r.setAmount(s.getAmount() - prendi); daRidare.add(r); }
        }
        for (ItemStack s : daRidare)
            for (ItemStack resto : p.getInventory().addItem(s).values())
                p.getWorld().dropItemNaturally(p.getLocation(), resto);
        if (o == null) { p.sendMessage("§cQuesto ordine non esiste più."); return; }
        if (consegnati > 0) {
            double guadagno = Math.round(consegnati * o.prezzo * 100) / 100.0;
            plugin.economia().depositPlayer(p, guadagno);
            p.sendMessage("§d✦ §aHai consegnato §f" + consegnati + "x " + nome(o.mat) + " §aa §f" + o.nomePadrone + " §ae guadagnato §f" + NegozioPlugin.soldi(guadagno) + "§a!");
            Player padrone = Bukkit.getPlayer(o.padrone);
            if (padrone != null) padrone.sendMessage("§d✦ §f" + p.getName() + " §7ha consegnato §f" + consegnati + "x " + nome(o.mat) + " §7al tuo ordine. Ritirali con §f/order miei§7.");
            if (o.completo() && padrone != null) padrone.sendMessage("§a✔ Il tuo ordine di " + nome(o.mat) + " è completo!");
            salva();
        }
        if (!daRidare.isEmpty()) p.sendMessage("§eGli oggetti che non servivano ti sono stati ridati.");
    }
}
