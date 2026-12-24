package it.negozio;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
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
import org.bukkit.plugin.RegisteredServiceProvider;

public final class NegozioPlugin extends org.bukkit.plugin.java.JavaPlugin implements Listener {

    // Un oggetto del negozio
    private static final class Offerta {
        final Material material; final double compra; final double vendi; int slot;
        double rimborso = -1; String libroId; int libroLv; // rimborso = soldi dati rivendendo 1 (40% di quanto hai pagato)
        String categoria = "varie"; Spawner.Tipo spawner; String nomeOggetto; // nomeOggetto: per riconoscere uno speciale da rivendere
        // solo per gli oggetti speciali (dati da un altro plugin con un comando)
        String nome, comando, permesso; boolean console; List<String> descrizione = new ArrayList<>();
        Offerta(Material m, double c, double v, int s) { material = m; compra = c; vendi = v; slot = s; }
        boolean speciale() { return comando != null || spawner != null; }
    }

    // Serve a riconoscere il nostro menu
    private static final class MenuNegozio implements InventoryHolder {
        Inventory inv; String categoria; int pagina; // null = menu delle categorie
        public Inventory getInventory() { return inv; }
    }

    // Menu di /sell
    private static final class MenuVendita implements InventoryHolder {
        Inventory inv;
        public Inventory getInventory() { return inv; }
    }

    /** categorie del negozio: id -> {nome, icona} (in questo ordine nel menu) */
    private static final String[][] CATEGORIE = {
        {"combattimento", "§c§lPvP", "netherite_sword"},
        {"cibo", "§6§lCibo", "golden_carrot"},
        {"materiali", "§b§lMateriali", "diamond"},
        {"blocchi", "§a§lBlocchi", "grass_block"},
        {"legno", "§6§lLegno", "oak_log"},
        {"colori", "§e§lColori", "white_wool"},
        {"scale", "§7§lScale e Lastre", "stone_brick_stairs"},
        {"farm", "§2§lFarm", "wheat"},
        {"redstone", "§4§lRedstone", "redstone"},
        {"utilita", "§e§lUtilità", "crafting_table"},
        {"libri", "§3§lLibri", "enchanted_book"},
        {"spawner", "§9§lSpawner", "spawner"},
        {"speciali", "§6§lSpeciali", "nether_star"},
    };
    private static final Map<String, String> CAT_DEFAULT = new HashMap<>();
    static {
        for (String m : new String[]{"end_crystal", "obsidian", "ender_pearl", "mace", "cobweb",
                "totem_of_undying", "firework_rocket", "experience_bottle", "respawn_anchor", "glowstone", "wind_charge", "arrow", "shield",
                "blaze_rod", "ender_chest", "shulker_box", "tipped_arrow", "spectral_arrow", "potion", "splash_potion", "lingering_potion", "trident", "elytra"})
            CAT_DEFAULT.put(m, "combattimento");
        CAT_DEFAULT.put("golden_apple", "cibo");
        CAT_DEFAULT.put("enchanted_golden_apple", "cibo");
        for (String m : new String[]{"golden_carrot", "cooked_beef", "bread", "cooked_porkchop", "baked_potato", "cooked_chicken"}) CAT_DEFAULT.put(m, "cibo");
        for (String m : new String[]{"stone", "cobblestone", "sand", "dirt", "oak_planks"}) CAT_DEFAULT.put(m, "blocchi");
        for (String m : new String[]{"string", "bone", "bone_meal", "gunpowder", "slime_ball", "leather", "feather", "blaze_powder", "ghast_tear",
                "ender_eye", "magma_cream", "phantom_membrane", "rabbit_hide", "ink_sac", "glow_ink_sac", "honeycomb", "prismarine_shard",
                "prismarine_crystals", "nautilus_shell", "heart_of_the_sea", "echo_shard", "breeze_rod", "shulker_shell", "flint", "clay_ball",
                "brick", "nether_brick", "paper", "book", "diamond", "emerald", "lapis_lazuli", "coal", "charcoal", "quartz", "netherite_scrap",
                "amethyst_shard", "glowstone_dust", "nether_star", "sugar", "leather", "rabbit_foot", "turtle_scute", "armadillo_scute", "resin_clump"})
            CAT_DEFAULT.put(m, "materiali");
        for (String m : new String[]{"wheat", "sugar_cane", "cactus", "kelp", "dried_kelp_block", "bamboo", "pumpkin", "melon", "nether_wart",
                "cocoa_beans", "vine", "lily_pad", "moss_block", "moss_carpet", "egg", "hay_block", "dandelion", "poppy", "cornflower", "allium",
                "azure_bluet", "oxeye_daisy", "lily_of_the_valley", "sunflower", "lilac", "rose_bush", "peony", "torchflower", "pitcher_plant",
                "sweet_berries", "glow_berries", "sea_pickle", "seagrass", "short_grass", "fern", "tall_grass", "dead_bush", "mycelium", "podzol",
                "honey_bottle", "composter", "farmland", "chorus_flower", "chorus_fruit", "spore_blossom", "azalea", "flowering_azalea", "big_dripleaf",
                "turtle_egg", "sniffer_egg", "melon_slice", "pumpkin_seeds", "melon_seeds", "beetroot_seeds", "wheat_seeds", "torchflower_seeds"})
            CAT_DEFAULT.put(m, "farm");
    }

    /** categoria automatica: legno, blocchi da costruzione, oppure varie */
    private static String catDefault(String n) {
        String c = CAT_DEFAULT.get(n);
        if (c != null) return c;
        if (n.endsWith("_stairs") || n.endsWith("_slab") || n.endsWith("_wall") || n.endsWith("_fence") || n.endsWith("_fence_gate")) return "scale";
        if (n.endsWith("_wool") || n.endsWith("terracotta") || n.endsWith("concrete") || n.endsWith("concrete_powder") || n.endsWith("glass")
                || n.endsWith("glass_pane") || n.endsWith("_carpet")) return "colori";
        if (n.endsWith("_log") || n.endsWith("_planks")) return "legno";
        String[] b = {"stone", "deepslate", "andesite", "diorite", "granite", "tuff", "calcite", "blackstone", "dirt", "grass_block", "sand",
            "gravel", "clay", "glass", "bricks", "sandstone", "quartz_block", "terracotta", "wool", "concrete"};
        for (String x : b) if (n.equals(x) || n.endsWith("_" + x) || n.startsWith(x + "_") || n.contains(x)) return "blocchi";
        if (n.endsWith("_dye") || n.endsWith("_glazed_terracotta") || n.endsWith("_candle") || n.endsWith("_banner") || n.endsWith("_bed")) return n.endsWith("_bed") ? "utilita" : "colori";
        if (n.endsWith("_ingot") || n.endsWith("_nugget") || n.startsWith("raw_") || n.endsWith("_shard")) return "materiali";
        if (n.endsWith("_sapling") || n.endsWith("_seeds") || n.endsWith("_leaves") || n.endsWith("_mushroom") || n.endsWith("_tulip")
                || n.endsWith("_orchid") || n.endsWith("_propagule") || n.endsWith("_roots") || n.endsWith("_fungus") || n.endsWith("_nylium")
                || n.endsWith("_coral") || n.endsWith("_coral_block") || n.endsWith("_wart_block") || n.endsWith("_spawn_egg")) return "farm";
        try { Material m = Material.matchMaterial(n); if (m != null && m.isEdible()) return "cibo"; } catch (Throwable ignored) { }
        return "utilita";
    }

    /** categorie dove metto gli oggetti in ordine (raggruppati per tipo) */
    private static final java.util.Set<String> ORDINATE = new java.util.HashSet<>(java.util.Arrays.asList(
        "materiali", "blocchi", "legno", "colori", "scale", "farm", "redstone", "utilita"));
    private static String chiaveOrdine(Material m) {
        String n = m.name().toLowerCase(java.util.Locale.ROOT);
        int i = n.lastIndexOf('_');
        String tipo = i < 0 ? n : n.substring(i + 1);
        return tipo + " " + n;
    }

    /** componenti redstone aggiunti al negozio (prezzo per comprarne 1) */
    private static final Object[][] REDSTONE = {
        {"redstone", 5}, {"redstone_block", 45}, {"redstone_torch", 10}, {"repeater", 30}, {"comparator", 60}, {"lever", 5},
        {"stone_button", 5}, {"oak_button", 5}, {"stone_pressure_plate", 10}, {"heavy_weighted_pressure_plate", 30}, {"tripwire_hook", 20},
        {"piston", 80}, {"sticky_piston", 120}, {"observer", 80}, {"dispenser", 80}, {"dropper", 60}, {"hopper", 200},
        {"crafter", 300}, {"daylight_detector", 60}, {"target", 40}, {"redstone_lamp", 50}, {"note_block", 20}, {"slime_block", 150},
        {"honey_block", 150}, {"tnt", 200}, {"rail", 5}, {"powered_rail", 40}, {"detector_rail", 30}, {"activator_rail", 30},
        {"minecart", 50}, {"hopper_minecart", 250}, {"trapped_chest", 30}, {"iron_door", 40}, {"iron_trapdoor", 40},
        {"lectern", 50}, {"lightning_rod", 30}, {"sculk_sensor", 150}, {"calibrated_sculk_sensor", 200},
    };

    private Spawner spawnerMgr;
    private ShopGui shopGui;
    private Economy economy;
    private Ordini ordini;
    Economy economia() { return economy; }
    private final List<Offerta> offerte = new ArrayList<>();
    private String titolo = "Negozio";
    private int righe = 3;
    private final Map<Material, Double> prezziVendita = new HashMap<>();
    private SellAxe sellAxe;
    private Puff puff;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        aggiornaConfig();
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp != null) economy = rsp.getProvider();
        if (economy == null) {
            getLogger().severe("Vault o un plugin di soldi (Essentials) non trovato: il negozio non puo funzionare.");
        }
        carica();
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getPluginManager().registerEvents(new Pay(this), this);
        sellAxe = new SellAxe(this);
        Bukkit.getPluginManager().registerEvents(sellAxe, this);
        puff = new Puff(this);
        Bukkit.getPluginManager().registerEvents(puff, this);
        ordini = new Ordini(this);
        Bukkit.getPluginManager().registerEvents(ordini, this);
        shopGui = new ShopGui(this);
        Bukkit.getPluginManager().registerEvents(shopGui, this);
        // /kit nostro al posto di quello di Essentials, cosi non e' rosso in chat
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
                Object srv = Bukkit.class.getMethod("getServer").invoke(null);
                Object cm = srv.getClass().getMethod("getCommandMap").invoke(srv);
                @SuppressWarnings("unchecked")
                Map<String, Object> known = (Map<String, Object>) cm.getClass().getMethod("getKnownCommands").invoke(cm);
                Object mio = org.bukkit.plugin.java.JavaPlugin.class.getMethod("getCommand", String.class).invoke(this, "kit");
                if (mio != null) { known.put("kit", mio); known.put("kits", mio); }
                for (Player p : Bukkit.getOnlinePlayers()) try { p.getClass().getMethod("updateCommands").invoke(p); } catch (Throwable ignored) { }
            } catch (Throwable ex) { getLogger().warning("Non riesco a prendere /kit: " + ex); }
        }, 60L);
        spawnerMgr = new Spawner(this);
        Bukkit.getPluginManager().registerEvents(spawnerMgr, this);
        carica(); // ora ci sono anche gli spawner nel negozio
    }

    @Override
    public void onDisable() {
        // chi ha aperto /sell o la consegna di un ordine riprende la sua roba (a plugin spento la chiusura non arriva)
        for (Player p : Bukkit.getOnlinePlayers()) try {
            Inventory inv = p.getOpenInventory().getTopInventory();
            if (!(inv.getHolder() instanceof MenuVendita) && !(inv.getHolder() instanceof Ordini.MenuConsegna)) continue;
            for (ItemStack x : inv.getContents()) if (x != null && !x.getType().isAir())
                for (ItemStack r : p.getInventory().addItem(x).values()) p.getWorld().dropItemNaturally(p.getLocation(), r);
            inv.clear();
            p.closeInventory();
        } catch (Throwable t) { getLogger().warning("Oggetti nel menu di " + p.getName() + " non ridati: " + t); }
        if (spawnerMgr != null) spawnerMgr.salva();
    }

    /** prezzo spawner nel negozio rispetto a quello base (la resa all'ora resta quella di prima) */
    static final double MOLT_SPAWNER = 1.4;
    /** v12: tutti i prodotti che non sono blocchi da costruzione costano il 40% in più (tasse escluse) */
    static final double MOLT_ALTRI = 1.4;
    /** v12: blocchi da costruzione, il triplo (tasse escluse) */
    static final double MOLT_BLOCCHI = 3.0;
    /** rivendendo nel negozio ricevi il 40% di quanto hai pagato (tasse comprese) */
    static final double RIMBORSO = 0.4;

    private static final String PIETRE =
        "stone,30,sl;cobblestone,30,slw;mossy_cobblestone,40,slw;stone_bricks,40,slw;mossy_stone_bricks,50,slw;cracked_stone_bricks,45,;chiseled_stone_bricks,50,;smooth_stone,40,l;"
        + "andesite,30,slw;polished_andesite,40,sl;diorite,30,slw;polished_diorite,40,sl;granite,30,slw;polished_granite,40,sl;"
        + "tuff,30,slw;polished_tuff,40,slw;tuff_bricks,50,slw;chiseled_tuff,50,;chiseled_tuff_bricks,55,;"
        + "deepslate,35,;cobbled_deepslate,35,slw;polished_deepslate,45,slw;deepslate_bricks,55,slw;cracked_deepslate_bricks,55,;deepslate_tiles,60,slw;cracked_deepslate_tiles,60,;chiseled_deepslate,60,;"
        + "blackstone,40,slw;polished_blackstone,50,slw;polished_blackstone_bricks,60,slw;cracked_polished_blackstone_bricks,60,;chiseled_polished_blackstone,60,;gilded_blackstone,150,;"
        + "bricks,60,slw;mud_bricks,50,slw;packed_mud,30,;mud,20,;nether_bricks,50,slw;red_nether_bricks,60,slw;cracked_nether_bricks,55,;chiseled_nether_bricks,55,;nether_brick_fence,50,;"
        + "end_stone,40,;end_stone_bricks,60,slw;netherrack,10,;basalt,25,;smooth_basalt,35,;polished_basalt,35,;soul_sand,25,;soul_soil,25,;magma_block,60,;"
        + "sandstone,40,slw;smooth_sandstone,50,sl;cut_sandstone,50,l;chiseled_sandstone,50,;red_sandstone,50,slw;smooth_red_sandstone,60,sl;cut_red_sandstone,60,l;chiseled_red_sandstone,60,;"
        + "quartz_block,150,sl;smooth_quartz,160,sl;quartz_bricks,160,;chiseled_quartz_block,160,;quartz_pillar,160,;"
        + "prismarine,120,slw;prismarine_bricks,150,sl;dark_prismarine,180,sl;purpur_block,120,sl;purpur_pillar,120,;"
        + "dirt,10,;coarse_dirt,15,;rooted_dirt,25,;podzol,20,;mycelium,40,;grass_block,25,;gravel,10,;sand,10,;red_sand,15,;clay,30,;snow_block,20,;ice,40,;packed_ice,80,;blue_ice,200,;"
        + "moss_block,40,;calcite,40,;dripstone_block,40,;bone_block,80,;hay_block,80,;honeycomb_block,100,;dried_kelp_block,60,;shroomlight,150,;sea_lantern,400,;crying_obsidian,600,;"
        + "copper_block,300,;exposed_copper,300,;weathered_copper,300,;oxidized_copper,300,;cut_copper,320,sl;exposed_cut_copper,320,sl;weathered_cut_copper,320,sl;oxidized_cut_copper,320,sl;chiseled_copper,330,;copper_grate,340,;copper_bulb,350,;"
        + "resin_block,100,;resin_bricks,100,slw;chiseled_resin_bricks,110,;"
        + "iron_block,900,;gold_block,2500,;lapis_block,500,;coal_block,250,;emerald_block,3000,;diamond_block,6000,;amethyst_block,300,";

    private static final String[] COLORI16 = {"white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow", "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink"};

    /** nome base di scale/lastre/muretti: stone_bricks -> stone_brick, quartz_block -> quartz */
    private static String radice(String k) {
        if (k.endsWith("_bricks") || k.endsWith("_tiles")) return k.substring(0, k.length() - 1);
        if (k.equals("bricks")) return "brick";
        if (k.endsWith("_block")) return k.substring(0, k.length() - 6);
        return k;
    }

    private int nuovi11;

    private void aggiungi11(String mat, double prezzo, String cat, Map<String, Double> vend) {
        if (Material.matchMaterial(mat) == null) return; // non esiste in questa versione
        String k = "oggetti." + mat;
        if (getConfig().contains(k)) return;             // gia nel negozio: non lo tocco
        Double v = vend.get(mat);
        if (v != null && v * 3 > prezzo) prezzo = v * 3; // mai sotto il prezzo a cui lo comprano
        getConfig().set(k + ".compra", (int) Math.max(1, Math.round(prezzo)));
        getConfig().set(k + ".categoria", cat);
        nuovi11++;
    }

    // v11: tutti i blocchi da costruzione, cibo, gapple nel cibo, spawner +40%
    private void aggiornaConfig11() {
        if (getConfig().getInt("versione-config") >= 11) return;
        Map<String, Double> vend = new HashMap<>();
        File fv = new File(getDataFolder(), "prezzi-vendita.yml");
        if (!fv.exists()) saveResource("prezzi-vendita.yml", false);
        ConfigurationSection sv = YamlConfiguration.loadConfiguration(fv).getConfigurationSection("prezzi");
        if (sv != null) for (String n : sv.getKeys(false)) vend.put(n.toLowerCase(java.util.Locale.ROOT), sv.getDouble(n));
        nuovi11 = 0;
        // cibo
        aggiungi11("bread", 20, "cibo", vend);
        aggiungi11("cooked_chicken", 30, "cibo", vend);
        aggiungi11("chicken", 10, "cibo", vend);
        aggiungi11("cooked_rabbit", 30, "cibo", vend);
        aggiungi11("rabbit", 10, "cibo", vend);
        for (String g : new String[]{"golden_apple", "enchanted_golden_apple"})
            if (getConfig().contains("oggetti." + g)) getConfig().set("oggetti." + g + ".categoria", "cibo");
        // pietra e altri blocchi
        for (String voce : PIETRE.split(";")) {
            String[] x = voce.split(",", -1);
            String mat = x[0]; double pr = Double.parseDouble(x[1]); String fl = x.length > 2 ? x[2] : "";
            aggiungi11(mat, pr, "blocchi", vend);
            String r = radice(mat);
            if (fl.contains("s")) aggiungi11(r + "_stairs", Math.round(pr * 1.5), "scale", vend);
            if (fl.contains("l")) aggiungi11(r + "_slab", Math.max(1, Math.round(pr * 0.5)), "scale", vend);
            if (fl.contains("w")) aggiungi11(r + "_wall", pr, "scale", vend);
        }
        // colori
        for (String c : COLORI16) {
            aggiungi11(c + "_wool", 60, "colori", vend);
            aggiungi11(c + "_carpet", 15, "colori", vend);
            aggiungi11(c + "_terracotta", 60, "colori", vend);
            aggiungi11(c + "_glazed_terracotta", 120, "colori", vend);
            aggiungi11(c + "_concrete", 70, "colori", vend);
            aggiungi11(c + "_concrete_powder", 50, "colori", vend);
            aggiungi11(c + "_stained_glass", 60, "colori", vend);
            aggiungi11(c + "_stained_glass_pane", 20, "colori", vend);
        }
        aggiungi11("terracotta", 50, "colori", vend);
        aggiungi11("glass", 40, "colori", vend);
        aggiungi11("glass_pane", 15, "colori", vend);
        aggiungi11("tinted_glass", 150, "colori", vend);
        // legno
        for (String w : new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "crimson", "warped"}) {
            boolean nether = w.equals("crimson") || w.equals("warped");
            String tronco = nether ? w + "_stem" : w + "_log", corteccia = nether ? w + "_hyphae" : w + "_wood";
            aggiungi11(w + "_planks", 30, "legno", vend);
            aggiungi11(tronco, 60, "legno", vend);
            aggiungi11("stripped_" + tronco, 70, "legno", vend);
            aggiungi11(corteccia, 70, "legno", vend);
            aggiungi11("stripped_" + corteccia, 80, "legno", vend);
            aggiungi11(w + "_stairs", 45, "scale", vend);
            aggiungi11(w + "_slab", 15, "scale", vend);
            aggiungi11(w + "_fence", 30, "scale", vend);
            aggiungi11(w + "_fence_gate", 60, "scale", vend);
        }
        aggiungi11("bamboo_planks", 30, "legno", vend);
        aggiungi11("bamboo_mosaic", 40, "legno", vend);
        aggiungi11("bamboo_block", 50, "legno", vend);
        aggiungi11("stripped_bamboo_block", 60, "legno", vend);
        aggiungi11("bamboo_stairs", 45, "scale", vend);
        aggiungi11("bamboo_slab", 15, "scale", vend);
        aggiungi11("bamboo_fence", 30, "scale", vend);
        aggiungi11("bamboo_fence_gate", 60, "scale", vend);
        aggiungi11("bamboo_mosaic_stairs", 60, "scale", vend);
        aggiungi11("bamboo_mosaic_slab", 20, "scale", vend);
        // spawner: +40% sul prezzo, la resa all'ora resta quella di prima
        for (Spawner.Tipo t : Spawner.Tipo.values())
            getConfig().set("spawner." + t.name().toLowerCase(java.util.Locale.ROOT) + ".compra", Math.round(t.prezzo * MOLT_SPAWNER));
        getConfig().set("versione-config", 11);
        saveConfig();
        getLogger().info("Negozio v11: " + nuovi11 + " oggetti nuovi (blocchi, cibo), spawner +40%.");
    }

    // v12: blocchi da costruzione x3, tutto il resto +40% (tasse escluse). Una volta sola.
    private void aggiornaConfig12() {
        if (getConfig().getInt("versione-config") >= 12) return;
        java.util.Set<String> edili = new java.util.HashSet<>(java.util.Arrays.asList("blocchi", "scale", "colori", "legno"));
        int blocchi = 0, altri = 0;
        ConfigurationSection sez = getConfig().getConfigurationSection("oggetti");
        if (sez != null) for (String nome : sez.getKeys(false)) {
            String k = "oggetti." + nome;
            if (!getConfig().contains(k + ".compra")) continue;
            String cat = getConfig().getString(k + ".categoria");
            cat = cat != null ? cat.toLowerCase(java.util.Locale.ROOT) : catDefault(nome.toLowerCase(java.util.Locale.ROOT));
            double c = getConfig().getDouble(k + ".compra");
            if (edili.contains(cat)) { getConfig().set(k + ".compra", (long) Math.max(1, Math.round(c * MOLT_BLOCCHI))); blocchi++; }
            else { getConfig().set(k + ".compra", (long) Math.max(1, Math.round(c * MOLT_ALTRI))); altri++; }
        }
        // oggetti speciali: +40% (gli spawner l'hanno gia avuto nella v11, i libri si calcolano da soli)
        ConfigurationSection spec = getConfig().getConfigurationSection("speciali");
        if (spec != null) for (String ch : spec.getKeys(false)) {
            String k = "speciali." + ch + ".compra";
            if (!getConfig().contains(k)) continue;
            getConfig().set(k, (long) Math.max(1, Math.round(getConfig().getDouble(k) * MOLT_ALTRI)));
            altri++;
        }
        getConfig().set("versione-config", 12);
        saveConfig();
        getLogger().info("Negozio v12: " + blocchi + " blocchi x3, " + altri + " altri prodotti +40%.");
    }

    // v13: spawner x3, Orbital 100m, Mini Orbital 30m (prezzi senza tasse). Una volta sola.
    private void aggiornaConfig13() {
        if (getConfig().getInt("versione-config") >= 13) return;
        for (Spawner.Tipo t : Spawner.Tipo.values()) {
            String k = "spawner." + t.name().toLowerCase(java.util.Locale.ROOT) + ".compra";
            double c = getConfig().contains(k) ? getConfig().getDouble(k) : Math.round(t.prezzo * MOLT_SPAWNER);
            getConfig().set(k, (long) Math.round(c * 3));
        }
        if (getConfig().contains("speciali.orbital")) getConfig().set("speciali.orbital.compra", 100_000_000L);
        if (getConfig().contains("speciali.orbital_mini")) getConfig().set("speciali.orbital_mini.compra", 30_000_000L);
        getConfig().set("versione-config", 13);
        saveConfig();
        getLogger().info("Negozio v13: spawner x3, Orbital 100m, Mini Orbital 30m.");
    }


    /** prezzo base (senza tassa) per avere quel prezzo finale (con tassa 10%) */
    private static long baseDa(double finale) { return Math.round(finale / (1 + TASSA)); }

    private void metti(String mat, double finale, Double vendi, String cat) {
        if (Material.matchMaterial(mat) == null) return;
        String k = "oggetti." + mat;
        getConfig().set(k + ".compra", baseDa(finale));
        if (vendi != null) getConfig().set(k + ".vendi", vendi);
        if (cat != null) getConfig().set(k + ".categoria", cat);
    }

    static final java.util.Set<String> MATERIALI = new java.util.HashSet<>(java.util.Arrays.asList(
        "coal", "coal_block", "raw_iron", "raw_iron_block", "iron_ingot", "iron_nugget", "iron_block", "raw_gold", "raw_gold_block",
        "gold_ingot", "gold_nugget", "gold_block", "raw_copper", "raw_copper_block", "copper_ingot", "copper_block", "diamond", "diamond_block",
        "emerald", "emerald_block", "lapis_lazuli", "lapis_block", "quartz", "amethyst_shard", "amethyst_block", "netherite_scrap",
        "ancient_debris", "netherite_ingot", "netherite_block"));
    /** cose che servono alle farm: non le rincaro */
    static final java.util.Set<String> FARM = new java.util.HashSet<>(java.util.Arrays.asList(
        "bone_meal", "kelp", "dried_kelp", "dried_kelp_block", "bamboo", "sugar_cane", "charcoal", "cactus", "wheat_seeds",
        "melon_seeds", "pumpkin_seeds", "beetroot_seeds", "cocoa_beans", "nether_wart", "sweet_berries", "potato", "carrot"));

    // v14: economia "in crisi" (stile DonutSMP). Una volta sola.
    private void aggiornaConfig14() {
        if (getConfig().getInt("versione-config") >= 14) return;
        java.util.Set<String> care = new java.util.HashSet<>(java.util.Arrays.asList("blocchi", "scale", "colori", "legno", "redstone", "varie"));
        int x10 = 0, mat = 0;
        ConfigurationSection sez = getConfig().getConfigurationSection("oggetti");
        if (sez != null) for (String nome : sez.getKeys(false)) {
            String n = nome.toLowerCase(java.util.Locale.ROOT), k = "oggetti." + nome;
            if (!getConfig().contains(k + ".compra")) continue;
            double c = getConfig().getDouble(k + ".compra");
            if (MATERIALI.contains(n) || n.endsWith("_ore")) {
                getConfig().set(k + ".categoria", "materiali");
                getConfig().set(k + ".compra", (long) Math.round(c * 6)); mat++;
                continue;
            }
            String cat = getConfig().getString(k + ".categoria");
            cat = cat != null ? cat.toLowerCase(java.util.Locale.ROOT) : catDefault(n);
            if (n.equals("ender_chest") || FARM.contains(n) || n.endsWith("_sapling")) continue;
            if (care.contains(cat)) { getConfig().set(k + ".compra", (long) Math.round(c * 10)); x10++; }
        }
        // spawner: 6 settimane per ripagarsi, stessi materiali all'ora
        for (Spawner.Tipo t : Spawner.Tipo.values()) {
            String k = "spawner." + t.name().toLowerCase(java.util.Locale.ROOT) + ".compra";
            double c = getConfig().contains(k) ? getConfig().getDouble(k) : Math.round(t.prezzo * MOLT_SPAWNER);
            getConfig().set(k, (long) Math.round(c * 3.682));
        }
        // prezzi decisi (finali, tassa 10% compresa)
        metti("ender_chest", 7_000, null, "combattimento");
        metti("elytra", 320_000_000, 80_000_000.0, "combattimento");
        metti("mace", 23_000_000, 10_000_000.0, "combattimento");
        metti("respawn_anchor", 3_000_000 / 64.0, 11_000.0, "combattimento");
        metti("glowstone", 1_000_000 / 64.0, 3_500.0, "combattimento");
        metti("iron_block", 1_000_000 / 64.0, null, "materiali");
        metti("netherite_ingot", 500_000, 15_000.0, "materiali");
        metti("netherite_upgrade_smithing_template", 300_000, 30_000.0, "materiali");
        metti("apple", 150, 2.0, "cibo");
        metti("carrot", 100, 10.0, "cibo");
        metti("sponge", 100_000, 50_000.0, "varie");
        // secchi: 1 stack di blocchi di ferro = 1m -> 3 lingotti = 5.2k. Secchio pieno venduto = +60%
        metti("water_bucket", 10_000, 9_259.0, "varie");
        metti("lava_bucket", 10_000, 9_259.0, "varie");
        if (getConfig().contains("speciali.shard_3x3")) getConfig().set("speciali.shard_3x3.compra", baseDa(32_000_000));
        if (getConfig().contains("speciali.shard_5x5")) getConfig().set("speciali.shard_5x5.compra", baseDa(120_000_000));
        if (getConfig().contains("speciali.pozione_speed")) {
            getConfig().set("speciali.pozione_speed.compra", baseDa(2_000_000));
            getConfig().set("speciali.pozione_speed.vendi", 700_000);
            getConfig().set("speciali.pozione_speed.nome-oggetto", "Pozione di Speed");
        }
        if (getConfig().contains("speciali.pozione_haste")) getConfig().set("speciali.pozione_haste.compra", baseDa(13_000_000));
        getConfig().set("versione-config", 14);
        saveConfig();
        getLogger().info("Negozio v14: " + x10 + " oggetti x10, " + mat + " materiali x6, spawner 6 settimane, prezzi nuovi.");
    }

    // v15: jukebox a 100k
    private void aggiornaConfig15() {
        if (getConfig().getInt("versione-config") >= 15) return;
        metti("jukebox", 100_000, 5_000.0, "varie");
        getConfig().set("versione-config", 15);
        saveConfig();
    }

    // v16: shulker a 10k nel pvp
    private void aggiornaConfig16() {
        if (getConfig().getInt("versione-config") >= 16) return;
        metti("shulker_box", 10_000, null, "combattimento");
        getConfig().set("versione-config", 16);
        saveConfig();
    }

    // v17: prezzi nuovi e blaze rod nel pvp
    private void aggiornaConfig17() {
        if (getConfig().getInt("versione-config") >= 17) return;
        metti("dried_kelp_block", 1_000_000.0 / 64, null, "farm");
        metti("totem_of_undying", 12_000, null, "combattimento");
        metti("golden_apple", 1_000_000.0 / 64, null, "cibo");
        double wc = getConfig().getDouble("oggetti.wind_charge.compra");
        metti("blaze_rod", conTassa(wc > 0 ? wc * 4 : 2_000), null, "combattimento");
        ConfigurationSection sez = getConfig().getConfigurationSection("oggetti");
        if (sez != null) for (String k : sez.getKeys(false))
            if ("varie".equalsIgnoreCase(sez.getString(k + ".categoria"))) getConfig().set("oggetti." + k + ".categoria", null);
        getConfig().set("versione-config", 17);
        saveConfig();
    }

    // v18: Puff nel negozio (100k finale)
    private void aggiornaConfig18() {
        if (getConfig().getInt("versione-config") >= 18) return;
        getConfig().set("speciali.puff.icona", "white_candle");
        getConfig().set("speciali.puff.nome", "&f&lPuff");
        getConfig().set("speciali.puff.descrizione", java.util.Arrays.asList("&7Click destro per fare un tiro", "&7Fumo bianco realistico", "&f600 utilizzi"));
        getConfig().set("speciali.puff.compra", baseDa(100_000));
        getConfig().set("speciali.puff.comando", "negozio:puff give {player}");
        getConfig().set("speciali.puff.console", true);
        getConfig().set("versione-config", 18);
        saveConfig();
    }

    // v19: netherite a 3.3m il lingotto (blocco, frammento e detrito in proporzione)
    private void aggiornaConfig19() {
        if (getConfig().getInt("versione-config") >= 19) return;
        metti("netherite_ingot", 3_300_000, 2_000_000.0, "materiali");
        if (getConfig().contains("oggetti.netherite_block")) metti("netherite_block", 29_700_000, null, null);
        for (String s : new String[] {"netherite_scrap", "ancient_debris"})
            if (getConfig().contains("oggetti." + s)) metti(s, 825_000, null, null);
        // quanto riceve davvero chi vende (tassa gia tolta): vale al posto della regola dell'80%
        getConfig().set("vendita-fissa.netherite_ingot", 2_000_000);
        getConfig().set("vendita-fissa.netherite_block", 18_000_000);
        getConfig().set("vendita-fissa.netherite_scrap", 500_000);
        getConfig().set("vendita-fissa.ancient_debris", 500_000);
        getConfig().set("versione-config", 19);
        saveConfig();
    }

    // v20: Shard Axe (5m) e tronchi a 10k (chi vende prende 8k): il legno fa guadagnare
    private void aggiornaConfig20() {
        if (getConfig().getInt("versione-config") >= 20) return;
        getConfig().set("speciali.shard_axe.icona", "netherite_axe");
        getConfig().set("speciali.shard_axe.nome", "&d&lShard Axe");
        getConfig().set("speciali.shard_axe.descrizione", java.util.Arrays.asList("&7Taglia &dtutto l'albero &7con un colpo", "&7Efficienza 5, Unbreaking 3, Mending", "&7Dura &d3 giorni&7, poi si distrugge"));
        getConfig().set("speciali.shard_axe.compra", baseDa(5_000_000));
        getConfig().set("speciali.shard_axe.comando", "shardpickaxe give {player} axe");
        getConfig().set("speciali.shard_axe.console", true);
        for (String w : new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "crimson", "warped"}) {
            boolean nether = w.equals("crimson") || w.equals("warped");
            for (String k : new String[]{w + (nether ? "_stem" : "_log"), w + (nether ? "_hyphae" : "_wood")}) {
                metti(k, 10_000, null, "legno");
                metti("stripped_" + k, 10_000, null, "legno");
            }
        }
        getConfig().set("versione-config", 20);
        saveConfig();
        getLogger().info("Negozio v20: Shard Axe a 5m, tronchi a 10k.");
    }

    // v21: alberi giganti (4 alberelli): il tronco si vende a 8k lo STACK, e in proporzione tutto quello che ci si crafta
    private void aggiornaConfig21() {
        if (getConfig().getInt("versione-config") >= 21) return;
        double log = 8_000.0 / 64, asse = log / 4; // soldi veri che riceve chi vende, tassa gia tolta
        for (String w : new String[]{"spruce", "jungle", "dark_oak", "pale_oak"}) {
            for (String k : new String[]{w + "_log", w + "_wood", "stripped_" + w + "_log", "stripped_" + w + "_wood"}) {
                metti(k, 1_650, null, "legno"); // comprarlo costa come prima
                getConfig().set("vendita-fissa." + k, log);
            }
            getConfig().set("vendita-fissa." + w + "_planks", asse);
            getConfig().set("vendita-fissa." + w + "_stairs", asse * 1.5);
            getConfig().set("vendita-fissa." + w + "_slab", asse / 2);
            getConfig().set("vendita-fissa." + w + "_fence", asse * 5 / 3);
            getConfig().set("vendita-fissa." + w + "_fence_gate", asse * 4);
        }
        getConfig().set("versione-config", 21);
        saveConfig();
        getLogger().info("Negozio v21: legno degli alberi giganti a 8k lo stack.");
    }

    /** quanto si paga davvero uno spawner nel negozio (tasse comprese) */
    double prezzoSpawnerPagato(Spawner.Tipo t) {
        String k = "spawner." + t.name().toLowerCase(java.util.Locale.ROOT) + ".compra";
        return conTassa(getConfig().contains(k) ? getConfig().getDouble(k) : Math.round(t.prezzo * MOLT_SPAWNER));
    }

    // Aggiorna da solo un config.yml vecchio (versione 1) aggiungendo il totem.
    // Lo fa una volta sola: se poi togli il totem a mano, non torna.
    private void aggiornaConfig() {
        aggiornaConfig5();
        aggiornaConfig6();
        aggiornaConfig7();
        aggiornaConfig8();
        aggiornaConfig9();
        aggiornaConfig10();
        aggiornaConfig11();
        aggiornaConfig12();
        aggiornaConfig13();
        aggiornaConfig14();
        aggiornaConfig15();
        aggiornaConfig16();
        aggiornaConfig17();
        aggiornaConfig18();
        aggiornaConfig19();
        aggiornaConfig20();
        aggiornaConfig21();
    }

    /** tutti i libri incantati, ogni livello: {id, nome, livello max, prezzo del livello max, sacro} */
    private static final Object[][] LIBRI = {
        {"mending","Mending",1,100000,true},{"silk_touch","Silk Touch",1,60000,true},{"fortune","Fortune",3,75000,true},
        {"looting","Looting",3,60000,true},{"sharpness","Sharpness",5,60000,true},{"protection","Protection",4,60000,true},
        {"efficiency","Efficiency",5,50000,true},{"unbreaking","Unbreaking",3,50000,true},{"infinity","Infinity",1,50000,true},
        {"swift_sneak","Swift Sneak",3,60000,true},{"wind_burst","Wind Burst",3,60000,true},{"breach","Breach",4,50000,true},
        {"density","Density",5,40000,true},
        {"feather_falling","Feather Falling",4,30000,false},{"blast_protection","Blast Protection",4,30000,false},
        {"fire_protection","Fire Protection",4,20000,false},{"projectile_protection","Projectile Protection",4,25000,false},
        {"respiration","Respiration",3,15000,false},{"aqua_affinity","Aqua Affinity",1,10000,false},{"thorns","Thorns",3,25000,false},
        {"depth_strider","Depth Strider",3,20000,false},{"frost_walker","Frost Walker",2,20000,false},{"soul_speed","Soul Speed",3,30000,false},
        {"smite","Smite",5,20000,false},{"bane_of_arthropods","Bane of Arthropods",5,15000,false},{"knockback","Knockback",2,15000,false},
        {"fire_aspect","Fire Aspect",2,30000,false},{"sweeping_edge","Sweeping Edge",3,20000,false},{"power","Power",5,35000,false},
        {"punch","Punch",2,15000,false},{"flame","Flame",1,20000,false},{"luck_of_the_sea","Luck of the Sea",3,15000,false},
        {"lure","Lure",3,15000,false},{"loyalty","Loyalty",3,25000,false},{"impaling","Impaling",5,20000,false},
        {"riptide","Riptide",3,30000,false},{"channeling","Channeling",1,30000,false},{"multishot","Multishot",1,25000,false},
        {"quick_charge","Quick Charge",3,20000,false},{"piercing","Piercing",4,15000,false},{"lunge","Lunge",3,25000,false},
        {"binding_curse","Curse of Binding",1,10000,false},{"vanishing_curse","Curse of Vanishing",1,10000,false},
    };
    private static final String[] ROMANI = {"", "I", "II", "III", "IV", "V"};

    /** crea i libri (prezzo del livello max modificabile in config: prezzi-libri.<id>) */
    private int caricaLibri(int i) {
        if ("false".equalsIgnoreCase(String.valueOf(getConfig().getString("libri-tutti")))) return i;
        for (Object[] l : LIBRI) {
            String id = (String) l[0], nome = (String) l[1];
            int max = (Integer) l[2]; boolean sacro = (Boolean) l[4];
            double prezzoMax = (getConfig().contains("prezzi-libri." + id) ? getConfig().getDouble("prezzi-libri." + id) : ((Integer) l[3]).doubleValue()) * MOLT_ALTRI;
            for (int lv = 1; lv <= max; lv++) {
                double p = max == 1 ? prezzoMax : Math.max(3000, Math.round(prezzoMax * Math.pow((double) lv / max, 1.3) / 1000.0) * 1000.0);
                Offerta o = new Offerta(Material.matchMaterial("enchanted_book"), conTassa(p), -1, i++);
                o.comando = "minecraft:give {player} minecraft:enchanted_book[minecraft:stored_enchantments={\"minecraft:" + id + "\":" + lv + "}] 1";
                o.console = true;
                o.libroId = id; o.libroLv = lv;
                o.rimborso = Math.round(o.compra * RIMBORSO * 100) / 100.0;
                o.nome = (sacro ? "§6§l" : "§d") + nome + (max > 1 ? " " + ROMANI[lv] : "");
                if (sacro && lv == max) o.descrizione.add("§eLibro sacro");
                o.descrizione.add("§7Libro incantato" + (max > 1 ? " §8(livello " + lv + " su " + max + ")" : ""));
                o.categoria = "libri";
                offerte.add(o);
            }
        }
        return i;
    }

    // v10: Mini Orbital nel negozio
    private void aggiornaConfig10() {
        if (getConfig().getInt("versione-config") >= 10) return;
        if (!getConfig().contains("speciali.orbital_mini")) {
            getConfig().set("speciali.orbital_mini.icona", "fishing_rod");
            getConfig().set("speciali.orbital_mini.nome", "&6&lMini Orbital");
            getConfig().set("speciali.orbital_mini.descrizione", java.util.Arrays.asList("&7Mira un blocco e usa la canna:", "&7arrivano subito &68 TNT&7 sul punto", "&8Un solo utilizzo"));
            getConfig().set("speciali.orbital_mini.compra", 200000);
            getConfig().set("speciali.orbital_mini.comando", "orbital give {player} mini");
            getConfig().set("speciali.orbital_mini.console", true);
        }
        getConfig().set("versione-config", 10);
        saveConfig();
        getLogger().info("Mini Orbital aggiunto al negozio.");
    }

    // v9: Sell Axe nel negozio + shard 3x3 in netherite
    private void aggiornaConfig9() {
        if (getConfig().getInt("versione-config") >= 9) return;
        if ("diamond_pickaxe".equalsIgnoreCase(getConfig().getString("speciali.shard_3x3.icona")))
            getConfig().set("speciali.shard_3x3.icona", "netherite_pickaxe");
        if (!getConfig().contains("speciali.sellaxe")) {
            getConfig().set("speciali.sellaxe.icona", "netherite_axe");
            getConfig().set("speciali.sellaxe.nome", "&6&lSell Axe");
            getConfig().set("speciali.sellaxe.descrizione", java.util.Arrays.asList("&7Rompi una chest: vende tutto dentro", "&7La chest non si rompe", "&7Dura &61 giorno&7, poi si distrugge"));
            getConfig().set("speciali.sellaxe.compra", 10000);
            getConfig().set("speciali.sellaxe.comando", "negozio:sellaxe give {player}");
            getConfig().set("speciali.sellaxe.console", true);
        }
        getConfig().set("versione-config", 9);
        saveConfig();
        getLogger().info("Sell Axe aggiunta al negozio.");
    }

    // v8: prezzi shop più alti (solo se il prezzo è ancora quello vecchio di default)
    private void aggiornaConfig8() {
        if (getConfig().getInt("versione-config") >= 8) return;
        Object[][] nuovi = {
            {"oggetti.end_crystal", 100, 250}, {"oggetti.obsidian", 80, 150}, {"oggetti.ender_pearl", 50, 120},
            {"oggetti.golden_apple", 100, 250}, {"oggetti.totem_of_undying", 400, 1500}, {"oggetti.cobweb", 200, 300},
            {"oggetti.firework_rocket", 200, 250}, {"oggetti.mace", 150000, 250000}, {"oggetti.golden_carrot", 100, 150},
            {"oggetti.cooked_beef", 20, 40}, {"oggetti.ender_chest", 200, 500},
            {"oggetti.redstone_block", 45, 90}, {"oggetti.repeater", 30, 60}, {"oggetti.comparator", 60, 120},
            {"oggetti.tripwire_hook", 20, 40}, {"oggetti.heavy_weighted_pressure_plate", 30, 60},
            {"oggetti.piston", 80, 150}, {"oggetti.sticky_piston", 120, 250}, {"oggetti.observer", 80, 150},
            {"oggetti.dispenser", 80, 160}, {"oggetti.dropper", 60, 120}, {"oggetti.hopper", 200, 400},
            {"oggetti.crafter", 300, 600}, {"oggetti.daylight_detector", 60, 120}, {"oggetti.target", 40, 80},
            {"oggetti.redstone_lamp", 50, 100}, {"oggetti.note_block", 20, 40}, {"oggetti.slime_block", 150, 300},
            {"oggetti.honey_block", 150, 300}, {"oggetti.tnt", 200, 400}, {"oggetti.powered_rail", 40, 80},
            {"oggetti.detector_rail", 30, 60}, {"oggetti.activator_rail", 30, 60}, {"oggetti.minecart", 50, 100},
            {"oggetti.hopper_minecart", 250, 500}, {"oggetti.trapped_chest", 30, 60}, {"oggetti.iron_door", 40, 80},
            {"oggetti.iron_trapdoor", 40, 80}, {"oggetti.lectern", 50, 100}, {"oggetti.lightning_rod", 30, 60},
            {"oggetti.sculk_sensor", 150, 300}, {"oggetti.calibrated_sculk_sensor", 200, 400},
            {"speciali.shard_3x3", 25000, 50000}, {"speciali.shard_5x5", 50000, 100000}, {"speciali.pozione_haste", 10000, 20000},
        };
        int cambiati = 0;
        for (Object[] n : nuovi) {
            String k = n[0] + ".compra";
            if (!getConfig().contains(k)) continue;
            if (Math.abs(getConfig().getDouble(k) - ((Integer) n[1])) < 0.001) { getConfig().set(k, n[2]); cambiati++; }
        }
        getConfig().set("versione-config", 8);
        saveConfig();
        getLogger().info("Negozio aggiornato: " + cambiati + " prezzi più alti.");
    }

    private void aggiornaConfig7() {
        if (getConfig().getInt("versione-config") >= 7) return;
        for (Spawner.Tipo t : Spawner.Tipo.values()) {
            String k = "spawner." + t.name().toLowerCase(java.util.Locale.ROOT) + ".compra";
            getConfig().set(k, Math.round(t.prezzo * 1.35));
        }
        getConfig().set("versione-config", 7);
        saveConfig();
        getLogger().info("Negozio aggiornato: prezzi spawner +35%.");
    }

    private void aggiornaConfig6() {
        if (getConfig().getInt("versione-config") >= 6) return;
        for (Object[] r : REDSTONE) {
            String k = "oggetti." + r[0];
            if (getConfig().contains(k)) continue;
            getConfig().set(k + ".compra", r[1]);
            getConfig().set(k + ".vendi", -1);
            getConfig().set(k + ".categoria", "redstone");
        }
        for (String sp : new String[]{"shard_3x3", "shard_5x5"}) {
            List<String> d = getConfig().getStringList("speciali." + sp + ".descrizione");
            List<String> nuova = new ArrayList<>();
            for (String x : d) nuova.add(x.replace("24 ore", "3 giorni"));
            if (!nuova.isEmpty()) getConfig().set("speciali." + sp + ".descrizione", nuova);
        }
        for (Spawner.Tipo t : Spawner.Tipo.values())
            if (!getConfig().contains("spawner." + t.name().toLowerCase(java.util.Locale.ROOT)))
                getConfig().set("spawner." + t.name().toLowerCase(java.util.Locale.ROOT) + ".compra", t.prezzo);
        getConfig().set("versione-config", 6);
        saveConfig();
        getLogger().info("Negozio aggiornato: categorie, redstone e spawner.");
    }

    private void aggiornaConfig5() {
        int v = getConfig().getInt("versione-config");
        if (v >= 5) return;
        if (v >= 3) {
            aggiungiPiccone();
            getConfig().set("versione-config", 5);
            saveConfig();
            return;
        }
        if (v < 2 && !getConfig().contains("oggetti.totem_of_undying")) {
            getConfig().set("oggetti.totem_of_undying.compra", 400);
            getConfig().set("oggetti.totem_of_undying.vendi", 100);
            getLogger().info("Aggiunto il totem al negozio.");
        }
        if (!getConfig().contains("oggetti.firework_rocket")) {
            getConfig().set("oggetti.firework_rocket.compra", 200);
            getConfig().set("oggetti.firework_rocket.vendi", 20);
            getLogger().info("Aggiunti i fuochi d'artificio al negozio.");
        }
        aggiungiPiccone();
        getConfig().set("versione-config", 5);
        saveConfig();
    }

    private void aggiungiPiccone() {
        getConfig().set("speciali.piccone_3x3", null); // vecchio piccone del plugin Pickaxe3x3
        if (!getConfig().contains("speciali.shard_3x3")) {
            getConfig().set("speciali.shard_3x3.icona", "netherite_pickaxe");
            getConfig().set("speciali.shard_3x3.nome", "&d&lShard Pickaxe 3x3");
            getConfig().set("speciali.shard_3x3.descrizione", java.util.Arrays.asList("&7Scava 3x3 blocchi alla volta", "&7Dura &d24 ore&7, poi si distrugge"));
            getConfig().set("speciali.shard_3x3.compra", 25000);
            getConfig().set("speciali.shard_3x3.comando", "shardpickaxe give {player} 3");
            getConfig().set("speciali.shard_3x3.console", true);
        }
        if (!getConfig().contains("speciali.shard_5x5")) {
            getConfig().set("speciali.shard_5x5.icona", "netherite_pickaxe");
            getConfig().set("speciali.shard_5x5.nome", "&d&lShard Pickaxe 5x5");
            getConfig().set("speciali.shard_5x5.descrizione", java.util.Arrays.asList("&7Scava 5x5 blocchi alla volta", "&7Dura &d24 ore&7, poi si distrugge"));
            getConfig().set("speciali.shard_5x5.compra", 50000);
            getConfig().set("speciali.shard_5x5.comando", "shardpickaxe give {player} 5");
            getConfig().set("speciali.shard_5x5.console", true);
        }
        getLogger().info("Shard Pickaxe 3x3 e 5x5 aggiunti al negozio.");
    }

    private void carica() {
        offerte.clear();
        String t = getConfig().getString("titolo");
        titolo = t == null ? "Negozio" : t.replace('&', '§');
        ConfigurationSection sez = getConfig().getConfigurationSection("oggetti");
        if (sez == null) return;
        int i = 0;
        for (String nome : sez.getKeys(false)) {
            Material m = Material.matchMaterial(nome);
            if (m == null) {
                getLogger().warning("Oggetto sconosciuto nel config: " + nome);
                continue;
            }
            // menu compatto: 9 oggetti per riga, senza bordo
            int slot = i;
            Offerta o = new Offerta(m, conTassa(sez.getDouble(nome + ".compra")), sez.getDouble(nome + ".vendi"), slot);
            o.rimborso = Math.round(o.compra * RIMBORSO * 100) / 100.0;
            String cat = sez.getString(nome + ".categoria");
            o.categoria = cat != null && !cat.equalsIgnoreCase("varie") ? cat.toLowerCase(java.util.Locale.ROOT) : catDefault(m.name().toLowerCase(java.util.Locale.ROOT));
            offerte.add(o);
            i++;
        }
        ConfigurationSection spec = getConfig().getConfigurationSection("speciali");
        if (spec != null) for (String chiave : spec.getKeys(false)) {
            if (chiave.startsWith("libro_")) continue; // i libri li crea caricaLibri()
            Material m = Material.matchMaterial(String.valueOf(spec.getString(chiave + ".icona")));
            String cmd = spec.getString(chiave + ".comando");
            if (m == null || cmd == null) { getLogger().warning("Oggetto speciale non valido: " + chiave); continue; }
            int slot = i;
            double vSpec = spec.contains(chiave + ".vendi") ? spec.getDouble(chiave + ".vendi") : -1;
            Offerta o = new Offerta(m, conTassa(spec.getDouble(chiave + ".compra")), vSpec, slot);
            o.nomeOggetto = spec.getString(chiave + ".nome-oggetto");
            if (vSpec > 0 && o.nomeOggetto != null) o.rimborso = netto(vSpec);
            o.comando = cmd.startsWith("/") ? cmd.substring(1) : cmd;
            o.permesso = spec.getString(chiave + ".permesso");
            o.console = "true".equalsIgnoreCase(String.valueOf(spec.getString(chiave + ".console")));
            String n = spec.getString(chiave + ".nome");
            o.nome = n == null ? null : n.replace('&', '§');
            for (String r : spec.getStringList(chiave + ".descrizione")) o.descrizione.add(r.replace('&', '§'));
            String cat = spec.getString(chiave + ".categoria");
            o.categoria = cat != null && !cat.equalsIgnoreCase("varie") ? cat.toLowerCase(java.util.Locale.ROOT) : "speciali";
            offerte.add(o);
            i++;
        }
        i = caricaLibri(i);
        if (spawnerMgr != null) for (Spawner.Tipo tp : Spawner.Tipo.values()) {
            String k = "spawner." + tp.name().toLowerCase(java.util.Locale.ROOT);
            double prezzo = getConfig().contains(k + ".compra") ? getConfig().getDouble(k + ".compra") : Math.round(tp.prezzo * MOLT_SPAWNER);
            Offerta o = new Offerta(Material.SPAWNER, conTassa(prezzo), -1, i++);
            o.spawner = tp; o.categoria = "spawner";
            o.rimborso = Math.round(o.compra * RIMBORSO * 100) / 100.0;
            o.nome = "§d§lSpawner " + tp.nome;
            o.descrizione.add("§7Produce i drop da solo, anche se sei lontano.");
            o.descrizione.add("§7Si ripaga in circa §a6 settimane§7 di attivita (tasse incluse).");
            offerte.add(o);
        }
        // posizione di ogni oggetto dentro la sua categoria
        List<Offerta> ordinate = new ArrayList<>(offerte);
        Map<Offerta, Integer> pos0 = new HashMap<>();
        for (int k = 0; k < offerte.size(); k++) pos0.put(offerte.get(k), k);
        ordinate.sort((a, b) -> {
            int c = a.categoria.compareTo(b.categoria);
            if (c != 0) return c;
            if (ORDINATE.contains(a.categoria)) {
                String ka = (a.speciale() ? "0" : "1") + chiaveOrdine(a.material), kb = (b.speciale() ? "0" : "1") + chiaveOrdine(b.material);
                c = ka.compareTo(kb);
                if (c != 0) return c;
            }
            return Integer.compare(pos0.get(a), pos0.get(b));
        });
        Map<String, Integer> conta = new HashMap<>();
        for (Offerta o : ordinate) { int n = conta.getOrDefault(o.categoria, 0); o.slot = n; conta.put(o.categoria, n + 1); }
        caricaPrezziVendita();
        normali.clear();
        for (Offerta o : offerte) if (!o.speciale() && o.libroId == null) normali.putIfAbsent(o.material, o);
        prezziAuto = new Prezzi(this).calcola();
        prezziDrop = calcolaDrop();
        togliGiri();
        // click destro nel negozio: stesso prezzo di /sell (tassa tolta)
        for (Offerta o : offerte) if (!o.speciale() && o.libroId == null) {
            double v = valoreBase(o.material);
            o.rimborso = v > 0 ? netto(v) : -1;
        }
        righe = Math.min(6, Math.max(1, (i + 8) / 9));
    }

    private void caricaPrezziVendita() {
        prezziVendita.clear();
        File f = new File(getDataFolder(), "prezzi-vendita.yml");
        if (!f.exists()) saveResource("prezzi-vendita.yml", false);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        if (y.getInt("versione-prezzi") < 3) {
            // nuovi prezzi (farm stile DonutSMP): tengo una copia dei vecchi
            File vecchio = new File(getDataFolder(), "prezzi-vendita-vecchio.yml");
            if (vecchio.exists()) vecchio.delete();
            f.renameTo(vecchio);
            saveResource("prezzi-vendita.yml", true);
            y = YamlConfiguration.loadConfiguration(f);
            getLogger().info("Prezzi di vendita aggiornati (i vecchi sono in prezzi-vendita-vecchio.yml).");
        }
        ConfigurationSection sez = y.getConfigurationSection("prezzi");
        if (sez == null) return;
        for (String nome : sez.getKeys(false)) {
            Material m = Material.matchMaterial(nome);
            double v = sez.getDouble(nome);
            if (m != null && v > 0) prezziVendita.put(m, v);
        }
        getLogger().info("Prezzi di vendita caricati: " + prezziVendita.size() + " oggetti.");
    }

    /** soldi corti: 1.5k, 2.3m, 1b */
    static String soldi(double v) {
        double a = Math.abs(v);
        String s;
        if (a >= 999_995_000) s = corto(v / 1e9) + "b";
        else if (a >= 999_995) s = corto(v / 1e6) + "m";
        else if (a >= 1000) s = corto(v / 1e3) + "k";
        else s = v == Math.floor(v) ? String.valueOf((long) v) : String.format(java.util.Locale.ROOT, "%.2f", v);
        return s + "$";
    }
    private static String corto(double x) {
        String s = String.format(java.util.Locale.ROOT, "%.2f", x);
        if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }

    private static ItemStack bottone(Material m, String nome, List<String> lore) {
        ItemStack i = ItemStack.of(m);
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(nome);
        if (lore != null) meta.setLore(lore);
        i.setItemMeta(meta);
        return i;
    }

    private static final int[] POSTI_CAT = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};

    /** menu iniziale: le categorie */
    void apriShop(Player p) { apri(p); }

    /** effetto incantato (luccichio) senza incantesimi veri */
    static void luccica(ItemMeta m) {
        if (m == null) return;
        try { m.getClass().getMethod("setEnchantmentGlintOverride", Boolean.class).invoke(m, Boolean.TRUE); } catch (Throwable ignored) { }
    }

    private void apri(Player p) {
        MenuNegozio holder = new MenuNegozio();
        Inventory inv = Bukkit.createInventory(holder, 54, "§8§lSHOP");
        holder.inv = inv;
        ItemStack vetro = bottone(Material.matchMaterial("black_stained_glass_pane"), " ", null);
        ItemStack bordo = bottone(Material.matchMaterial("gray_stained_glass_pane"), " ", null);
        for (int k = 0; k < 54; k++) inv.setItem(k, (k < 9 || k >= 45 || k % 9 == 0 || k % 9 == 8) ? bordo : vetro);
        double soldi = 0;
        try { soldi = economy.getBalance(p); } catch (Throwable ignored) { }
        inv.setItem(4, bottone(Material.matchMaterial("gold_ingot"), "§6§lSaldo: §a" + soldi(soldi), null));
        int n = 0;
        for (String[] c : categorieVisibili()) {
            Material m = Material.matchMaterial(c[2]);
            int q = 0; for (Offerta o : offerte) if (o.categoria.equals(c[0])) q++;
            ItemStack ic = bottone(m == null ? Material.CHEST : m, c[1], java.util.List.of("§8" + q + " oggetti"));
            if ("libri".equals(c[0]) || "speciali".equals(c[0])) { ItemMeta im = ic.getItemMeta(); luccica(im); ic.setItemMeta(im); }
            inv.setItem(POSTI_CAT[n++], ic);
            if (n >= POSTI_CAT.length) break;
        }
        inv.setItem(48, bottone(Material.matchMaterial("hopper"), "§a§lVendi", null));
        inv.setItem(49, bottone(Material.matchMaterial("anvil"), "§b§lOggetti incantati", null));
        inv.setItem(50, bottone(Material.matchMaterial("shulker_box"), "§6§lKit", null));
        p.openInventory(inv);
    }

    private List<String[]> categorieVisibili() {
        List<String[]> out = new ArrayList<>();
        java.util.Set<String> note = new java.util.HashSet<>();
        for (String[] c : CATEGORIE) {
            note.add(c[0]);
            for (Offerta o : offerte) if (o.categoria.equals(c[0])) { out.add(c); break; }
        }
        // categorie nuove scritte a mano nel config
        for (Offerta o : offerte) if (note.add(o.categoria)) out.add(new String[]{o.categoria, "§f" + o.categoria.substring(0, 1).toUpperCase() + o.categoria.substring(1), "chest"});
        return out;
    }

    /** menu di una categoria: gli oggetti, e in basso a destra "Indietro" */
    private void apriCategoria(Player p, String cat) { apriCategoria(p, cat, 0); }

    private void apriCategoria(Player p, String cat, int pagina) {
        int n = 0;
        for (Offerta o : offerte) if (o.categoria.equals(cat)) n++;
        int pagine = Math.max(1, (n + 44) / 45);
        pagina = Math.max(0, Math.min(pagina, pagine - 1));
        int base = pagina * 45;
        int r = pagine > 1 ? 6 : Math.min(6, Math.max(2, (n + 8) / 9 + 1));
        String nomeCat = cat;
        for (String[] c : categorieVisibili()) if (c[0].equals(cat)) nomeCat = c[1];
        MenuNegozio holder = new MenuNegozio();
        holder.categoria = cat; holder.pagina = pagina;
        Inventory inv = Bukkit.createInventory(holder, r * 9, "§8§lSHOP §8» " + nomeCat.replaceAll("§.", "") + (pagine > 1 ? " (" + (pagina + 1) + "/" + pagine + ")" : ""));
        holder.inv = inv;
        ItemStack vetro = bottone(Material.matchMaterial("black_stained_glass_pane"), " ", null);
        for (int k = (r - 1) * 9; k < r * 9; k++) inv.setItem(k, vetro);
        inv.setItem((r - 1) * 9 + 4, bottone(Material.matchMaterial("oak_door"), "§c« Indietro", null));
        if (pagina > 0) inv.setItem((r - 1) * 9, bottone(Material.ARROW, "§e« Pagina prima", null));
        if (pagina < pagine - 1) inv.setItem(r * 9 - 1, bottone(Material.ARROW, "§ePagina dopo »", null));
        for (Offerta o : offerte) {
            if (!o.categoria.equals(cat) || o.slot < base || o.slot - base >= (r - 1) * 9) continue;
            ItemStack icona = ItemStack.of(o.material);
            ItemMeta meta = icona.getItemMeta();
            List<String> lore = new ArrayList<>();
            if (o.nome != null) meta.setDisplayName(o.nome);
            if (o.libroId != null || o.speciale() || o.material.name().equals("ENCHANTED_BOOK") || o.material.name().equals("ENCHANTED_GOLDEN_APPLE")) luccica(meta);
            lore.addAll(o.descrizione);
            if (o.compra >= 0) {
                int max = quantiStack(o);
                lore.add("§a" + soldi(o.compra) + (max > 1 ? " §8· x" + max + " " + soldi(o.compra * max) : ""));
            }
            if (o.rimborso > 0) lore.add("§7Vendi: §c" + soldi(o.rimborso));
            lore.add("§8" + (o.compra >= 0 ? "Sinistro compra" : "") + (o.compra >= 0 && o.rimborso > 0 ? " · " : "") + (o.rimborso > 0 ? "Destro vendi" : "") + " · Shift x" + quantiStack(o));
            meta.setLore(lore);
            icona.setItemMeta(meta);
            inv.setItem(o.slot - base, icona);
        }
        p.openInventory(inv);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("spawner")) return spawnerMgr.comando(sender, args);
        if (command.getName().equalsIgnoreCase("sellaxe")) return sellAxe.comando(sender, args);
        if (command.getName().equalsIgnoreCase("puff")) return puff.comando(sender, args);
        if (args.length == 1 && args[0].equalsIgnoreCase("reload") && command.getName().equalsIgnoreCase("shop")) {
            if (!sender.hasPermission("negozio.admin")) {
                sender.sendMessage("§cNon hai il permesso.");
                return true;
            }
            reloadConfig();
            carica();
            sender.sendMessage("§aNegozio ricaricato (" + offerte.size() + " oggetti).");
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("§cQuesto comando si può usare solo in gioco.");
            return true;
        }
        if (economy == null) {
            p.sendMessage("§cIl negozio non è disponibile: manca il plugin dei soldi.");
            return true;
        }
        if (command.getName().equalsIgnoreCase("order")) return ordini.comando(p, args);
        if (command.getName().equalsIgnoreCase("shopgui")) { shopGui.apri(p); return true; }
        if (command.getName().equalsIgnoreCase("kit")) { shopGui.apriKits(p); return true; }
        if (command.getName().equalsIgnoreCase("worth")) {
            ItemStack h = p.getInventory().getItemInMainHand();
            if (h == null || h.getType() == Material.AIR) { p.sendMessage("§7Tieni in mano un oggetto per vedere quanto vale."); return true; }
            double v = prezzoVendita(h);
            if (v <= 0) { p.sendMessage("§cQuesto oggetto non si può vendere."); return true; }
            p.sendMessage("§d✦ §f" + Ordini.nome(h.getType()) + "§7: §a" + soldi(netto(v)) + " §7l'uno, §a" + soldi(netto(v) * h.getAmount()) + " §7per " + h.getAmount() + " (tassa " + TASSA_TXT + " già tolta). Vendi con §f/sell§7.");
            return true;
        }
        if (command.getName().equalsIgnoreCase("sell")) { apriVendita(p); return true; }
        apri(p);
        return true;
    }

    void apriVendita(Player p) {
        MenuVendita h = new MenuVendita();
        Inventory inv = Bukkit.createInventory(h, 54, "§8Vendi");
        h.inv = inv;
        p.openInventory(inv);
        p.sendMessage("§7Metti gli oggetti e chiudi il menu per venderli.");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("order") && ordini != null) return ordini.suggerimenti(args);
        return new ArrayList<>();
    }

    // Mentre metti oggetti in /sell ti mostro quanto vale tutto (sopra la hotbar)
    private void totaleVendita(Player p, Inventory inv) {
        Bukkit.getScheduler().runTask(this, () -> {
            double tot = 0;
            for (ItemStack s : inv.getContents()) {
                if (s == null || s.getType() == Material.AIR) continue;
                if (eShulker(s) && economy != null) { double[] r = vendiShulker(s, false); if (r[1] > 0) { tot += r[0] * s.getAmount(); continue; } }
                double v = economy == null ? -1 : prezzoVendita(s);
                if (v > 0) tot += v * s.getAmount();
            }
            try { p.sendActionBar(net.kyori.adventure.text.Component.text("§7Valore: §a" + soldi(netto(tot)) + " §7(tassa " + TASSA_TXT + ")")); } catch (Throwable ignored) { }
        });
    }

    @EventHandler
    public void onClickVendita(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof MenuVendita && event.getWhoClicked() instanceof Player p)
            totaleVendita(p, event.getInventory());
    }

    @EventHandler
    public void onDragVendita(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuVendita && event.getWhoClicked() instanceof Player p)
            totaleVendita(p, event.getInventory());
    }

    // ===== TASSA 10%: 5% a Mattix4382, 5% a _D4NYY_ =====
    static final double TASSA = 0.10;
    static final String TASSA_TXT = "10%";
    static final String[] TASSA_A = {"Mattix4382", "_D4NYY_"};
    static double conTassa(double base) { return base < 0 ? base : Math.round(base * (1 + TASSA) * 100) / 100.0; }
    /** parte di tassa dentro un prezzo d'acquisto già tassato */
    static double tassaDentro(double prezzoTassato) { return prezzoTassato * TASSA / (1 + TASSA); }
    /** soldi che il giocatore riceve vendendo (lordo - tassa) */
    static double netto(double lordo) { return lordo * (1 - TASSA); }
    Economy economiaPay() { return economy; }
    void pagaTassa(double tassa) {
        if (economy == null || tassa <= 0) return;
        for (String n : TASSA_A) {
            try { economy.depositPlayer(Bukkit.getOfflinePlayer(n), tassa / TASSA_A.length); } catch (Throwable ignored) { }
        }
    }

    double prezzoVenditaMateriale(Material m) { return valoreBase(m); }

    Map<Material, Double> prezziAuto = new HashMap<>();
    Map<Material, Double> prezziFile() { return prezziVendita; }

    /** prezzo di vendita fissato nel config (vendi) per gli oggetti del negozio, -1 se non c'e */
    private final Map<Material, Offerta> normali = new HashMap<>();
    double vendiConfig(Material m) {
        Offerta o = normali.get(m);
        return o == null ? -1 : o.vendi;
    }
    /** prezzo di compra (tassa compresa) di un oggetto normale del negozio, -1 se non si compra */
    double compraNegozio(Material m) {
        Offerta o = normali.get(m);
        return o == null ? -1 : o.compra;
    }
    List<Material> materialiNegozio() {
        List<Material> l = new ArrayList<>();
        for (Offerta o : offerte) if (!o.speciale() && o.libroId == null) l.add(o.material);
        return l;
    }

    /** valore di 1 pezzo normale (lordo, prima della tassa) */
    /** rivendendo prendi l'80% di quanto costa comprarlo (gia tolta la tassa) */
    static final double RIVENDI = 0.80;
    static double daCompra(double compra) { return compra * RIVENDI / (1 - TASSA); }

    double valoreBase(Material m) {
        Double d = m == null ? null : prezziDrop.get(m);
        return d != null ? d : valoreVecchio(m);
    }

    /** drop degli spawner (e cose craftate con quelli): prezzo abbassato perche ne escono 50 volte di piu */
    private Map<Material, Double> prezziDrop = new HashMap<>();

    private Map<Material, Double> calcolaDrop() {
        Map<Material, Double> out = new HashMap<>();
        try {
            Map<String, Double> drop = new HashMap<>();
            for (Spawner.Tipo t : Spawner.Tipo.values()) for (String d : t.drop) drop.put(d, Spawner.valoreDrop(this, d));
            Map<String, List<CalcoloDrop.Ricetta>> ric = new HashMap<>();
            java.util.Iterator<org.bukkit.inventory.Recipe> it = Bukkit.recipeIterator();
            while (it.hasNext()) {
                org.bukkit.inventory.Recipe r = it.next();
                if (!(r instanceof org.bukkit.inventory.ShapedRecipe) && !(r instanceof org.bukkit.inventory.ShapelessRecipe)) continue;
                if (r.getResult() == null || r.getResult().getType().isAir()) continue;
                List<List<String>> slot = new ArrayList<>();
                for (List<Material> l : Prezzi.slot(r)) {
                    List<String> n = new ArrayList<>();
                    for (Material x : l) n.add(x.name().toLowerCase(java.util.Locale.ROOT));
                    slot.add(n);
                }
                ric.computeIfAbsent(r.getResult().getType().name().toLowerCase(java.util.Locale.ROOT), k -> new ArrayList<>())
                    .add(new CalcoloDrop.Ricetta(r.getResult().getAmount(), slot));
            }
            Map<String, Double> nuovi = new CalcoloDrop(drop, ric, n -> valoreVecchio(Material.matchMaterial(n))).calcola();
            for (Map.Entry<String, Double> e : nuovi.entrySet()) {
                Material m = Material.matchMaterial(e.getKey());
                if (m != null && e.getValue() < valoreVecchio(m)) out.put(m, e.getValue());
            }
            getLogger().info("Drop degli spawner x" + (int) CalcoloDrop.MOLT + ": prezzo di vendita abbassato per " + out.size() + " oggetti.");
        } catch (Throwable t) { getLogger().warning("Prezzi dei drop non calcolati: " + t); }
        return out;
    }

    /** compra -> lavora -> rivendi non deve mai far guadagnare (il jukebox resta come lo vuole il padrone) */
    private void togliGiri() {
        try {
            Map<String, Double> compra = new HashMap<>();
            for (Map.Entry<Material, Offerta> e : normali.entrySet()) if (e.getValue().compra > 0) compra.put(nomeDi(e.getKey()), e.getValue().compra);
            Map<String, List<CalcoloDrop.Ricetta>> ric = new HashMap<>();
            java.util.Iterator<org.bukkit.inventory.Recipe> it = Bukkit.recipeIterator();
            while (it.hasNext()) {
                org.bukkit.inventory.Recipe r = it.next();
                if (r.getResult() == null || r.getResult().getType().isAir()) continue;
                List<List<String>> slot = new ArrayList<>();
                List<List<Material>> mat = Prezzi.slot(r);
                if (mat.isEmpty()) mat = Prezzi.slotLavorati(r); // tagliapietre, fornace, tintura
                for (List<Material> l : mat) {
                    List<String> n = new ArrayList<>();
                    for (Material x : l) n.add(nomeDi(x));
                    slot.add(n);
                }
                if (!slot.isEmpty()) ric.computeIfAbsent(nomeDi(r.getResult().getType()), k -> new ArrayList<>()).add(new CalcoloDrop.Ricetta(r.getResult().getAmount(), slot));
            }
            for (String s : new String[] {"water_bucket", "lava_bucket"}) ric.computeIfAbsent(s, k -> new ArrayList<>()).add(new CalcoloDrop.Ricetta(1, List.of(List.of("bucket"))));
            int n = 0;
            for (Map.Entry<String, Double> e : SenzaGiri.costi(compra, ric).entrySet()) {
                Material m = Material.matchMaterial(e.getKey());
                if (m == null || e.getKey().equals("jukebox")) continue;
                double massimo = e.getValue() * SenzaGiri.MASSIMO / (1 - TASSA);
                if (valoreBase(m) > massimo) { prezziDrop.put(m, massimo); n++; }
            }
            getLogger().info("Prezzi di vendita abbassati per " + n + " oggetti: comprare, craftare e rivendere non fa guadagnare.");
        } catch (Throwable t) { getLogger().warning("Controllo dei giri di soldi non riuscito: " + t); }
    }

    private static String nomeDi(Material m) { return m.name().toLowerCase(java.util.Locale.ROOT); }

    /** salva prima in un file a parte e poi lo scambia: se il server si spegne a meta, quello vecchio resta */
    static void scrivi(File f, String testo) throws java.io.IOException {
        f.getAbsoluteFile().getParentFile().mkdirs();
        java.nio.file.Path tmp = new File(f.getPath() + ".tmp").toPath();
        java.nio.file.Files.writeString(tmp, testo, java.nio.charset.StandardCharsets.UTF_8);
        java.nio.file.Files.move(tmp, f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    }

    /** prezzo di vendita senza lo sconto dei drop */
    double valoreVecchio(Material m) {
        if (m == null) return -1;
        double fissa = getConfig().getDouble("vendita-fissa." + m.name().toLowerCase(java.util.Locale.ROOT));
        if (fissa > 0) return fissa / (1 - TASSA);
        double c = compraNegozio(m);
        if (c > 0) return daCompra(c);
        double v = vendiConfig(m);
        if (v > 0) return v;
        Double a = prezziAuto.get(m);
        if (a != null && a > 0) return a;
        Double f = prezziVendita.get(m);
        return f == null ? -1 : f;
    }

    private boolean haNomeOggetto(ItemStack x, Offerta o) {
        if (x == null || x.getType() != o.material) return false;
        ItemMeta m = x.getItemMeta();
        try { return m != null && m.hasItemName() && o.nomeOggetto.equals(m.getItemName()); } catch (Throwable t) { return false; }
    }

    /** prezzo di un libro del negozio (tassa compresa), -1 se non c'e */
    double prezzoLibro(String id, int lv) {
        for (Object[] l : LIBRI) {
            if (!l[0].equals(id)) continue;
            int max = (Integer) l[2];
            if (lv < 1) return 0;
            if (lv > max) lv = max;
            double prezzoMax = (getConfig().contains("prezzi-libri." + id) ? getConfig().getDouble("prezzi-libri." + id) : ((Integer) l[3]).doubleValue()) * MOLT_ALTRI;
            double p = max == 1 ? prezzoMax : Math.max(3000, Math.round(prezzoMax * Math.pow((double) lv / max, 1.3) / 1000.0) * 1000.0);
            return conTassa(p);
        }
        return -1;
    }
    static Object[][] libri() { return LIBRI; }

    /** valore in vendita di un incantesimo: 40% del libro nel negozio */
    double valoreIncantesimo(String id, int lv) {
        double p = prezzoLibro(id, lv);
        return p > 0 ? p * RIMBORSO : 0;
    }

    // Prezzo di vendita di un oggetto (lordo), oppure -1 se non si vende.
    // Oggetti con incantesimi valgono di piu, oggetti rovinati di meno.
    // Non si vendono: oggetti rinominati, con descrizione, di altri plugin, o contenitori pieni.
    double prezzoVendita(ItemStack s) {
        if (s == null || s.getType().isAir()) return -1;
        for (Offerta o : offerte) if (o.comando != null && o.nomeOggetto != null && o.vendi > 0 && haNomeOggetto(s, o)) return o.vendi;
        Material m = s.getType();
        if (eNormale(s, m)) return valoreBase(m);
        ItemMeta meta = s.getItemMeta();
        if (meta == null) return valoreBase(m);
        String n = m.name().toLowerCase(java.util.Locale.ROOT);
        if (n.contains("shulker_box")) {
            double[] r = vendiShulker(s, false);
            if (r[1] > 0) return -1; // piena: si vende quello che c'e dentro
            try { if (meta.hasDisplayName() || meta.hasLore()) return -1; } catch (Throwable t) { return -1; }
            double v = valoreBase(m);
            if (v <= 0) v = valoreBase(Material.matchMaterial("shulker_box"));
            return v;
        }
        if (n.contains("bundle")) return -1; // potrebbe esserci roba dentro
        try {
            if (meta.hasDisplayName() || meta.hasLore()) return -1;
            if (!meta.getPersistentDataContainer().isEmpty() && !comprato(meta)) return -1;
        } catch (Throwable t) { return -1; }
        double v = Math.max(0, valoreBase(m));
        boolean daShop = false;
        try {
            boolean ench = !meta.getEnchants().isEmpty();
            boolean trim = false;
            try { trim = meta.getClass().getMethod("getTrim").invoke(meta) != null; } catch (Throwable ignored) { }
            if ((ench || trim) && !(meta instanceof org.bukkit.inventory.meta.EnchantmentStorageMeta)) {
                double ps = shopGui.prezzoShop(s, comprato(meta), pagato(meta));
                if (ps > 0) { v = daCompra(ps); daShop = true; }
            }
        } catch (Throwable ignored) { }
        try {
            if (meta instanceof org.bukkit.inventory.meta.Damageable d && d.hasDamage() && m.getMaxDurability() > 0)
                v *= Math.max(0.1, 1 - d.getDamage() / (double) m.getMaxDurability());
        } catch (Throwable ignored) { }
        if (!daShop) try {
            for (Map.Entry<org.bukkit.enchantments.Enchantment, Integer> e : meta.getEnchants().entrySet())
                v += valoreIncantesimo(e.getKey().getKey().getKey(), e.getValue());
            if (meta instanceof org.bukkit.inventory.meta.EnchantmentStorageMeta em)
                for (Map.Entry<org.bukkit.enchantments.Enchantment, Integer> e : em.getStoredEnchants().entrySet())
                    v += valoreIncantesimo(e.getKey().getKey().getKey(), e.getValue());
        } catch (Throwable ignored) { }
        return v > 0 ? v : -1;
    }

    /** l'oggetto e' stato comprato da shopgui o kit */
    boolean comprato(ItemMeta meta) {
        try { return meta.getPersistentDataContainer().has(new org.bukkit.NamespacedKey(this, "shop"), org.bukkit.persistence.PersistentDataType.BYTE); }
        catch (Throwable t) { return false; }
    }

    /** com'era il pezzo quando e' stato comprato (null se non si sa) */
    String pagato(ItemMeta meta) {
        try { return meta.getPersistentDataContainer().get(new org.bukkit.NamespacedKey(this, "pagato"), org.bukkit.persistence.PersistentDataType.STRING); }
        catch (Throwable t) { return null; }
    }

    /** modo piu economico di avere un libro: comprarlo, oppure unirne due del livello sotto */
    double costoLibro(String id, int lv) {
        if (lv < 1) return 0;
        double p = Math.max(0, prezzoLibro(id, lv));
        return lv == 1 ? p : Math.min(p, 2 * costoLibro(id, lv - 1));
    }

    static boolean eShulker(ItemStack s) { return s != null && s.getType().name().endsWith("SHULKER_BOX"); }

    /** vende (o calcola) quello che c'e dentro una shulker: {soldi lordi, oggetti venduti}. Quello che non si vende resta dentro */
    double[] vendiShulker(ItemStack s, boolean applica) {
        double tot = 0; int n = 0;
        try {
            if (!(s.getItemMeta() instanceof org.bukkit.inventory.meta.BlockStateMeta bm)) return new double[]{0, 0};
            if (!(bm.getBlockState() instanceof org.bukkit.block.ShulkerBox sb)) return new double[]{0, 0};
            Inventory dentro = sb.getInventory();
            ItemStack[] c = dentro.getContents();
            for (int i = 0; i < c.length; i++) {
                ItemStack x = c[i];
                if (x == null || x.getType().isAir()) continue;
                double v = prezzoVendita(x);
                if (v <= 0) continue;
                tot += v * x.getAmount(); n += x.getAmount();
                if (applica) dentro.setItem(i, null);
            }
            if (applica && n > 0) { bm.setBlockState(sb); s.setItemMeta(bm); }
        } catch (Throwable t) { return new double[]{0, 0}; }
        return new double[]{tot, n};
    }

    // Confronta ignorando la grandezza dello stack (bigger-stack-size la cambia)
    static boolean eNormale(ItemStack s, Material m) {
        if (s == null || s.getType() != m) return false;
        ItemStack copia = s.clone();
        copia.setAmount(1);
        ItemMeta meta = copia.getItemMeta();
        if (meta != null && meta.hasMaxStackSize()) {
            meta.setMaxStackSize(null);
            copia.setItemMeta(meta);
        }
        return copia.isSimilar(ItemStack.of(m));
    }

    @EventHandler
    public void onChiudi(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuVendita)) return;
        if (!(event.getPlayer() instanceof Player p)) return;
        Inventory inv = event.getInventory();
        ItemStack[] cont = inv.getContents();
        double totale = 0;
        int venduti = 0;
        List<ItemStack> daRidare = new ArrayList<>();
        for (int i = 0; i < cont.length; i++) {
            ItemStack s = cont[i];
            if (s == null || s.getType() == Material.AIR) continue;
            if (eShulker(s) && economy != null) {
                double[] r = vendiShulker(s, true);
                if (r[1] > 0) { totale += r[0] * s.getAmount(); venduti += (int) r[1] * s.getAmount(); daRidare.add(s); inv.setItem(i, null); continue; }
            }
            double prezzo = economy == null ? -1 : prezzoVendita(s);
            if (prezzo > 0) {
                totale += prezzo * s.getAmount();
                venduti += s.getAmount();
            } else {
                daRidare.add(s);
            }
            inv.setItem(i, null);
        }
        if (totale > 0) {
            economy.depositPlayer(p, netto(totale));
            venduto(p, netto(totale));
            pagaTassa(totale - netto(totale));
            p.sendMessage("§aHai venduto §f" + venduti + " §aoggetti per §f" + soldi(netto(totale)) + "§a. §7(tassa " + TASSA_TXT + ")");
        }
        if (!daRidare.isEmpty()) {
            for (ItemStack s : daRidare) {
                for (ItemStack resto : p.getInventory().addItem(s).values()) {
                    p.getWorld().dropItemNaturally(p.getLocation(), resto);
                }
            }
            p.sendMessage("§eAlcuni oggetti non si possono vendere e ti sono stati ridati.");
        } else if (totale == 0) {
            p.sendMessage("§7Non hai venduto niente.");
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuNegozio)) return;
        int top = event.getInventory().getSize();
        for (int r : event.getRawSlots()) if (r < top) { event.setCancelled(true); return; }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuNegozio)) return;
        if (!(event.getWhoClicked() instanceof Player p)) { event.setCancelled(true); return; }
        MenuNegozio menu = (MenuNegozio) event.getInventory().getHolder();
        int raw = event.getRawSlot();
        int top = event.getInventory().getSize();
        if (raw >= top) {
            // il giocatore può spostare le sue cose, ma niente shift (finirebbe nel menu) e niente doppio click
            if (event.isShiftClick() || event.getClick() == org.bukkit.event.inventory.ClickType.DOUBLE_CLICK) event.setCancelled(true);
            return;
        }
        event.setCancelled(true); // nessuno può prendere o mettere oggetti nel menu
        if (raw < 0) return;
        if (menu.categoria == null) {
            int idx = -1;
            for (int k = 0; k < POSTI_CAT.length; k++) if (POSTI_CAT[k] == raw) idx = k;
            List<String[]> cats = categorieVisibili();
            if (idx >= 0 && idx < cats.size()) apriCategoria(p, cats.get(idx)[0]);
            else if (raw == 48) apriVendita(p);
            else if (raw == 49) shopGui.apri(p);
            else if (raw == 50) shopGui.apriKits(p);
            return;
        }
        int fondo = event.getInventory().getSize() - 9;
        if (raw == fondo + 4) { apri(p); return; }
        if (raw >= fondo) {
            if (raw == fondo && menu.pagina > 0) apriCategoria(p, menu.categoria, menu.pagina - 1);
            else if (raw == fondo + 8) apriCategoria(p, menu.categoria, menu.pagina + 1);
            return;
        }
        int pos = raw + menu.pagina * 45;
        Offerta o = null;
        for (Offerta x : offerte) if (x.categoria.equals(menu.categoria) && x.slot == pos) { o = x; break; }
        if (o == null) return;

        if (event.isLeftClick()) {
            compra(p, o, event.isShiftClick());
        } else if (event.isRightClick()) {
            vendi(p, o, event.isShiftClick());
        }
    }

    private static int quantiStack(Offerta o) {
        int m = o.material.getMaxStackSize();
        return m > 1 ? m : 64;
    }

    static final String GIVE = "minecraft:give ";

    /**
     * Fa quello che farebbe "minecraft:give nome oggetto[componenti] quanti", ma senza il comando:
     * /give lascia a terra un oggetto finto (solo per l'animazione) che non si puo' raccogliere.
     */
    static boolean consegna(Player p, String cmd) {
        String r = cmd.substring(GIVE.length());
        r = r.substring(r.indexOf(' ') + 1).trim();
        int n = 1, fine = r.lastIndexOf(' ');
        if (fine > 0 && r.substring(fine + 1).matches("\\d+")) { n = Integer.parseInt(r.substring(fine + 1)); r = r.substring(0, fine); }
        ItemStack base;
        try {
            Object fabbrica = Bukkit.class.getMethod("getItemFactory").invoke(null);
            base = (ItemStack) Class.forName("org.bukkit.inventory.ItemFactory").getMethod("createItemStack", String.class).invoke(fabbrica, r);
        } catch (Throwable t) {
            Throwable c = t.getCause() != null ? t.getCause() : t;
            java.util.logging.Logger.getLogger("Negozio").warning(" consegna diretta non riuscita, uso /give: " + c);
            return Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        }
        int max = Math.max(1, base.getMaxStackSize());
        for (int resta = n; resta > 0; resta -= max) {
            ItemStack x = base.clone();
            x.setAmount(Math.min(resta, max));
            daiODroppa(p, x);
        }
        return true;
    }

    // mette in inventario; quello che non ci sta lo droppa ai piedi
    static int daiODroppa(Player p, ItemStack s) {
        int droppati = 0;
        for (ItemStack resto : p.getInventory().addItem(s).values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), resto);
            droppati += resto.getAmount();
        }
        return droppati;
    }

    private void compra(Player p, Offerta o, boolean stack) {
        if (o.compra < 0) {
            p.sendMessage("§cQuesto oggetto non si può comprare.");
            return;
        }
        int quanti = stack ? quantiStack(o) : 1;
        double costo = o.compra * quanti;
        if (!economy.has(p, costo)) {
            p.sendMessage("§cNon hai abbastanza soldi. Ti servono §f" + soldi(costo) + "§c.");
            return;
        }
        if (!economy.withdrawPlayer(p, costo).transactionSuccess()) {
            p.sendMessage("§cPagamento non riuscito.");
            return;
        }
        if (o.spawner != null) {
            spawnerMgr.dai(p, o.spawner, quanti);
            pagaTassa(tassaDentro(costo));
            p.sendMessage("§aHai comprato §f" + quanti + " §d§lSpawner " + o.spawner.nome + " §aper §f" + soldi(costo) + "§a.");
            return;
        }
        if (o.speciale()) { compraSpeciale(p, o, quanti); return; }
        int droppati = 0;
        for (int r = quanti; r > 0; r -= o.material.getMaxStackSize())
            droppati += daiODroppa(p, ItemStack.of(o.material, Math.min(r, o.material.getMaxStackSize())));
        pagaTassa(tassaDentro(costo));
        p.sendMessage("§aHai comprato §f" + quanti + " §aoggetti per §f" + soldi(costo) + "§a."
                + (droppati > 0 ? " §e(inventario pieno: " + droppati + " droppati a terra)" : ""));
    }

    // L'oggetto lo dà un altro plugin: eseguo il suo comando per il giocatore,
    // dandogli il permesso solo per quell'istante. Se l'inventario è pieno il plugin lo droppa.
    private void compraSpeciale(Player p, Offerta o, int quanti) {
        int dati = 0;
        for (int i = 0; i < quanti; i++) {
            boolean pieno = p.getInventory().firstEmpty() == -1;
            int prima = pieni(p);
            org.bukkit.permissions.PermissionAttachment att = null;
            boolean ok;
            try {
                if (o.permesso != null && !o.permesso.isEmpty()) {
                    att = p.addAttachment(this);
                    att.setPermission(o.permesso, true);
                }
                String cmd = o.comando.replace("{player}", p.getName());
                ok = o.console ? (cmd.startsWith(GIVE) ? consegna(p, cmd) : Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd)) : Bukkit.dispatchCommand(p, cmd);
            } catch (Throwable t) {
                ok = false;
            } finally {
                if (att != null) try { p.removeAttachment(att); } catch (Throwable ignored) { }
            }
            if (!ok || (!pieno && pieni(p) <= prima)) break;
            dati++;
        }
        if (dati < quanti) economy.depositPlayer(p, o.compra * (quanti - dati));
        if (dati == 0) {
            p.sendMessage("§cNon è stato possibile darti l'oggetto. Ti ho ridato i soldi.");
            return;
        }
        pagaTassa(tassaDentro(o.compra * dati));
        p.sendMessage("§aHai comprato §f" + dati + "x " + (o.nome != null ? o.nome : "oggetto") + " §aper §f" + soldi(o.compra * dati) + "§a.");
    }

    private static int pieni(Player p) {
        int n = 0;
        for (ItemStack x : p.getInventory().getContents()) if (x != null && x.getType() != Material.AIR) n += x.getAmount(); // i pezzi, non gli slot: la Puff si impila
        return n;
    }

    /** vero se l'oggetto in mano e quello dell'offerta (normale, spawner o libro) */
    private boolean corrisponde(ItemStack x, Offerta o) {
        if (x == null) return false;
        if (o.spawner != null) return spawnerMgr != null && spawnerMgr.tipoDi(x) == o.spawner;
        if (o.libroId != null) return eLibro(x, o.libroId, o.libroLv);
        if (o.comando != null) return o.nomeOggetto != null && haNomeOggetto(x, o);
        return eNormale(x, o.material);
    }

    private static boolean eLibro(ItemStack x, String id, int lv) {
        if (x.getType() != Material.ENCHANTED_BOOK) return false;
        ItemMeta m = x.getItemMeta();
        if (!(m instanceof org.bukkit.inventory.meta.EnchantmentStorageMeta em)) return false;
        java.util.Map<org.bukkit.enchantments.Enchantment, Integer> st = em.getStoredEnchants();
        if (st.size() != 1) return false;
        for (java.util.Map.Entry<org.bukkit.enchantments.Enchantment, Integer> e : st.entrySet())
            return e.getKey().getKey().getKey().equals(id) && e.getValue() == lv;
        return false;
    }

    /** click destro nel negozio: rivendi e ricevi il 40% di quanto hai pagato (nessuna altra tassa) */
    private void vendi(Player p, Offerta o, boolean tutti) {
        if (o.rimborso <= 0) {
            p.sendMessage("§cQuesto oggetto speciale non si può rivendere.");
            return;
        }
        ItemStack[] cont = p.getInventory().getContents();
        int posseduti = 0;
        for (ItemStack x : cont) if (corrisponde(x, o)) posseduti += x.getAmount();
        if (posseduti == 0) {
            p.sendMessage("§cNon hai questo oggetto da rivendere.");
            return;
        }
        int daVendere = tutti ? posseduti : 1;
        int venduti = 0;
        for (int i = 0; i < cont.length && venduti < daVendere; i++) {
            ItemStack x = cont[i];
            if (!corrisponde(x, o)) continue;
            int prendi = Math.min(x.getAmount(), daVendere - venduti);
            venduti += prendi;
            if (prendi == x.getAmount()) p.getInventory().setItem(i, null);
            else { x.setAmount(x.getAmount() - prendi); p.getInventory().setItem(i, x); }
        }
        if (venduti <= 0) return;
        double guadagno = venduti * o.rimborso;
        economy.depositPlayer(p, guadagno);
        if (o.spawner == null && o.libroId == null) pagaTassa(guadagno / (1 - TASSA) * TASSA);
        p.sendMessage("§aHai rivenduto §f" + venduti + " §aoggetti e ricevi §f" + soldi(guadagno) + "§a.");
    }

    /** avvisa il plugin Missioni (se c'e') che il giocatore ha venduto */
    static void venduto(Player p, double soldi) {
        try {
            org.bukkit.plugin.Plugin m = Bukkit.getPluginManager().getPlugin("Missioni");
            if (m != null) m.getClass().getMethod("venduto", Player.class, double.class).invoke(m, p, soldi);
        } catch (Throwable ignored) { }
    }
}
