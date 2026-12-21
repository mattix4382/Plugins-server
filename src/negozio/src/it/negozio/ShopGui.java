package it.negozio;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

/**
 * /shopgui: crei il tuo oggetto (armatura, arma, attrezzo o oggetto del negozio)
 * scegliendo incantesimi e trim. Il prezzo e la somma di:
 * oggetto (prezzo del negozio o dei suoi materiali) + libri del negozio + trim (modello + materiale).
 */
final class ShopGui implements Listener {

    static final String P = "§6§lShopGUI §8» §r";
    private final NegozioPlugin plugin;
    private final Map<UUID, Stato> stati = new HashMap<>();

    /** oggetti creati e salvati da ogni giocatore (restano anche dopo il riavvio) */
    private final Map<UUID, List<String>> salvati = new HashMap<>();
    private final Set<UUID> modifica = new HashSet<>();
    static final int MAX_SALVATI = 9;

    ShopGui(NegozioPlugin plugin) { this.plugin = plugin; carica(); }

    // ===================== SALVATAGGIO =====================

    private java.io.File file() { return new java.io.File(plugin.getDataFolder(), "shopgui-salvati.txt"); }

    static String codifica(Stato s) {
        StringBuilder b = new StringBuilder(s.oggetto.name()).append('|');
        boolean primo = true;
        for (Map.Entry<String, Integer> e : s.ench.entrySet()) { if (!primo) b.append(','); b.append(e.getKey()).append(':').append(e.getValue()); primo = false; }
        b.append('|').append(s.modello == null ? "" : s.modello).append('|').append(s.materiale == null ? "" : s.materiale);
        return b.toString();
    }

    static Stato decodifica(String t) {
        String[] p = t.split("\\|", -1);
        if (p.length < 4) return null;
        Material m = Material.matchMaterial(p[0]);
        if (m == null) return null;
        Stato s = new Stato(); s.oggetto = m;
        if (!p[1].isEmpty()) for (String e : p[1].split(",")) {
            String[] kv = e.split(":"); if (kv.length != 2) continue;
            try { s.ench.put(kv[0], Integer.parseInt(kv[1])); } catch (NumberFormatException ignored) { }
        }
        s.modello = p[2].isEmpty() ? null : p[2];
        s.materiale = p[3].isEmpty() ? null : p[3];
        return s;
    }

    private void carica() {
        try {
            java.io.File f = file();
            if (!f.exists()) return;
            for (String riga : java.nio.file.Files.readAllLines(f.toPath())) {
                String[] p = riga.split("\t");
                if (p.length != 3) continue;
                UUID u; try { u = UUID.fromString(p[0]); } catch (IllegalArgumentException ex) { continue; }
                if (p[1].equals("C")) { Stato s = decodifica(p[2]); if (s != null) stati.put(u, s); }
                else if (p[1].equals("S")) salvati.computeIfAbsent(u, k -> new ArrayList<>()).add(p[2]);
            }
        } catch (Exception ex) { plugin.getLogger().warning("ShopGUI: non riesco a leggere i salvati: " + ex); }
    }

    private void salva() {
        try {
            List<String> righe = new ArrayList<>();
            for (Map.Entry<UUID, Stato> e : stati.entrySet()) if (e.getValue().oggetto != null) righe.add(e.getKey() + "\tC\t" + codifica(e.getValue()));
            for (Map.Entry<UUID, List<String>> e : salvati.entrySet()) for (String x : e.getValue()) righe.add(e.getKey() + "\tS\t" + x);
            plugin.getDataFolder().mkdirs();
            java.nio.file.Files.write(file().toPath(), righe);
        } catch (Exception ex) { plugin.getLogger().warning("ShopGUI: non riesco a salvare: " + ex); }
    }

    private void ricorda(UUID u, Stato s) {
        if (s.oggetto == null) return;
        List<String> l = salvati.computeIfAbsent(u, k -> new ArrayList<>());
        String c = codifica(s);
        l.remove(c);
        l.add(0, c);
        while (l.size() > MAX_SALVATI) l.remove(l.size() - 1);
    }

    private ItemStack icona(Stato s, boolean mod) {
        ItemStack it = ItemStack.of(s.oggetto);
        ItemMeta m = it.getItemMeta();
        if (m != null) {
            List<String> lore = new ArrayList<>();
            for (Map.Entry<String, Integer> e : s.ench.entrySet())
                lore.add("§d" + nomeEnch(e.getKey()) + (maxEnch(e.getKey()) > 1 && e.getValue() < ROMANI.length ? " " + ROMANI[e.getValue()] : ""));
            if (s.modello != null && s.materiale != null) lore.add("§bTrim " + s.modello + " (" + s.materiale + ")");
            lore.add("§6Prezzo: §e" + NegozioPlugin.soldi(totale(s)));
            lore.add("");
            lore.add(mod ? "§cClick: togli dalla lista" : "§aClick: usa questo");
            m.setLore(lore);
            it.setItemMeta(m);
        }
        return it;
    }

    static final class Stato {
        Material oggetto; final LinkedHashMap<String, Integer> ench = new LinkedHashMap<>();
        String modello, materiale; int pagina;
    }

    static final class Menu implements InventoryHolder {
        final String tipo; Inventory inv; final List<String> chiavi = new ArrayList<>();
        Menu(String tipo) { this.tipo = tipo; }
        public Inventory getInventory() { return inv; }
    }

    // ===================== DATI =====================

    static final String[] PEZZI = {"helmet", "chestplate", "leggings", "boots"};
    static final String[] MAT_ARMA = {"leather", "chainmail", "iron", "golden", "diamond", "netherite"};
    static final String[] ATTREZZI = {"sword", "axe", "pickaxe", "shovel", "hoe", "spear"};
    static final String[] MAT_ATTR = {"wooden", "stone", "iron", "golden", "diamond", "netherite"};
    static final String[] ALTRI = {"bow", "crossbow", "trident", "mace", "shield", "fishing_rod", "shears", "flint_and_steel", "elytra", "turtle_helmet"};

    static final String[] MODELLI = {"sentry", "dune", "coast", "wild", "ward", "eye", "vex", "tide", "snout", "rib", "spire",
        "wayfinder", "shaper", "silence", "raiser", "host", "flow", "bolt"};
    /** materiale del trim -> oggetto che serve */
    static final String[][] MAT_TRIM = {{"iron", "iron_ingot"}, {"copper", "copper_ingot"}, {"gold", "gold_ingot"}, {"lapis", "lapis_lazuli"},
        {"emerald", "emerald"}, {"diamond", "diamond"}, {"netherite", "netherite_ingot"}, {"redstone", "redstone"},
        {"amethyst", "amethyst_shard"}, {"quartz", "quartz"}, {"resin", "resin_brick"}};
    static final double PREZZO_MODELLO = 250_000;

    static final String[] PROT = {"protection", "fire_protection", "blast_protection", "projectile_protection"};
    static final String[] DANNO = {"sharpness", "smite", "bane_of_arthropods"};
    static final String[][] CONFLITTI = {PROT, DANNO, {"silk_touch", "fortune"}, {"infinity", "mending"}, {"depth_strider", "frost_walker"},
        {"multishot", "piercing"}, {"riptide", "loyalty"}, {"riptide", "channeling"}, {"density", "breach", "smite", "bane_of_arthropods"}};

    static List<String> incantesimi(Material m) {
        String n = m.name().toLowerCase(Locale.ROOT);
        List<String> l = new ArrayList<>();
        if (n.endsWith("_helmet") || n.endsWith("_chestplate") || n.endsWith("_leggings") || n.endsWith("_boots")) {
            l.addAll(Arrays.asList(PROT)); l.add("thorns");
            if (n.endsWith("_helmet")) { l.add("respiration"); l.add("aqua_affinity"); }
            if (n.endsWith("_leggings")) l.add("swift_sneak");
            if (n.endsWith("_boots")) { l.add("feather_falling"); l.add("depth_strider"); l.add("frost_walker"); l.add("soul_speed"); }
        } else if (n.endsWith("_sword")) {
            l.addAll(Arrays.asList(DANNO)); l.add("knockback"); l.add("fire_aspect"); l.add("looting"); l.add("sweeping_edge");
        } else if (n.endsWith("_axe")) {
            l.addAll(Arrays.asList(DANNO)); l.add("efficiency"); l.add("silk_touch"); l.add("fortune");
        } else if (n.endsWith("_pickaxe") || n.endsWith("_shovel") || n.endsWith("_hoe")) {
            l.add("efficiency"); l.add("silk_touch"); l.add("fortune");
        } else if (n.endsWith("_spear")) {
            l.addAll(Arrays.asList(DANNO)); l.add("knockback"); l.add("fire_aspect"); l.add("looting"); l.add("lunge");
        } else switch (n) {
            case "bow" -> { l.add("power"); l.add("punch"); l.add("flame"); l.add("infinity"); }
            case "crossbow" -> { l.add("multishot"); l.add("piercing"); l.add("quick_charge"); }
            case "trident" -> { l.add("loyalty"); l.add("riptide"); l.add("channeling"); l.add("impaling"); }
            case "mace" -> { l.add("density"); l.add("breach"); l.add("smite"); l.add("bane_of_arthropods"); l.add("wind_burst"); l.add("fire_aspect"); }
            case "fishing_rod" -> { l.add("luck_of_the_sea"); l.add("lure"); }
            case "shears" -> l.add("efficiency");
            case "elytra", "shield", "flint_and_steel", "turtle_helmet" -> { if (n.equals("turtle_helmet")) { l.addAll(Arrays.asList(PROT)); l.add("respiration"); l.add("aqua_affinity"); l.add("thorns"); } }
            default -> { return l; }
        }
        l.add("unbreaking"); l.add("mending"); l.add("binding_curse"); l.add("vanishing_curse");
        if (!(n.endsWith("_helmet") || n.endsWith("_chestplate") || n.endsWith("_leggings") || n.endsWith("_boots") || n.equals("elytra"))) l.remove("binding_curse");
        return l;
    }

    static boolean armatura(Material m) {
        String n = m.name().toLowerCase(Locale.ROOT);
        return n.endsWith("_helmet") || n.endsWith("_chestplate") || n.endsWith("_leggings") || n.endsWith("_boots");
    }

    private static Object[] libro(String id) {
        for (Object[] l : NegozioPlugin.libri()) if (l[0].equals(id)) return l;
        return null;
    }
    static String nomeEnch(String id) { Object[] l = libro(id); return l == null ? id : (String) l[1]; }
    static int maxEnch(String id) { Object[] l = libro(id); return l == null ? 1 : (Integer) l[2]; }
    static final String[] ROMANI = {"", "I", "II", "III", "IV", "V"};

    String conflitto(Stato s, String id) {
        for (String[] g : CONFLITTI) {
            if (!Arrays.asList(g).contains(id)) continue;
            for (String x : g) if (!x.equals(id) && s.ench.containsKey(x)) return x;
        }
        return null;
    }

    // ===================== PREZZI =====================

    private final Map<Material, Double> memo = new HashMap<>();

    /** quanto costa l'oggetto base (tassa compresa), -1 se non si puo avere */
    double prezzoOggetto(Material m) {
        if (m == null) return -1;
        Double x = memo.get(m);
        if (x != null) return x;
        memo.put(m, -1.0); // evita giri infiniti
        double v = plugin.compraNegozio(m);
        String n = m.name().toLowerCase(Locale.ROOT);
        if (v <= 0 && n.startsWith("netherite_") && !n.equals("netherite_ingot") && !n.equals("netherite_block")) {
            double base = prezzoOggetto(Material.matchMaterial("diamond_" + n.substring(10)));
            double ing = prezzoOggetto(Material.matchMaterial("netherite_ingot"));
            double tpl = prezzoOggetto(Material.matchMaterial("netherite_upgrade_smithing_template"));
            if (base > 0 && ing > 0 && tpl > 0) v = base + ing + tpl;
        }
        if (v <= 0) {
            // da un blocco del negozio (diamante = blocco di diamante / 9)
            String[][] blocchi = {{"diamond", "diamond_block"}, {"iron_ingot", "iron_block"}, {"gold_ingot", "gold_block"}, {"emerald", "emerald_block"},
                {"lapis_lazuli", "lapis_block"}, {"redstone", "redstone_block"}, {"copper_ingot", "copper_block"}, {"coal", "coal_block"}, {"netherite_ingot", "netherite_block"}};
            for (String[] b : blocchi) if (b[0].equals(n)) { double bl = plugin.compraNegozio(Material.matchMaterial(b[1])); if (bl > 0) v = bl / 9; }
        }
        if (v <= 0) v = daRicetta(m);
        if (v <= 0) { double s = plugin.valoreBase(m); if (s > 0) v = s * 4; }
        memo.put(m, v);
        return v;
    }

    private double daRicetta(Material m) {
        double best = -1;
        try {
            Iterator<org.bukkit.inventory.Recipe> it = Bukkit.recipeIterator();
            while (it.hasNext()) {
                org.bukkit.inventory.Recipe r = it.next();
                if (r.getResult() == null || r.getResult().getType() != m) continue;
                List<List<Material>> sl = new ArrayList<>();
                if (r instanceof org.bukkit.inventory.ShapedRecipe sr) {
                    for (String riga : sr.getShape()) for (char c : riga.toCharArray()) {
                        org.bukkit.inventory.RecipeChoice ch = sr.getChoiceMap().get(c);
                        if (ch instanceof org.bukkit.inventory.RecipeChoice.MaterialChoice mc) sl.add(mc.getChoices());
                    }
                } else if (r instanceof org.bukkit.inventory.ShapelessRecipe sh) {
                    for (org.bukkit.inventory.RecipeChoice ch : sh.getChoiceList())
                        if (ch instanceof org.bukkit.inventory.RecipeChoice.MaterialChoice mc) sl.add(mc.getChoices());
                } else continue;
                double tot = 0; boolean ok = !sl.isEmpty();
                for (List<Material> sc : sl) {
                    double min = -1;
                    for (Material c : sc) { if (c == m) continue; double p = prezzoOggetto(c); if (p > 0 && (min < 0 || p < min)) min = p; }
                    if (min < 0) { ok = false; break; }
                    tot += min;
                }
                if (!ok) continue;
                double v = tot / Math.max(1, r.getResult().getAmount());
                if (best < 0 || v < best) best = v;
            }
        } catch (Throwable ignored) { }
        return best;
    }

    double prezzoTrimMat(String mat) {
        for (String[] t : MAT_TRIM) if (t[0].equals(mat)) return prezzoOggetto(Material.matchMaterial(t[1]));
        return -1;
    }

    double totale(Stato s) {
        if (s.oggetto == null) return -1;
        double t = prezzoOggetto(s.oggetto);
        if (t <= 0) return -1;
        for (Map.Entry<String, Integer> e : s.ench.entrySet()) t += Math.max(0, plugin.prezzoLibro(e.getKey(), e.getValue()));
        if (s.modello != null && s.materiale != null) t += PREZZO_MODELLO + Math.max(0, prezzoTrimMat(s.materiale));
        return t;
    }

    // ===================== MENU =====================

    void apri(Player p) {
        memo.clear();
        Stato s = stati.computeIfAbsent(p.getUniqueId(), k -> new Stato());
        salva();
        Menu h = new Menu("main");
        Inventory inv = Bukkit.createInventory(h, 54, "§6§lCrea il tuo oggetto");
        h.inv = inv;
        riempi(inv);
        if (s.oggetto == null) {
            inv.setItem(13, bottone("barrier", "§7Nessun oggetto", List.of("§7Scegli un oggetto qui sotto")));
        } else {
            ItemStack it = ItemStack.of(s.oggetto);
            ItemMeta m = it.getItemMeta();
            List<String> lore = new ArrayList<>();
            lore.add("§7Oggetto: §f" + NegozioPlugin.soldi(prezzoOggetto(s.oggetto)));
            for (Map.Entry<String, Integer> e : s.ench.entrySet())
                lore.add("§d" + nomeEnch(e.getKey()) + (maxEnch(e.getKey()) > 1 ? " " + ROMANI[e.getValue()] : "") + " §7" + NegozioPlugin.soldi(plugin.prezzoLibro(e.getKey(), e.getValue())));
            if (s.modello != null && s.materiale != null)
                lore.add("§bTrim " + s.modello + " (" + s.materiale + ") §7" + NegozioPlugin.soldi(PREZZO_MODELLO + Math.max(0, prezzoTrimMat(s.materiale))));
            lore.add("");
            lore.add("§6Totale: §e" + NegozioPlugin.soldi(totale(s)));
            m.setLore(lore);
            it.setItemMeta(m);
            inv.setItem(13, it);
        }
        inv.setItem(29, bottone("chest", "§a§lScegli oggetto", List.of("§7Armature, armi, attrezzi", "§7e gli oggetti del negozio")));
        boolean puoEnch = s.oggetto != null && !incantesimi(s.oggetto).isEmpty();
        inv.setItem(31, bottone(puoEnch ? "enchanted_book" : "book", "§d§lIncantesimi", List.of(puoEnch ? "§7Scegli incantesimi e livelli" : "§8Prima scegli un oggetto incantabile", "§7Prezzo = libri del negozio")));
        boolean puoTrim = s.oggetto != null && armatura(s.oggetto);
        inv.setItem(33, bottone("smithing_table", "§b§lTrim", List.of(puoTrim ? "§7Modello + materiale" : "§8Solo per le armature", "§7Modello: " + NegozioPlugin.soldi(PREZZO_MODELLO) + " + materiale")));
        boolean mod = modifica.contains(p.getUniqueId());
        List<String> sv = salvati.getOrDefault(p.getUniqueId(), List.of());
        for (int i = 0; i < Math.min(MAX_SALVATI, sv.size()); i++) {
            Stato x = decodifica(sv.get(i));
            if (x != null) inv.setItem(i, icona(x, mod));
        }
        inv.setItem(45, bottone("barrier", "§c§lSvuota", List.of("§7Ricomincia da capo", "§8(gli oggetti salvati restano)")));
        inv.setItem(47, bottone(mod ? "lime_dye" : "writable_book", mod ? "§a§lFine modifica" : "§e§lModifica salvati",
            List.of("§7In alto ci sono i tuoi oggetti salvati", mod ? "§7Clicca un oggetto per toglierlo" : "§7Clicca qui per toglierli")));
        if (mod) inv.setItem(51, bottone("lava_bucket", "§4§lTogli tutti", List.of("§7Toglie tutti gli oggetti salvati")));
        else if (s.oggetto != null) inv.setItem(51, bottone("name_tag", "§b§lSalva", List.of("§7Salva questo oggetto in alto", "§7(si salva anche quando lo compri)")));
        double t = totale(s);
        inv.setItem(49, bottone("emerald_block", "§a§lCompra", List.of(t > 0 ? "§7Totale: §e" + NegozioPlugin.soldi(t) : "§8Scegli prima un oggetto", "§8dentro c'è " + NegozioPlugin.TASSA_TXT + " tasse")));
        inv.setItem(53, bottone("arrow", "§7Chiudi", null));
        p.openInventory(inv);
    }

    private List<Material> candidati() {
        LinkedHashSet<Material> out = new LinkedHashSet<>();
        for (String mt : MAT_ARMA) for (String pz : PEZZI) agg(out, mt + "_" + pz);
        for (String mt : MAT_ATTR) for (String a : ATTREZZI) agg(out, mt + "_" + a);
        for (String a : ALTRI) agg(out, a);
        for (Material m : plugin.materialiNegozio()) out.add(m);
        List<Material> l = new ArrayList<>();
        for (Material m : out) if (prezzoOggetto(m) > 0) l.add(m);
        return l;
    }
    private static void agg(Set<Material> s, String n) { Material m = Material.matchMaterial(n); if (m != null) s.add(m); }

    void apriScelta(Player p, int pagina) {
        Stato s = stati.computeIfAbsent(p.getUniqueId(), k -> new Stato());
        List<Material> l = candidati();
        int pagine = Math.max(1, (l.size() + 44) / 45);
        pagina = Math.max(0, Math.min(pagina, pagine - 1));
        s.pagina = pagina;
        Menu h = new Menu("scegli");
        Inventory inv = Bukkit.createInventory(h, 54, "§a§lScegli oggetto §8(" + (pagina + 1) + "/" + pagine + ")");
        h.inv = inv;
        for (int i = 0; i < 45 && pagina * 45 + i < l.size(); i++) {
            Material m = l.get(pagina * 45 + i);
            h.chiavi.add(m.name());
            inv.setItem(i, bottone(m, null, List.of("§7Prezzo: §e" + NegozioPlugin.soldi(prezzoOggetto(m)), "§aClick: scegli")));
        }
        riempiFondo(inv);
        if (pagina > 0) inv.setItem(45, bottone("arrow", "§e« Pagina prima", null));
        if (pagina < pagine - 1) inv.setItem(53, bottone("arrow", "§ePagina dopo »", null));
        inv.setItem(49, bottone("oak_door", "§c« Indietro", null));
        p.openInventory(inv);
    }

    void apriEnch(Player p) {
        Stato s = stati.get(p.getUniqueId());
        if (s == null || s.oggetto == null) { apri(p); return; }
        List<String> l = incantesimi(s.oggetto);
        Menu h = new Menu("ench");
        Inventory inv = Bukkit.createInventory(h, 54, "§d§lIncantesimi");
        h.inv = inv;
        int i = 0;
        for (String id : l) {
            if (i >= 45) break;
            int lv = s.ench.getOrDefault(id, 0), max = maxEnch(id);
            String c = conflitto(s, id);
            List<String> lore = new ArrayList<>();
            lore.add("§7Livello: §f" + (lv == 0 ? "nessuno" : ROMANI[lv]) + " §8/ " + ROMANI[max]);
            for (int k = 1; k <= max; k++) lore.add("§8 " + ROMANI[k] + ": §7" + NegozioPlugin.soldi(plugin.prezzoLibro(id, k)));
            if (c != null && lv == 0) lore.add("§cNon va insieme a " + nomeEnch(c));
            else { lore.add("§aClick sinistro: §f+1 livello"); lore.add("§cClick destro: §f-1 livello"); }
            h.chiavi.add(id);
            inv.setItem(i++, bottone(lv > 0 ? "enchanted_book" : (c != null ? "red_stained_glass_pane" : "book"), (lv > 0 ? "§d§l" : "§f") + nomeEnch(id) + (lv > 0 && max > 1 ? " " + ROMANI[lv] : ""), lore));
        }
        riempiFondo(inv);
        inv.setItem(49, bottone("oak_door", "§c« Indietro", List.of("§7Totale: §e" + NegozioPlugin.soldi(totale(s)))));
        p.openInventory(inv);
    }

    void apriModelli(Player p) {
        Stato s = stati.get(p.getUniqueId());
        if (s == null || s.oggetto == null || !armatura(s.oggetto)) { apri(p); return; }
        Menu h = new Menu("modello");
        Inventory inv = Bukkit.createInventory(h, 54, "§b§lTrim: modello");
        h.inv = inv;
        int i = 0;
        for (String m : MODELLI) {
            Material icona = Material.matchMaterial(m + "_armor_trim_smithing_template");
            if (icona == null) continue;
            h.chiavi.add(m);
            inv.setItem(i++, bottone(icona, (m.equals(s.modello) ? "§b§l" : "§f") + m, List.of("§7Modello: §e" + NegozioPlugin.soldi(PREZZO_MODELLO), "§aClick: scegli")));
        }
        riempiFondo(inv);
        inv.setItem(45, bottone("barrier", "§cNessun trim", null));
        inv.setItem(49, bottone("oak_door", "§c« Indietro", null));
        p.openInventory(inv);
    }

    void apriMateriali(Player p) {
        Stato s = stati.get(p.getUniqueId());
        if (s == null || s.modello == null) { apri(p); return; }
        Menu h = new Menu("materiale");
        Inventory inv = Bukkit.createInventory(h, 54, "§b§lTrim: materiale");
        h.inv = inv;
        int i = 0;
        for (String[] t : MAT_TRIM) {
            Material icona = Material.matchMaterial(t[1]);
            double pr = prezzoTrimMat(t[0]);
            if (icona == null || pr <= 0) continue;
            h.chiavi.add(t[0]);
            inv.setItem(i++, bottone(icona, (t[0].equals(s.materiale) ? "§b§l" : "§f") + t[0], List.of("§7Materiale: §e" + NegozioPlugin.soldi(pr), "§aClick: scegli")));
        }
        riempiFondo(inv);
        inv.setItem(49, bottone("oak_door", "§c« Indietro", null));
        p.openInventory(inv);
    }

    // ===================== CLICK =====================

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int raw = e.getRawSlot();
        if (raw < 0 || raw >= e.getInventory().getSize()) return;
        Stato s = stati.computeIfAbsent(p.getUniqueId(), k -> new Stato());
        switch (h.tipo) {
            case "main" -> {
                boolean mod = modifica.contains(p.getUniqueId());
                List<String> sv = salvati.getOrDefault(p.getUniqueId(), new ArrayList<>());
                if (raw < MAX_SALVATI) {
                    if (raw >= sv.size()) return;
                    if (mod) { sv.remove(raw); p.sendMessage(P + "§7Oggetto tolto dai salvati."); }
                    else { Stato x = decodifica(sv.get(raw)); if (x != null) stati.put(p.getUniqueId(), x); }
                    salva(); apri(p); return;
                }
                if (raw == 47) { if (mod) modifica.remove(p.getUniqueId()); else modifica.add(p.getUniqueId()); apri(p); return; }
                if (raw == 51) {
                    if (mod) { salvati.remove(p.getUniqueId()); modifica.remove(p.getUniqueId()); p.sendMessage(P + "§7Tolti tutti gli oggetti salvati."); }
                    else if (s.oggetto != null) { ricorda(p.getUniqueId(), s); p.sendMessage(P + "§aOggetto salvato."); }
                    salva(); apri(p); return;
                }
                if (raw == 29) apriScelta(p, 0);
                else if (raw == 31 && s.oggetto != null && !incantesimi(s.oggetto).isEmpty()) apriEnch(p);
                else if (raw == 33 && s.oggetto != null && armatura(s.oggetto)) apriModelli(p);
                else if (raw == 45) { stati.remove(p.getUniqueId()); salva(); apri(p); }
                else if (raw == 49) compra(p, s);
                else if (raw == 53) p.closeInventory();
            }
            case "scegli" -> {
                if (raw < 45 && raw < h.chiavi.size()) {
                    Material m = Material.matchMaterial(h.chiavi.get(raw));
                    if (m != s.oggetto) { s.oggetto = m; s.ench.clear(); s.modello = null; s.materiale = null; }
                    apri(p);
                } else if (raw == 45) apriScelta(p, s.pagina - 1);
                else if (raw == 53) apriScelta(p, s.pagina + 1);
                else if (raw == 49) apri(p);
            }
            case "ench" -> {
                if (raw < 45 && raw < h.chiavi.size()) {
                    String id = h.chiavi.get(raw);
                    int lv = s.ench.getOrDefault(id, 0), max = maxEnch(id);
                    if (e.isRightClick()) lv = Math.max(0, lv - 1);
                    else { if (conflitto(s, id) != null) { p.sendMessage(P + "§cNon va insieme a " + nomeEnch(conflitto(s, id)) + "."); return; } lv = Math.min(max, lv + 1); }
                    if (lv == 0) s.ench.remove(id); else s.ench.put(id, lv);
                    apriEnch(p);
                } else if (raw == 49) apri(p);
            }
            case "modello" -> {
                if (raw < 45 && raw < h.chiavi.size()) { s.modello = h.chiavi.get(raw); apriMateriali(p); }
                else if (raw == 45) { s.modello = null; s.materiale = null; apri(p); }
                else if (raw == 49) apri(p);
            }
            case "materiale" -> {
                if (raw < 45 && raw < h.chiavi.size()) { s.materiale = h.chiavi.get(raw); apri(p); }
                else if (raw == 49) apriModelli(p);
            }
            default -> { }
        }
    }

    private void compra(Player p, Stato s) {
        double t = totale(s);
        if (t <= 0) { p.sendMessage(P + "§cScegli prima un oggetto."); return; }
        if (s.modello != null && s.materiale == null) { p.sendMessage(P + "§cScegli il materiale del trim."); return; }
        if (p.getInventory().firstEmpty() == -1) { p.sendMessage(P + "§cHai l'inventario pieno."); return; }
        if (!plugin.economia().has(p, t)) { p.sendMessage(P + "§cNon hai abbastanza soldi: servono §f" + NegozioPlugin.soldi(t) + "§c."); return; }
        if (!plugin.economia().withdrawPlayer(p, t).transactionSuccess()) { p.sendMessage(P + "§cPagamento non riuscito."); return; }
        StringBuilder comp = new StringBuilder();
        if (!s.ench.isEmpty()) {
            comp.append("minecraft:enchantments={");
            boolean primo = true;
            for (Map.Entry<String, Integer> e : s.ench.entrySet()) {
                if (!primo) comp.append(',');
                comp.append("\"minecraft:").append(e.getKey()).append("\":").append(e.getValue());
                primo = false;
            }
            comp.append('}');
        }
        if (s.modello != null && s.materiale != null) {
            if (comp.length() > 0) comp.append(',');
            comp.append("minecraft:trim={pattern:\"minecraft:").append(s.modello).append("\",material:\"minecraft:").append(s.materiale).append("\"}");
        }
        String cmd = "minecraft:give " + p.getName() + " minecraft:" + s.oggetto.name().toLowerCase(Locale.ROOT) + (comp.length() > 0 ? "[" + comp + "]" : "") + " 1";
        boolean ok;
        try { ok = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd); } catch (Throwable ex) { ok = false; }
        if (!ok) {
            plugin.economia().depositPlayer(p, t);
            p.sendMessage(P + "§cNon sono riuscito a crearlo. Ti ho ridato i soldi.");
            plugin.getLogger().warning("ShopGUI: comando fallito: " + cmd);
            return;
        }
        plugin.pagaTassa(NegozioPlugin.tassaDentro(t));
        p.sendMessage(P + "§aFatto! Hai pagato §f" + NegozioPlugin.soldi(t) + "§a.");
        ricorda(p.getUniqueId(), s);
        salva();
        apri(p);
    }

    // ===================== UTILI =====================

    private static void riempi(Inventory inv) {
        ItemStack v = bottone("gray_stained_glass_pane", " ", null);
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, v);
    }
    private static void riempiFondo(Inventory inv) {
        ItemStack v = bottone("gray_stained_glass_pane", " ", null);
        for (int i = 45; i < 54; i++) inv.setItem(i, v);
    }
    private static ItemStack bottone(String mat, String nome, List<String> lore) {
        Material m = Material.matchMaterial(mat);
        return bottone(m == null ? Material.matchMaterial("stone") : m, nome, lore);
    }
    private static ItemStack bottone(Material m, String nome, List<String> lore) {
        ItemStack i = ItemStack.of(m);
        ItemMeta meta = i.getItemMeta();
        if (meta != null) {
            if (nome != null) meta.setDisplayName(nome);
            if (lore != null) meta.setLore(lore);
            i.setItemMeta(meta);
        }
        return i;
    }
}
