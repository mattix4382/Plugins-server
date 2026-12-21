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
 * /shopgui: schermata con 45 spazi (vetro nero = vuoto).
 * Spazio vuoto -> scegli categoria -> scegli oggetto -> incantesimi (e trim) -> Conferma: resta salvato in quello spazio.
 * Spazio pieno: click sinistro compra, click destro modifica. Bottone "Togli" per svuotare gli spazi.
 */
final class ShopGui implements Listener {

    static final String P = "§6§lShopGUI §8» §r";
    static final int SPAZI = 45;
    private final NegozioPlugin plugin;
    /** oggetto che stai creando adesso (non ancora confermato) */
    private final Map<UUID, Stato> stati = new HashMap<>();
    /** spazi salvati: giocatore -> (spazio -> oggetto) */
    private final Map<UUID, TreeMap<Integer, String>> salvati = new HashMap<>();
    private final Set<UUID> modifica = new HashSet<>();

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

    private TreeMap<Integer, String> spazi(UUID u) { return salvati.computeIfAbsent(u, k -> new TreeMap<>()); }

    private void carica() {
        try {
            java.io.File f = file();
            if (!f.exists()) return;
            for (String riga : java.nio.file.Files.readAllLines(f.toPath())) {
                String[] p = riga.split("\t");
                if (p.length < 3) continue;
                UUID u; try { u = UUID.fromString(p[0]); } catch (IllegalArgumentException ex) { continue; }
                TreeMap<Integer, String> sp = spazi(u);
                if (p[1].equals("P") && p.length == 4) {
                    try { int n = Integer.parseInt(p[2]); if (n >= 0 && n < SPAZI) sp.put(n, p[3]); } catch (NumberFormatException ignored) { }
                } else if (p[1].equals("S")) { // vecchio formato: metti nel primo spazio libero
                    int n = 0; while (sp.containsKey(n)) n++;
                    if (n < SPAZI && !sp.containsValue(p[2])) sp.put(n, p[2]);
                }
            }
        } catch (Exception ex) { plugin.getLogger().warning("ShopGUI: non riesco a leggere i salvati: " + ex); }
    }

    private void salva() {
        try {
            List<String> righe = new ArrayList<>();
            for (Map.Entry<UUID, TreeMap<Integer, String>> e : salvati.entrySet())
                for (Map.Entry<Integer, String> x : e.getValue().entrySet()) righe.add(e.getKey() + "\tP\t" + x.getKey() + "\t" + x.getValue());
            plugin.getDataFolder().mkdirs();
            java.nio.file.Files.write(file().toPath(), righe);
        } catch (Exception ex) { plugin.getLogger().warning("ShopGUI: non riesco a salvare: " + ex); }
    }

    private List<String> righe(Stato s) {
        List<String> lore = new ArrayList<>();
        for (Map.Entry<String, Integer> e : s.ench.entrySet())
            lore.add("§d" + nomeEnch(e.getKey()) + (maxEnch(e.getKey()) > 1 && e.getValue() < ROMANI.length ? " " + ROMANI[e.getValue()] : ""));
        if (s.modello != null && s.materiale != null) lore.add("§bTrim " + s.modello + " (" + s.materiale + ")");
        lore.add("§6Prezzo: §e" + NegozioPlugin.soldi(totale(s)));
        return lore;
    }

    private ItemStack icona(Stato s, boolean mod) {
        ItemStack it = ItemStack.of(s.oggetto);
        ItemMeta m = it.getItemMeta();
        if (m != null) {
            List<String> lore = righe(s);
            lore.add("");
            if (mod) lore.add("§cClick: togli da questo spazio");
            else { lore.add("§aClick sinistro: §fcompra"); lore.add("§eClick destro: §fmodifica"); }
            m.setLore(lore);
            it.setItemMeta(m);
        }
        return it;
    }

    static final class Stato {
        Material oggetto; final LinkedHashMap<String, Integer> ench = new LinkedHashMap<>();
        String modello, materiale; int pagina; int slot = -1; String cat;
        Stato copia() { Stato c = new Stato(); c.oggetto = oggetto; c.ench.putAll(ench); c.modello = modello; c.materiale = materiale; c.slot = slot; return c; }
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

    /** schermata iniziale: 45 spazi */
    void apri(Player p) {
        memo.clear();
        Menu h = new Menu("main");
        boolean mod = modifica.contains(p.getUniqueId());
        Inventory inv = Bukkit.createInventory(h, 54, mod ? "§c§lShopGUI §8- togli oggetti" : "§6§lShopGUI §8- i tuoi oggetti");
        h.inv = inv;
        ItemStack vuoto = bottone("black_stained_glass_pane", "§8Spazio vuoto", mod ? null : List.of("§aClick: crea un oggetto qui"));
        TreeMap<Integer, String> sp = spazi(p.getUniqueId());
        for (int i = 0; i < SPAZI; i++) {
            Stato x = sp.containsKey(i) ? decodifica(sp.get(i)) : null;
            inv.setItem(i, x != null ? icona(x, mod) : vuoto);
        }
        riempiFondo(inv);
        inv.setItem(45, bottone(mod ? "lime_dye" : "lava_bucket", mod ? "§a§lFine" : "§c§lTogli oggetti",
            List.of(mod ? "§7Torna normale" : "§7Clicca poi un oggetto per toglierlo")));
        if (mod) inv.setItem(47, bottone("tnt", "§4§lTogli tutti", List.of("§7Svuota tutti gli spazi")));
        inv.setItem(49, bottone("book", "§e§lCome funziona", List.of("§71. Clicca un vetro nero", "§72. Scegli l'oggetto", "§73. Scegli gli incantesimi", "§74. Conferma: resta qui per sempre",
            "§7Poi click sinistro per comprarlo", "§8dentro c'è " + NegozioPlugin.TASSA_TXT + " tasse")));
        inv.setItem(53, bottone("arrow", "§7Chiudi", null));
        p.openInventory(inv);
    }

    static final String[][] CATEGORIE = {
        {"armature", "diamond_chestplate", "§b§lArmature"}, {"armi", "diamond_sword", "§c§lArmi"},
        {"attrezzi", "diamond_pickaxe", "§e§lAttrezzi"}, {"altro", "chest", "§a§lAltri oggetti"}};

    void apriCategorie(Player p) {
        Menu h = new Menu("categorie");
        Inventory inv = Bukkit.createInventory(h, 27, "§a§lCosa vuoi creare?");
        h.inv = inv;
        ItemStack v = bottone("black_stained_glass_pane", " ", null);
        for (int i = 0; i < 27; i++) inv.setItem(i, v);
        int[] pos = {10, 12, 14, 16};
        for (int i = 0; i < CATEGORIE.length; i++) inv.setItem(pos[i], bottone(CATEGORIE[i][1], CATEGORIE[i][2], List.of("§aClick: apri")));
        inv.setItem(22, bottone("oak_door", "§c« Indietro", null));
        p.openInventory(inv);
    }

    private static String categoria(Material m) {
        String n = m.name().toLowerCase(Locale.ROOT);
        if (armatura(m) || n.equals("turtle_helmet") || n.equals("elytra") || n.equals("shield")) return "armature";
        if (n.endsWith("_sword") || n.endsWith("_spear") || n.equals("bow") || n.equals("crossbow") || n.equals("trident") || n.equals("mace")) return "armi";
        if (n.endsWith("_axe") || n.endsWith("_pickaxe") || n.endsWith("_shovel") || n.endsWith("_hoe") || n.equals("fishing_rod") || n.equals("shears") || n.equals("flint_and_steel")) return "attrezzi";
        return "altro";
    }

    private List<Material> candidati(String cat) {
        LinkedHashSet<Material> out = new LinkedHashSet<>();
        for (String mt : MAT_ARMA) for (String pz : PEZZI) agg(out, mt + "_" + pz);
        for (String mt : MAT_ATTR) for (String a : ATTREZZI) agg(out, mt + "_" + a);
        for (String a : ALTRI) agg(out, a);
        for (Material m : plugin.materialiNegozio()) out.add(m);
        List<Material> l = new ArrayList<>();
        for (Material m : out) if (categoria(m).equals(cat) && prezzoOggetto(m) > 0) l.add(m);
        return l;
    }
    private static void agg(Set<Material> s, String n) { Material m = Material.matchMaterial(n); if (m != null) s.add(m); }

    void apriScelta(Player p, int pagina) {
        Stato s = stati.get(p.getUniqueId());
        if (s == null || s.cat == null) { apri(p); return; }
        List<Material> l = candidati(s.cat);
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

    /** pagina incantesimi con anteprima e Conferma */
    void apriEnch(Player p) {
        Stato s = stati.get(p.getUniqueId());
        if (s == null || s.oggetto == null) { apri(p); return; }
        memo.clear();
        List<String> l = incantesimi(s.oggetto);
        Menu h = new Menu("ench");
        Inventory inv = Bukkit.createInventory(h, 54, "§d§lIncantesimi §8- poi Conferma");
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
        if (l.isEmpty()) inv.setItem(22, bottone("gray_dye", "§7Questo oggetto non si incanta", List.of("§7Premi Conferma")));
        riempiFondo(inv);
        inv.setItem(45, bottone("chest", "§e« Cambia oggetto", null));
        if (armatura(s.oggetto)) inv.setItem(47, bottone("smithing_table", "§b§lTrim", List.of(s.modello != null && s.materiale != null ? "§7Ora: " + s.modello + " (" + s.materiale + ")" : "§7Nessuno",
            "§7Modello: " + NegozioPlugin.soldi(PREZZO_MODELLO) + " + materiale")));
        ItemStack ant = ItemStack.of(s.oggetto);
        ItemMeta am = ant.getItemMeta();
        if (am != null) { am.setLore(righe(s)); ant.setItemMeta(am); }
        inv.setItem(49, ant);
        inv.setItem(51, bottone("lime_concrete", "§a§lConferma", List.of("§7Salva nello spazio", "§6Prezzo: §e" + NegozioPlugin.soldi(totale(s)))));
        inv.setItem(53, bottone("barrier", "§c§lAnnulla", List.of("§7Non salva niente")));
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
        UUID u = p.getUniqueId();
        Stato s = stati.get(u);
        switch (h.tipo) {
            case "main" -> {
                boolean mod = modifica.contains(u);
                TreeMap<Integer, String> sp = spazi(u);
                if (raw < SPAZI) {
                    String c = sp.get(raw);
                    Stato x = c == null ? null : decodifica(c);
                    if (mod) { if (c != null) { sp.remove(raw); salva(); p.sendMessage(P + "§7Oggetto tolto."); apri(p); } return; }
                    if (x == null) { Stato n = new Stato(); n.slot = raw; stati.put(u, n); apriCategorie(p); return; }
                    if (e.isRightClick()) { x.slot = raw; stati.put(u, x); apriEnch(p); }
                    else compra(p, x);
                    return;
                }
                if (raw == 45) { if (mod) modifica.remove(u); else modifica.add(u); apri(p); }
                else if (raw == 47 && mod) { sp.clear(); modifica.remove(u); salva(); p.sendMessage(P + "§7Tolti tutti gli oggetti."); apri(p); }
                else if (raw == 53) p.closeInventory();
            }
            case "categorie" -> {
                if (s == null) { apri(p); return; }
                int[] pos = {10, 12, 14, 16};
                for (int i = 0; i < pos.length; i++) if (raw == pos[i]) { s.cat = CATEGORIE[i][0]; apriScelta(p, 0); return; }
                if (raw == 22) apri(p);
            }
            case "scegli" -> {
                if (s == null) { apri(p); return; }
                if (raw < 45 && raw < h.chiavi.size()) {
                    Material m = Material.matchMaterial(h.chiavi.get(raw));
                    if (m != s.oggetto) { s.oggetto = m; s.ench.clear(); s.modello = null; s.materiale = null; }
                    apriEnch(p);
                } else if (raw == 45) apriScelta(p, s.pagina - 1);
                else if (raw == 53) apriScelta(p, s.pagina + 1);
                else if (raw == 49) apriCategorie(p);
            }
            case "ench" -> {
                if (s == null || s.oggetto == null) { apri(p); return; }
                if (raw < 45 && raw < h.chiavi.size()) {
                    String id = h.chiavi.get(raw);
                    int lv = s.ench.getOrDefault(id, 0), max = maxEnch(id);
                    if (e.isRightClick()) lv = Math.max(0, lv - 1);
                    else { if (conflitto(s, id) != null) { p.sendMessage(P + "§cNon va insieme a " + nomeEnch(conflitto(s, id)) + "."); return; } lv = Math.min(max, lv + 1); }
                    if (lv == 0) s.ench.remove(id); else s.ench.put(id, lv);
                    apriEnch(p);
                } else if (raw == 45) apriCategorie(p);
                else if (raw == 47 && armatura(s.oggetto)) apriModelli(p);
                else if (raw == 51) {
                    if (s.modello != null && s.materiale == null) { s.modello = null; }
                    if (totale(s) <= 0) { p.sendMessage(P + "§cQuesto oggetto non si può comprare."); return; }
                    if (s.slot < 0 || s.slot >= SPAZI) { TreeMap<Integer, String> sp = spazi(u); int n = 0; while (sp.containsKey(n)) n++; s.slot = n; }
                    if (s.slot >= SPAZI) { p.sendMessage(P + "§cHai tutti gli spazi pieni."); return; }
                    spazi(u).put(s.slot, codifica(s));
                    stati.remove(u);
                    salva();
                    p.sendMessage(P + "§aSalvato! Click sinistro per comprarlo.");
                    apri(p);
                } else if (raw == 53) { stati.remove(u); apri(p); }
            }
            case "modello" -> {
                if (s == null) { apri(p); return; }
                if (raw < 45 && raw < h.chiavi.size()) { s.modello = h.chiavi.get(raw); apriMateriali(p); }
                else if (raw == 45) { s.modello = null; s.materiale = null; apriEnch(p); }
                else if (raw == 49) apriEnch(p);
            }
            case "materiale" -> {
                if (s == null) { apri(p); return; }
                if (raw < 45 && raw < h.chiavi.size()) { s.materiale = h.chiavi.get(raw); apriEnch(p); }
                else if (raw == 49) apriModelli(p);
            }
            default -> { }
        }
    }

    private void compra(Player p, Stato s) {
        memo.clear();
        double t = totale(s);
        if (t <= 0) { p.sendMessage(P + "§cQuesto oggetto ora non si può comprare."); return; }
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
        p.sendMessage(P + "§aComprato! Hai pagato §f" + NegozioPlugin.soldi(t) + "§a.");
    }

    // ===================== UTILI =====================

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
