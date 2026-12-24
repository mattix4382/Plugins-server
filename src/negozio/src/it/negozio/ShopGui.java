package it.negozio;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

/**
 * /shopgui: 45 spazi (vetro nero = vuoto). Spazio vuoto -> categoria (o Cerca) -> oggetto -> incantesimi/quantita -> Conferma.
 * Spazio pieno: click sinistro compra, click destro modifica.
 * /kit: kit fatti da te dentro una shulker (27 spazi), prezzo calcolato dallo shop, lo compri e ricevi la shulker piena.
 */
final class ShopGui implements Listener {

    static final String P = "§6Shop §8» §7";
    static final String K = "§6Kit §8» §7";
    static final int SPAZI = 45, MAX_KIT = 18;
    private final NegozioPlugin plugin;
    /** oggetto che stai creando adesso */
    private final Map<UUID, Stato> stati = new HashMap<>();
    /** shopgui salvati: giocatore -> (spazio -> oggetto) */
    private final Map<UUID, TreeMap<Integer, String>> salvati = new HashMap<>();
    private final Set<UUID> modifica = new HashSet<>();
    /** kit salvati: giocatore -> (numero -> kit) */
    private final Map<UUID, TreeMap<Integer, Kit>> kits = new HashMap<>();
    /** kit che stai modificando */
    private final Map<UUID, Kit> bozze = new HashMap<>();
    /** cosa aspetto in chat: "cerca" o "nome" */
    private final Map<UUID, String> attesa = new HashMap<>();

    ShopGui(NegozioPlugin plugin) { this.plugin = plugin; carica(); caricaKit(); }

    static final class Kit {
        int idx; String nome = "Kit"; final String[] slot = new String[27];
        Kit copia() { Kit k = new Kit(); k.idx = idx; k.nome = nome; System.arraycopy(slot, 0, k.slot, 0, 27); return k; }
    }

    // ===================== SALVATAGGIO =====================

    private java.io.File file() { return new java.io.File(plugin.getDataFolder(), "shopgui-salvati.txt"); }
    private java.io.File fileKit() { return new java.io.File(plugin.getDataFolder(), "kit-salvati.txt"); }

    static String codifica(Stato s) {
        StringBuilder b = new StringBuilder(s.oggetto.name()).append('|');
        boolean primo = true;
        for (Map.Entry<String, Integer> e : s.ench.entrySet()) { if (!primo) b.append(','); b.append(e.getKey()).append(':').append(e.getValue()); primo = false; }
        b.append('|').append(s.modello == null ? "" : s.modello).append('|').append(s.materiale == null ? "" : s.materiale).append('|').append(s.qta);
        return b.toString();
    }

    static Stato decodifica(String t) {
        if (t == null || t.isEmpty()) return null;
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
        if (p.length >= 5) try { s.qta = Math.max(1, Integer.parseInt(p[4])); } catch (NumberFormatException ignored) { }
        return s;
    }

    private TreeMap<Integer, String> spazi(UUID u) { return salvati.computeIfAbsent(u, k -> new TreeMap<>()); }
    private TreeMap<Integer, Kit> kitDi(UUID u) { return kits.computeIfAbsent(u, k -> new TreeMap<>()); }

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
                } else if (p[1].equals("S")) {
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
            NegozioPlugin.scrivi(file(), String.join("\n", righe) + "\n");
        } catch (Exception ex) { plugin.getLogger().warning("ShopGUI: non riesco a salvare: " + ex); }
    }

    private void caricaKit() {
        try {
            java.io.File f = fileKit();
            if (!f.exists()) return;
            for (String riga : java.nio.file.Files.readAllLines(f.toPath())) {
                String[] p = riga.split("\t", -1);
                if (p.length != 4) continue;
                UUID u; try { u = UUID.fromString(p[0]); } catch (IllegalArgumentException ex) { continue; }
                Kit k = new Kit();
                try { k.idx = Integer.parseInt(p[1]); } catch (NumberFormatException ex) { continue; }
                k.nome = p[2];
                String[] sl = p[3].split(";", -1);
                for (int i = 0; i < Math.min(27, sl.length); i++) k.slot[i] = sl[i].isEmpty() ? null : sl[i];
                kitDi(u).put(k.idx, k);
            }
        } catch (Exception ex) { plugin.getLogger().warning("Kit: non riesco a leggere: " + ex); }
    }

    private void salvaKit() {
        try {
            List<String> righe = new ArrayList<>();
            for (Map.Entry<UUID, TreeMap<Integer, Kit>> e : kits.entrySet())
                for (Kit k : e.getValue().values()) {
                    StringBuilder b = new StringBuilder();
                    for (int i = 0; i < 27; i++) { if (i > 0) b.append(';'); if (k.slot[i] != null) b.append(k.slot[i]); }
                    righe.add(e.getKey() + "\t" + k.idx + "\t" + k.nome + "\t" + b);
                }
            plugin.getDataFolder().mkdirs();
            NegozioPlugin.scrivi(fileKit(), String.join("\n", righe) + "\n");
        } catch (Exception ex) { plugin.getLogger().warning("Kit: non riesco a salvare: " + ex); }
    }

    private List<String> righe(Stato s) {
        List<String> lore = new ArrayList<>();
        if (s.qta > 1) lore.add("§7Quantità: §f" + s.qta);
        for (Map.Entry<String, Integer> e : s.ench.entrySet())
            lore.add("§7" + nomeEnch(e.getKey()) + (maxEnch(e.getKey()) > 1 && e.getValue() < ROMANI.length ? " " + ROMANI[e.getValue()] : ""));
        if (s.modello != null && s.materiale != null) lore.add("§7Trim " + s.modello + " (" + s.materiale + ")");
        lore.add("§a" + NegozioPlugin.soldi(totale(s)));
        return lore;
    }

    private ItemStack icona(Stato s, List<String> extra) {
        ItemStack it = ItemStack.of(s.oggetto);
        try { it.setAmount(Math.max(1, Math.min(s.qta, s.oggetto.getMaxStackSize()))); } catch (Throwable ignored) { }
        ItemMeta m = it.getItemMeta();
        if (m != null) {
            if (!s.ench.isEmpty()) NegozioPlugin.luccica(m);
            List<String> lore = righe(s);
            lore.add("");
            lore.addAll(extra);
            m.setLore(lore);
            it.setItemMeta(m);
        }
        return it;
    }

    static final class Stato {
        Material oggetto; final LinkedHashMap<String, Integer> ench = new LinkedHashMap<>();
        String modello, materiale; int pagina; int slot = -1; String cat; int qta = 1;
        /** se non null: l'oggetto va dentro questo spazio del kit in modifica */
        boolean perKit;
    }

    static final class Menu implements InventoryHolder {
        final String tipo; Inventory inv; final List<String> chiavi = new ArrayList<>();
        Menu(String tipo) { this.tipo = tipo; }
        public Inventory getInventory() { return inv; }
    }

    // ===================== DATI =====================

    static final String[] PEZZI = {"helmet", "chestplate", "leggings", "boots"};
    static final String[] MAT_ARMA = {"leather", "iron", "golden", "diamond", "netherite"};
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
        if (v <= 0) { double s = plugin.valoreVecchio(m); if (s > 0) v = s * 4; }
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

    static boolean stackabile(Material m) { try { return m.getMaxStackSize() > 1; } catch (Throwable t) { return false; } }

    /** prezzo di 1 pezzo. Gli oggetti prefatti (con incantesimi o trim) costano molto di piu */
    double prezzoUno(Stato s) {
        if (s.oggetto == null) return -1;
        double t = prezzoOggetto(s.oggetto);
        if (t <= 0) return -1;
        for (Map.Entry<String, Integer> e : s.ench.entrySet()) t += Math.max(0, plugin.prezzoLibro(e.getKey(), e.getValue()));
        boolean trim = s.modello != null && s.materiale != null;
        if (trim) t += PREZZO_MODELLO + Math.max(0, prezzoTrimMat(s.materiale));
        int n = s.ench.size() + (trim ? 1 : 0);
        if (n > 0) {
            // prefatto: un po' piu caro, prezzi tipo DonutSMP (netherite maxato ~7m)
            double base = t;
            t *= 1 + 5 * Math.min(1.0, n / 5.0);
            String nm = s.oggetto.name().toLowerCase(Locale.ROOT);
            double cap = nm.startsWith("netherite_") || nm.equals("mace") || nm.equals("elytra") ? 7_000_000 : nm.startsWith("diamond_") || nm.equals("trident") ? 3_500_000 : 1_500_000;
            // il tetto era fatto con il lingotto a 500k: sale insieme alla netherite
            if (nm.startsWith("netherite_")) cap += Math.max(0, prezzoOggetto(Material.matchMaterial("netherite_ingot")) - 500_000);
            t = Math.max(base, Math.min(t, cap));
        }
        return Math.round(t);
    }

    double totale(Stato s) {
        double u = prezzoUno(s);
        return u <= 0 ? -1 : u * Math.max(1, s.qta);
    }

    // ===================== MENU SHOPGUI =====================

    void apri(Player p) {
        memo.clear();
        Menu h = new Menu("main");
        boolean mod = modifica.contains(p.getUniqueId());
        Inventory inv = Bukkit.createInventory(h, 54, mod ? "§c§lTOGLI OGGETTI" : "§8§lOGGETTI INCANTATI");
        h.inv = inv;
        ItemStack vuoto = bottone("gray_stained_glass_pane", mod ? " " : "§a§l+ §aAggiungi", null);
        TreeMap<Integer, String> sp = spazi(p.getUniqueId());
        for (int i = 0; i < SPAZI; i++) {
            Stato x = sp.containsKey(i) ? decodifica(sp.get(i)) : null;
            inv.setItem(i, x != null ? icona(x, List.of(mod ? "§cClick: togli" : "§8Sinistro compra · Destro modifica")) : vuoto);
        }
        riempiFondo(inv);
        inv.setItem(45, bottone(mod ? "lime_dye" : "barrier", mod ? "§aFatto" : "§cTogli oggetti", null));
        if (mod) inv.setItem(46, bottone("tnt", "§cTogli tutti", null));
        inv.setItem(49, bottone("oak_door", "§7« Shop", null));
        inv.setItem(53, bottone("shulker_box", "§6Kit", null));
        p.openInventory(inv);
    }

    static final String[][] CATEGORIE = {
        {"armature", "diamond_chestplate", "§b§lArmature"}, {"armi", "diamond_sword", "§c§lArmi"},
        {"attrezzi", "diamond_pickaxe", "§e§lAttrezzi"}, {"altro", "totem_of_undying", "§6§lAltro"}};
    static final int[] POS_CAT = {10, 12, 14, 16};

    void apriCategorie(Player p) {
        Stato s = stati.get(p.getUniqueId());
        Menu h = new Menu("categorie");
        Inventory inv = Bukkit.createInventory(h, 27, s != null && s.perKit ? "§8Aggiungi al kit" : "§8Scegli");
        h.inv = inv;
        ItemStack v = bottone("black_stained_glass_pane", " ", null);
        for (int i = 0; i < 27; i++) inv.setItem(i, v);
        for (int i = 0; i < CATEGORIE.length; i++) inv.setItem(POS_CAT[i], bottone(CATEGORIE[i][1], CATEGORIE[i][2], null));
        inv.setItem(4, bottone("spyglass", "§fCerca", List.of("§8Scrivi il nome in chat")));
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

    private List<Material> tutti() {
        LinkedHashSet<Material> out = new LinkedHashSet<>();
        for (String mt : MAT_ARMA) for (String pz : PEZZI) agg(out, mt + "_" + pz);
        for (String mt : MAT_ATTR) for (String a : ATTREZZI) agg(out, mt + "_" + a);
        for (String a : ALTRI) agg(out, a);
        for (Material m : plugin.materialiNegozio()) if (!m.name().startsWith("CHAINMAIL_")) out.add(m); // niente armatura di maglia
        List<Material> l = new ArrayList<>();
        for (Material m : out) if (prezzoOggetto(m) > 0) l.add(m);
        return l;
    }

    private List<Material> candidati(String cat) {
        List<Material> l = new ArrayList<>();
        if (cat.startsWith("cerca:")) {
            String q = cat.substring(6).toLowerCase(Locale.ROOT).trim().replace(' ', '_');
            String q2 = traduci(q);
            for (Material m : tutti()) { String n = m.name().toLowerCase(Locale.ROOT); if (n.contains(q) || (q2 != null && n.contains(q2))) l.add(m); }
            return l;
        }
        for (Material m : tutti()) if (categoria(m).equals(cat)) l.add(m);
        return l;
    }
    private static void agg(Set<Material> s, String n) { Material m = Material.matchMaterial(n); if (m != null) s.add(m); }

    /** qualche parola italiana -> inglese per la ricerca */
    private static String traduci(String q) {
        String[][] t = {{"spada", "sword"}, {"piccone", "pickaxe"}, {"ascia", "axe"}, {"pala", "shovel"}, {"zappa", "hoe"}, {"elmo", "helmet"},
            {"corazza", "chestplate"}, {"pettorale", "chestplate"}, {"gambali", "leggings"}, {"pantaloni", "leggings"}, {"stivali", "boots"},
            {"arco", "bow"}, {"balestra", "crossbow"}, {"tridente", "trident"}, {"mazza", "mace"}, {"scudo", "shield"}, {"mela", "apple"},
            {"oro", "gold"}, {"diamante", "diamond"}, {"ferro", "iron"}, {"perla", "pearl"}, {"freccia", "arrow"}, {"cibo", "cooked"},
            {"carota", "carrot"}, {"pane", "bread"}, {"bistecca", "beef"}, {"ossidiana", "obsidian"}, {"cristallo", "crystal"},
            {"ancora", "anchor"}, {"ragnatela", "cobweb"}, {"razzo", "firework"}, {"pozione", "potion"}, {"esperienza", "experience"},
            {"bacchetta", "rod"}, {"carica", "charge"}, {"vento", "wind"}, {"blaze", "blaze"}, {"legno", "log"}, {"pietra", "stone"}};
        for (String[] x : t) if (q.contains(x[0])) return x[1];
        return null;
    }

    void apriScelta(Player p, int pagina) {
        Stato s = stati.get(p.getUniqueId());
        if (s == null || s.cat == null) { apri(p); return; }
        List<Material> l = candidati(s.cat);
        int pagine = Math.max(1, (l.size() + 44) / 45);
        pagina = Math.max(0, Math.min(pagina, pagine - 1));
        s.pagina = pagina;
        Menu h = new Menu("scegli");
        String tit = s.cat.startsWith("cerca:") ? "§8Cerca: " + s.cat.substring(6) : "§8Scegli";
        Inventory inv = Bukkit.createInventory(h, 54, tit + (pagine > 1 ? " (" + (pagina + 1) + "/" + pagine + ")" : ""));
        h.inv = inv;
        for (int i = 0; i < 45 && pagina * 45 + i < l.size(); i++) {
            Material m = l.get(pagina * 45 + i);
            h.chiavi.add(m.name());
            inv.setItem(i, bottone(m, null, List.of("§a" + NegozioPlugin.soldi(prezzoOggetto(m)) + (stackabile(m) ? " §8l'uno" : ""))));
        }
        if (l.isEmpty()) inv.setItem(22, bottone("barrier", "§cNiente trovato", null));
        riempiFondo(inv);
        if (pagina > 0) inv.setItem(45, bottone("arrow", "§7«", null));
        if (pagina < pagine - 1) inv.setItem(53, bottone("arrow", "§7»", null));
        inv.setItem(47, bottone("spyglass", "§fCerca", null));
        inv.setItem(49, bottone("oak_door", "§c« Indietro", null));
        p.openInventory(inv);
    }

    static final int[] QTA_SLOT = {37, 38, 39, 41, 42, 43};
    static final int[] QTA_VAL = {-64, -10, -1, 1, 10, 64};

    int maxQta(Stato s) {
        if (!stackabile(s.oggetto)) return 1;
        return s.perKit ? s.oggetto.getMaxStackSize() : s.oggetto.getMaxStackSize() * 9;
    }

    /** pagina incantesimi/quantita con anteprima e Conferma */
    void apriEnch(Player p) {
        Stato s = stati.get(p.getUniqueId());
        if (s == null || s.oggetto == null) { apri(p); return; }
        memo.clear();
        s.qta = Math.max(1, Math.min(s.qta, maxQta(s)));
        List<String> l = incantesimi(s.oggetto);
        Menu h = new Menu("ench");
        Inventory inv = Bukkit.createInventory(h, 54, "§8" + Ordini.nome(s.oggetto));
        h.inv = inv;
        int i = 0;
        for (String id : l) {
            if (i >= 36) break;
            int lv = s.ench.getOrDefault(id, 0), max = maxEnch(id);
            String c = conflitto(s, id);
            List<String> lore = new ArrayList<>();
            if (c != null && lv == 0) lore.add("§cNo con " + nomeEnch(c));
            else lore.add("§8Sinistro + · Destro -");
            h.chiavi.add(id);
            inv.setItem(i++, bottone(lv > 0 ? "enchanted_book" : (c != null ? "red_stained_glass_pane" : "book"), (lv > 0 ? "§a" : "§7") + nomeEnch(id) + (lv > 0 && max > 1 ? " " + ROMANI[lv] : ""), lore));
        }
        if (stackabile(s.oggetto)) {
            ItemStack v = bottone("gray_stained_glass_pane", " ", null);
            for (int k = 36; k < 45; k++) inv.setItem(k, v);
            for (int k = 0; k < QTA_SLOT.length; k++)
                inv.setItem(QTA_SLOT[k], bottone(QTA_VAL[k] < 0 ? "red_stained_glass_pane" : "lime_stained_glass_pane", (QTA_VAL[k] < 0 ? "§c" : "§a+") + QTA_VAL[k], null));
            ItemStack q = ItemStack.of(s.oggetto);
            try { q.setAmount(Math.max(1, Math.min(s.qta, s.oggetto.getMaxStackSize()))); } catch (Throwable ignored) { }
            ItemMeta qm = q.getItemMeta();
            if (qm != null) { qm.setDisplayName("§fx" + s.qta); qm.setLore(null); q.setItemMeta(qm); }
            inv.setItem(40, q);
        } 
        riempiFondo(inv);
        inv.setItem(45, bottone("oak_door", "§c« Indietro", null));
        if (armatura(s.oggetto)) inv.setItem(47, bottone("smithing_table", "§fTrim", List.of(s.modello != null && s.materiale != null ? "§7" + s.modello + " · " + s.materiale : "§8nessuno")));
        ItemStack ant = ItemStack.of(s.oggetto);
        ItemMeta am = ant.getItemMeta();
        if (am != null) { am.setLore(righe(s)); if (!s.ench.isEmpty()) NegozioPlugin.luccica(am); ant.setItemMeta(am); }
        inv.setItem(49, ant);
        inv.setItem(53, bottone("lime_concrete", s.perKit ? "§aMetti nel kit" : "§aSalva", List.of("§a" + NegozioPlugin.soldi(totale(s)))));
        p.openInventory(inv);
    }

    void apriModelli(Player p) {
        Stato s = stati.get(p.getUniqueId());
        if (s == null || s.oggetto == null || !armatura(s.oggetto)) { apri(p); return; }
        Menu h = new Menu("modello");
        Inventory inv = Bukkit.createInventory(h, 54, "§8Trim");
        h.inv = inv;
        int i = 0;
        for (String m : MODELLI) {
            Material icona = Material.matchMaterial(m + "_armor_trim_smithing_template");
            if (icona == null) continue;
            h.chiavi.add(m);
            inv.setItem(i++, bottone(icona, (m.equals(s.modello) ? "§a" : "§f") + m, List.of("§a" + NegozioPlugin.soldi(PREZZO_MODELLO))));
        }
        riempiFondo(inv);
        inv.setItem(45, bottone("barrier", "§cNiente trim", null));
        inv.setItem(49, bottone("oak_door", "§c« Indietro", null));
        p.openInventory(inv);
    }

    void apriMateriali(Player p) {
        Stato s = stati.get(p.getUniqueId());
        if (s == null || s.modello == null) { apri(p); return; }
        Menu h = new Menu("materiale");
        Inventory inv = Bukkit.createInventory(h, 54, "§8Materiale trim");
        h.inv = inv;
        int i = 0;
        for (String[] t : MAT_TRIM) {
            Material icona = Material.matchMaterial(t[1]);
            double pr = prezzoTrimMat(t[0]);
            if (icona == null || pr <= 0) continue;
            h.chiavi.add(t[0]);
            inv.setItem(i++, bottone(icona, (t[0].equals(s.materiale) ? "§a" : "§f") + t[0], List.of("§a" + NegozioPlugin.soldi(pr))));
        }
        riempiFondo(inv);
        inv.setItem(49, bottone("oak_door", "§c« Indietro", null));
        p.openInventory(inv);
    }

    // ===================== MENU KIT =====================

    static final int[] POS_KIT = {9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26};
    static final String[] COLORI = {"black", "red", "orange", "yellow", "lime", "green", "cyan", "light_blue", "blue", "purple", "brown", "gray", "light_gray", "white"};
    static String colore(int i) { return COLORI[Math.floorMod(i, COLORI.length)]; }

    double prezzoKit(Kit k) {
        double t = 0;
        for (String c : k.slot) { Stato x = decodifica(c); if (x == null) continue; double v = totale(x); if (v <= 0) return -1; t += v; }
        double sh = prezzoOggetto(Material.matchMaterial("shulker_box"));
        return t + Math.max(0, sh);
    }

    void apriKits(Player p) {
        memo.clear();
        Menu h = new Menu("kits");
        Inventory inv = Bukkit.createInventory(h, 45, "§8§lI TUOI KIT");
        h.inv = inv;
        ItemStack v = bottone("black_stained_glass_pane", " ", null);
        for (int i = 0; i < 45; i++) inv.setItem(i, v);
        TreeMap<Integer, Kit> km = kitDi(p.getUniqueId());
        for (int i = 0; i < MAX_KIT; i++) {
            Kit k = km.get(i);
            if (k == null) { inv.setItem(POS_KIT[i], bottone("gray_stained_glass_pane", "§a§l+ §aNuovo kit", null)); continue; }
            int n = 0; for (String c : k.slot) if (c != null) n++;
            inv.setItem(POS_KIT[i], bottone(colore(i) + "_shulker_box", "§6§l" + k.nome,
                List.of("§a" + NegozioPlugin.soldi(prezzoKit(k)) + " §8· " + n + " oggetti", "§8Sinistro compra · Destro modifica")));
        }
        inv.setItem(40, bottone("oak_door", "§c« Shop", null));
        p.openInventory(inv);
    }

    void apriKitEdit(Player p) {
        Kit k = bozze.get(p.getUniqueId());
        if (k == null) { apriKits(p); return; }
        memo.clear();
        Menu h = new Menu("kitedit");
        Inventory inv = Bukkit.createInventory(h, 45, "§8§lKIT §8» " + k.nome);
        h.inv = inv;
        ItemStack vuoto = bottone("gray_stained_glass_pane", "§a§l+ §aAggiungi", null);
        for (int i = 0; i < 27; i++) {
            Stato x = decodifica(k.slot[i]);
            inv.setItem(i, x != null ? icona(x, List.of("§cClick: togli")) : vuoto);
        }
        ItemStack v = bottone("black_stained_glass_pane", " ", null);
        for (int i = 27; i < 45; i++) inv.setItem(i, v);
        boolean esiste = kitDi(p.getUniqueId()).containsKey(k.idx);
        inv.setItem(36, bottone("oak_door", "§c« Indietro", null));
        inv.setItem(38, bottone("name_tag", "§fNome", List.of("§7" + k.nome)));
        inv.setItem(40, bottone("gold_ingot", "§a" + NegozioPlugin.soldi(prezzoKit(k)), List.of("§8Click su un tuo oggetto: lo copia qui")));
        if (esiste) inv.setItem(42, bottone("lava_bucket", "§cElimina kit", null));
        inv.setItem(44, bottone("lime_concrete", "§aSalva", null));
        p.openInventory(inv);
    }

    private void compraKit(Player p, Kit k) {
        double t = prezzoKit(k);
        int n = 0; for (String c : k.slot) if (c != null) n++;
        if (n == 0) { p.sendMessage(K + "§cIl kit è vuoto."); return; }
        if (t <= 0) { p.sendMessage(K + "§cC'è un oggetto che ora non si può comprare."); return; }
        if (p.getInventory().firstEmpty() == -1) { p.sendMessage(K + "§cHai l'inventario pieno."); return; }
        if (!plugin.economia().has(p, t)) { p.sendMessage(K + "§cNon hai abbastanza soldi: servono §f" + NegozioPlugin.soldi(t) + "§c."); return; }
        if (!plugin.economia().withdrawPlayer(p, t).transactionSuccess()) { p.sendMessage(K + "§cPagamento non riuscito."); return; }
        StringBuilder cont = new StringBuilder();
        for (int i = 0; i < 27; i++) {
            Stato x = decodifica(k.slot[i]); if (x == null) continue;
            if (cont.length() > 0) cont.append(',');
            cont.append("{slot:").append(i).append(",item:{id:\"minecraft:").append(x.oggetto.name().toLowerCase(Locale.ROOT)).append("\",count:").append(Math.max(1, x.qta));
            String comp = componenti(x, ":");
            if (!comp.isEmpty()) cont.append(",components:{").append(comp).append('}');
            cont.append("}}");
        }
        String nome = k.nome.replace("\\", "").replace("\"", "");
        String cmd = "minecraft:give " + p.getName() + " minecraft:" + colore(k.idx) + "_shulker_box[minecraft:custom_name={text:\"" + nome + "\",color:\"gold\",italic:false},minecraft:container=[" + cont + "]] 1";
        boolean ok;
        try { ok = NegozioPlugin.consegna(p, cmd); } catch (Throwable ex) { ok = false; }
        if (!ok) {
            plugin.economia().depositPlayer(p, t);
            p.sendMessage(K + "§cNon sono riuscito a crearlo. Ti ho ridato i soldi.");
            plugin.getLogger().warning("Kit: comando fallito: " + cmd);
            return;
        }
        plugin.pagaTassa(NegozioPlugin.tassaDentro(t));
        p.sendMessage(K + "§aKit comprato! Hai pagato §f" + NegozioPlugin.soldi(t) + "§a.");
    }

    // ===================== CHAT (cerca / nome) =====================

    private void chiediChat(Player p, String cosa) {
        attesa.put(p.getUniqueId(), cosa);
        p.closeInventory();
        p.sendMessage((cosa.equals("nome") ? K + "Scrivi il nome del kit" : P + "Scrivi cosa cerchi") + " §8(annulla per uscire)");
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer();
        String cosa = attesa.remove(p.getUniqueId());
        if (cosa == null) return;
        e.setCancelled(true);
        String msg = e.getMessage().trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            boolean annulla = msg.equalsIgnoreCase("annulla");
            if (cosa.equals("nome")) {
                Kit k = bozze.get(p.getUniqueId());
                if (k != null && !annulla) {
                    String n = msg.replaceAll("[^\\p{L}\\p{N} _\\-!]", "");
                    if (n.length() > 24) n = n.substring(0, 24);
                    if (!n.isBlank()) k.nome = n.trim();
                }
                apriKitEdit(p);
                return;
            }
            Stato s = stati.get(p.getUniqueId());
            if (s == null) { s = new Stato(); stati.put(p.getUniqueId(), s); }
            if (annulla || msg.isEmpty()) { apriCategorie(p); return; }
            s.cat = "cerca:" + msg.toLowerCase(Locale.ROOT);
            apriScelta(p, 0);
        });
    }

    @EventHandler
    public void onComando(PlayerCommandPreprocessEvent e) {
        String m = e.getMessage().toLowerCase(Locale.ROOT).trim();
        if (m.equals("/kit") || m.equals("/kits") || m.startsWith("/kit ")) { e.setCancelled(true); apriKits(e.getPlayer()); }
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
        if (raw >= e.getInventory().getSize() && "kitedit".equals(h.tipo)) { copiaNelKit(p, e.getCurrentItem()); return; }
        if (raw < 0 || raw >= e.getInventory().getSize()) return;
        UUID u = p.getUniqueId();
        Stato s = stati.get(u);
        switch (h.tipo) {
            case "main" -> {
                boolean mod = modifica.contains(u);
                TreeMap<Integer, String> sp = spazi(u);
                if (raw < SPAZI) {
                    String c = sp.get(raw);
                    Stato x = decodifica(c);
                    if (mod) { if (c != null) { sp.remove(raw); salva(); p.sendMessage(P + "§7Oggetto tolto."); apri(p); } return; }
                    if (x == null) { Stato n = new Stato(); n.slot = raw; stati.put(u, n); apriCategorie(p); return; }
                    if (e.isRightClick()) { x.slot = raw; stati.put(u, x); apriEnch(p); }
                    else compra(p, x);
                    return;
                }
                if (raw == 45) { if (mod) modifica.remove(u); else modifica.add(u); apri(p); }
                else if (raw == 46 && mod) { sp.clear(); modifica.remove(u); salva(); apri(p); }
                else if (raw == 49) plugin.apriShop(p);
                else if (raw == 53) apriKits(p);
            }
            case "categorie" -> {
                if (s == null) { apri(p); return; }
                for (int i = 0; i < POS_CAT.length; i++) if (raw == POS_CAT[i]) { s.cat = CATEGORIE[i][0]; apriScelta(p, 0); return; }
                if (raw == 4) chiediChat(p, "cerca");
                else if (raw == 22) indietro(p, s);
            }
            case "scegli" -> {
                if (s == null) { apri(p); return; }
                if (raw < 45 && raw < h.chiavi.size()) {
                    Material m = Material.matchMaterial(h.chiavi.get(raw));
                    if (m != s.oggetto) { s.oggetto = m; s.ench.clear(); s.modello = null; s.materiale = null; s.qta = 1; }
                    apriEnch(p);
                } else if (raw == 45) apriScelta(p, s.pagina - 1);
                else if (raw == 53) apriScelta(p, s.pagina + 1);
                else if (raw == 47) chiediChat(p, "cerca");
                else if (raw == 49) apriCategorie(p);
            }
            case "ench" -> {
                if (s == null || s.oggetto == null) { apri(p); return; }
                if (raw < 36 && raw < h.chiavi.size()) {
                    String id = h.chiavi.get(raw);
                    int lv = s.ench.getOrDefault(id, 0), max = maxEnch(id);
                    if (e.isRightClick()) lv = Math.max(0, lv - 1);
                    else { if (conflitto(s, id) != null) { p.sendMessage(P + "§cNon va insieme a " + nomeEnch(conflitto(s, id)) + "."); return; } lv = Math.min(max, lv + 1); }
                    if (lv == 0) s.ench.remove(id); else s.ench.put(id, lv);
                    apriEnch(p);
                    return;
                }
                for (int k = 0; k < QTA_SLOT.length; k++) if (raw == QTA_SLOT[k] && stackabile(s.oggetto)) {
                    s.qta = Math.max(1, Math.min(maxQta(s), s.qta + QTA_VAL[k])); apriEnch(p); return;
                }
                if (raw == 45) apriCategorie(p);
                else if (raw == 47 && armatura(s.oggetto)) apriModelli(p);
                else if (raw == 53) conferma(p, s);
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
            case "kits" -> {
                TreeMap<Integer, Kit> km = kitDi(u);
                for (int i = 0; i < MAX_KIT; i++) if (raw == POS_KIT[i]) {
                    Kit k = km.get(i);
                    if (k == null) { Kit n = new Kit(); n.idx = i; n.nome = "Kit " + (i + 1); bozze.put(u, n); apriKitEdit(p); return; }
                    if (e.isRightClick()) { bozze.put(u, k.copia()); apriKitEdit(p); return; }
                    compraKit(p, k);
                    return;
                }
                if (raw == 40) plugin.apriShop(p);
            }
            case "kitedit" -> {
                Kit k = bozze.get(u);
                if (k == null) { apriKits(p); return; }
                if (raw < 27) {
                    if (k.slot[raw] != null) { k.slot[raw] = null; apriKitEdit(p); return; }
                    Stato n = new Stato(); n.slot = raw; n.perKit = true; stati.put(u, n);
                    apriCategorie(p);
                    return;
                }
                if (raw == 36) { bozze.remove(u); apriKits(p); }
                else if (raw == 38) chiediChat(p, "nome");
                else if (raw == 42 && kitDi(u).containsKey(k.idx)) { kitDi(u).remove(k.idx); salvaKit(); bozze.remove(u); p.sendMessage(K + "Kit eliminato."); apriKits(p); }
                else if (raw == 44) {
                    kitDi(u).put(k.idx, k.copia()); salvaKit(); bozze.remove(u);
                    p.sendMessage(K + "§aKit salvato.");
                    apriKits(p);
                }
            }
            default -> { }
        }
    }

    /** copia un oggetto del tuo inventario nel kit (non lo toglie) */
    private void copiaNelKit(Player p, ItemStack it) {
        Kit k = bozze.get(p.getUniqueId());
        if (k == null || it == null || it.getType() == Material.AIR) return;
        String n = it.getType().name().toLowerCase(Locale.ROOT);
        if (n.contains("potion") || n.equals("tipped_arrow") || n.equals("enchanted_book") || n.endsWith("shulker_box")) { p.sendMessage(K + "§cQuesto oggetto non si può copiare."); return; }
        Stato x = daOggetto(it);
        if (totale(x) <= 0) { p.sendMessage(K + "§cQuesto oggetto non è nello shop."); return; }
        int libero = -1; for (int i = 0; i < 27; i++) if (k.slot[i] == null) { libero = i; break; }
        if (libero < 0) { p.sendMessage(K + "§cIl kit è pieno."); return; }
        k.slot[libero] = codifica(x);
        apriKitEdit(p);
    }

    /** legge oggetto, quantita, incantesimi e trim da un item */
    static Stato daOggetto(ItemStack it) {
        Stato x = new Stato();
        x.oggetto = it.getType();
        x.qta = Math.max(1, Math.min(it.getAmount(), it.getType().getMaxStackSize()));
        try {
            ItemMeta m = it.getItemMeta();
            if (m != null) {
                Object mp = m.getClass().getMethod("getEnchants").invoke(m);
                if (mp instanceof Map<?, ?> map) for (Map.Entry<?, ?> en : map.entrySet()) {
                    Object key = en.getKey().getClass().getMethod("getKey").invoke(en.getKey());
                    String id = key.getClass().getMethod("getKey").invoke(key).toString();
                    x.ench.put(id, ((Number) en.getValue()).intValue());
                }
                try {
                    Object tr = m.getClass().getMethod("getTrim").invoke(m);
                    if (tr != null) {
                        Object pat = tr.getClass().getMethod("getPattern").invoke(tr), mat = tr.getClass().getMethod("getMaterial").invoke(tr);
                        x.modello = chiave(pat); x.materiale = chiave(mat);
                    }
                } catch (NoSuchMethodException ignored) { }
            }
        } catch (Throwable ignored) { }
        return x;
    }

    /** chi incanta con i libri e rivende incassa al massimo il 10% in piu di quanto e costato (tasse gia tolte) */
    static final double GUADAGNO_INCANTATI = 1.10;

    /**
     * Prezzo pieno di 1 pezzo incantato o con trim: chi vende incassa l'80% di questo numero. -1 se non si compra.
     * pagato = com'era quando e stato comprato da shopgui/kit (null se fatto a mano o comprato prima della 1.26).
     */
    double prezzoShop(ItemStack it, boolean comprato, String pagato) {
        Stato x = daOggetto(it);
        x.qta = 1;
        double pre = prezzoUno(x);
        if (pre <= 0) return -1;
        Stato y = comprato ? decodifica(pagato) : null;
        if (comprato && y == null) return pre; // comprato prima: non si sa com'era
        String n = x.oggetto.name().toLowerCase(Locale.ROOT);
        // netherite ed elytra: 80% del costo, senza guadagno
        double f = n.startsWith("netherite_") || n.equals("elytra") ? 1 : GUADAGNO_INCANTATI / NegozioPlugin.RIVENDI;
        if (y != null && contiene(x, y)) {
            y.qta = 1;
            double t = prezzoUno(y);
            if (x.oggetto != y.oggetto) t += Math.max(0, prezzoOggetto(x.oggetto) - prezzoOggetto(y.oggetto));
            for (Map.Entry<String, Integer> e : x.ench.entrySet())
                t += f * Math.max(0, plugin.costoLibro(e.getKey(), e.getValue()) - plugin.costoLibro(e.getKey(), y.ench.getOrDefault(e.getKey(), 0)));
            if (x.modello != null && x.materiale != null && !(x.modello.equals(y.modello) && x.materiale.equals(y.materiale))) t += f * costoTrim(x);
            return Math.min(pre, t);
        }
        double t = costoBase(x.oggetto);
        for (Map.Entry<String, Integer> e : x.ench.entrySet()) t += plugin.costoLibro(e.getKey(), e.getValue());
        if (x.modello != null && x.materiale != null) t += costoTrim(x);
        return Math.min(pre, t * f);
    }

    /** x e' ancora il pezzo comprato y, con al massimo qualcosa in piu (o passato da diamante a netherite) */
    private static boolean contiene(Stato x, Stato y) {
        String a = x.oggetto.name(), b = y.oggetto.name();
        if (!a.equals(b) && !(a.startsWith("NETHERITE_") && b.startsWith("DIAMOND_") && a.substring(10).equals(b.substring(8)))) return false;
        for (Map.Entry<String, Integer> e : y.ench.entrySet()) if (x.ench.getOrDefault(e.getKey(), 0) < e.getValue()) return false;
        return y.modello == null || x.modello != null;
    }

    /** costo del pezzo senza incantesimi; se si fa con i drop degli spawner vale il prezzo abbassato */
    private double costoBase(Material m) {
        double c = Math.max(0, prezzoOggetto(m)), v = plugin.valoreBase(m);
        if (v > 0 && v < plugin.valoreVecchio(m)) c = Math.min(c, NegozioPlugin.netto(v) / NegozioPlugin.RIVENDI);
        return c;
    }

    /** i modelli si copiano con 7 diamanti: costano quello, non 250k */
    private double costoTrim(Stato s) {
        double d = prezzoOggetto(Material.matchMaterial("diamond"));
        return (d > 0 ? Math.min(PREZZO_MODELLO, 7 * d) : PREZZO_MODELLO) + Math.max(0, prezzoTrimMat(s.materiale));
    }

    private static String chiave(Object o) throws Exception {
        Object key;
        try { key = o.getClass().getMethod("getKey").invoke(o); } catch (NoSuchMethodException ex) { key = o.getClass().getMethod("key").invoke(o); }
        Object v; try { v = key.getClass().getMethod("getKey").invoke(key); } catch (NoSuchMethodException ex) { v = key.getClass().getMethod("value").invoke(key); }
        return v.toString();
    }

    /** torna al menu giusto (shopgui o kit) */
    private void indietro(Player p, Stato s) {
        if (s != null && s.perKit && bozze.containsKey(p.getUniqueId())) apriKitEdit(p); else apri(p);
    }

    private void conferma(Player p, Stato s) {
        UUID u = p.getUniqueId();
        if (s.modello != null && s.materiale == null) s.modello = null;
        if (totale(s) <= 0) { p.sendMessage(P + "§cQuesto oggetto non si può comprare."); return; }
        if (s.perKit) {
            Kit k = bozze.get(u);
            if (k == null) { apriKits(p); return; }
            int sl = s.slot;
            if (sl < 0 || sl >= 27) { sl = -1; for (int i = 0; i < 27; i++) if (k.slot[i] == null) { sl = i; break; } }
            if (sl < 0) { p.sendMessage(K + "§cIl kit è pieno."); return; }
            k.slot[sl] = codifica(s);
            stati.remove(u);
            apriKitEdit(p);
            return;
        }
        if (s.slot < 0 || s.slot >= SPAZI) { TreeMap<Integer, String> sp = spazi(u); int n = 0; while (sp.containsKey(n)) n++; s.slot = n; }
        if (s.slot >= SPAZI) { p.sendMessage(P + "§cHai tutti gli spazi pieni."); return; }
        spazi(u).put(s.slot, codifica(s));
        stati.remove(u);
        salva();
        p.sendMessage(P + "§aSalvato.");
        apri(p);
    }

    /** componenti per /give (sep "=") o per il container (sep ":") */
    private static String componenti(Stato s, String sep) {
        StringBuilder comp = new StringBuilder();
        if (!s.ench.isEmpty()) {
            comp.append(sep.equals("=") ? "minecraft:enchantments=" : "\"minecraft:enchantments\":").append('{');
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
            comp.append(sep.equals("=") ? "minecraft:trim=" : "\"minecraft:trim\":").append("{pattern:\"minecraft:").append(s.modello).append("\",material:\"minecraft:").append(s.materiale).append("\"}");
        }
        if (comp.length() > 0) // segno "comprato dallo shop": rivendendo torna l'80% del prezzo pagato
            comp.append(',').append(sep.equals("=") ? "minecraft:custom_data=" : "\"minecraft:custom_data\":").append("{PublicBukkitValues:{\"negozio:shop\":1b,\"negozio:pagato\":\"").append(codifica(s)).append("\"}}");
        return comp.toString();
    }

    private int liberi(Player p) {
        int n = 0;
        ItemStack[] c = p.getInventory().getContents();
        for (int i = 0; i < Math.min(36, c.length); i++) if (c[i] == null || c[i].getType().isAir()) n++;
        return n;
    }

    private void compra(Player p, Stato s) {
        memo.clear();
        double t = totale(s);
        if (t <= 0) { p.sendMessage(P + "§cQuesto oggetto ora non si può comprare."); return; }
        int ms = Math.max(1, s.oggetto.getMaxStackSize());
        int servono = (s.qta + ms - 1) / ms;
        if (liberi(p) < servono) { p.sendMessage(P + "§cTi servono §f" + servono + " §cspazi liberi nell'inventario."); return; }
        if (!plugin.economia().has(p, t)) { p.sendMessage(P + "§cNon hai abbastanza soldi: servono §f" + NegozioPlugin.soldi(t) + "§c."); return; }
        if (!plugin.economia().withdrawPlayer(p, t).transactionSuccess()) { p.sendMessage(P + "§cPagamento non riuscito."); return; }
        String comp = componenti(s, "=");
        String cmd = "minecraft:give " + p.getName() + " minecraft:" + s.oggetto.name().toLowerCase(Locale.ROOT) + (comp.length() > 0 ? "[" + comp + "]" : "") + " " + Math.max(1, s.qta);
        boolean ok;
        try { ok = NegozioPlugin.consegna(p, cmd); } catch (Throwable ex) { ok = false; }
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
        ItemStack v = bottone("black_stained_glass_pane", " ", null);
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
