package it.duelli;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Costruisce la mappa di ogni duel.
 * Ogni mappa è un'isola sospesa nel cielo al tramonto, con un tema (colosseo, rovine, giardino giapponese,
 * fortezza del nether, end, deserto, isole nel cielo) scelto a caso tra quelli adatti al kit.
 */
public class Arena {

    /** quanto la mappa si allarga fuori dal bordo (decorazioni, mura, gradinate) */
    public static final int EXTRA = 12;

    enum Tema { COLOSSEO, ROVINE, GIAPPONE, NETHER, END, DESERTO }

    private final Duello d;
    private final World w;
    private final Random rnd = new Random();
    private final int r, cx, y, R;           // R = r + EXTRA
    private final int[][] alt;                // altezza del terreno (assoluta) per ogni colonna, anche fuori dal bordo
    private final Map<String, Material> cache = new HashMap<>();
    private final Map<String, BlockData> cacheData = new HashMap<>();

    public Arena(Duello d) {
        this.d = d; this.w = d.mondo; this.r = d.kit.raggio; this.cx = d.cx; this.y = d.y;
        this.R = r + EXTRA;
        this.alt = new int[2 * R + 1][2 * R + 1];
        for (int[] riga : alt) java.util.Arrays.fill(riga, Integer.MIN_VALUE);
    }

    // ================== BLOCCHI ==================

    /** variante di colori della mappa (null = normale): cambia i blocchi con quelli del tema */
    private Map<String, String> tinta;

    private String tinto(String n) {
        if (tinta == null) return n;
        String t = tinta.get(n);
        return t != null ? t : n;
    }

    private Material m(String n) {
        String k0 = tinto(n);
        return cache.computeIfAbsent(k0, k -> { Material x = Material.matchMaterial(k); return x != null ? x : Material.matchMaterial("stone"); });
    }

    private static Map<String, String> mappa(String... coppie) {
        Map<String, String> mp = new HashMap<>();
        for (int i = 0; i + 1 < coppie.length; i += 2) mp.put(coppie[i], coppie[i + 1]);
        return mp;
    }

    static final Map<String, String> NETHER = mappa(
        "stone_bricks", "nether_bricks", "mossy_stone_bricks", "red_nether_bricks", "cracked_stone_bricks", "cracked_nether_bricks",
        "chiseled_stone_bricks", "chiseled_nether_bricks", "stone_brick_wall", "nether_brick_wall", "stone_brick_stairs", "nether_brick_stairs",
        "stone_brick_slab", "nether_brick_slab", "polished_andesite", "polished_blackstone", "smooth_stone", "polished_blackstone_bricks",
        "stone", "blackstone", "andesite", "basalt", "cobblestone", "blackstone", "grass_block", "crimson_nylium", "moss_block", "warped_nylium",
        "podzol", "soul_soil", "dirt", "netherrack", "oak_log", "crimson_stem", "birch_log", "warped_stem", "spruce_log", "crimson_stem",
        "cherry_log", "crimson_stem", "oak_leaves", "nether_wart_block", "birch_leaves", "warped_wart_block", "spruce_leaves", "nether_wart_block",
        "cherry_leaves", "nether_wart_block", "lantern", "soul_lantern", "short_grass", "crimson_roots", "fern", "warped_roots",
        "dandelion", "crimson_fungus", "poppy", "crimson_fungus", "cornflower", "warped_fungus", "oxeye_daisy", "crimson_roots", "azure_bluet", "warped_roots",
        "quartz_block", "quartz_block", "sand", "soul_sand", "water", "lava", "smooth_quartz", "polished_blackstone", "quartz_bricks", "chiseled_polished_blackstone",
        "quartz_pillar", "basalt", "sea_lantern", "shroomlight");
    static final Map<String, String> INVERNO = mappa(
        "grass_block", "snow_block", "moss_block", "powder_snow", "podzol", "snow_block", "dirt", "dirt", "oak_log", "spruce_log", "birch_log", "spruce_log",
        "cherry_log", "spruce_log", "oak_leaves", "spruce_leaves", "birch_leaves", "spruce_leaves", "cherry_leaves", "spruce_leaves",
        "short_grass", "snow", "fern", "snow", "dandelion", "snow", "poppy", "sweet_berry_bush", "cornflower", "snow", "oxeye_daisy", "snow", "azure_bluet", "snow",
        "stone_bricks", "deepslate_bricks", "mossy_stone_bricks", "deepslate_tiles", "cracked_stone_bricks", "cracked_deepslate_bricks",
        "chiseled_stone_bricks", "chiseled_deepslate", "stone_brick_wall", "deepslate_brick_wall", "stone_brick_stairs", "deepslate_brick_stairs",
        "stone_brick_slab", "deepslate_brick_slab", "polished_andesite", "polished_diorite", "water", "ice", "sand", "snow_block", "red_concrete", "red_concrete");
    static final Map<String, String> END = mappa(
        "grass_block", "end_stone", "moss_block", "end_stone", "podzol", "end_stone", "dirt", "end_stone", "stone", "end_stone", "andesite", "end_stone",
        "cobblestone", "end_stone", "stone_bricks", "end_stone_bricks", "mossy_stone_bricks", "end_stone_bricks", "cracked_stone_bricks", "end_stone_bricks",
        "chiseled_stone_bricks", "purpur_pillar", "stone_brick_wall", "end_stone_brick_wall", "stone_brick_stairs", "end_stone_brick_stairs",
        "stone_brick_slab", "end_stone_brick_slab", "polished_andesite", "purpur_block", "smooth_stone", "purpur_block",
        "oak_log", "purpur_pillar", "birch_log", "purpur_pillar", "spruce_log", "purpur_pillar", "cherry_log", "purpur_pillar",
        "oak_leaves", "chorus_flower", "birch_leaves", "purple_stained_glass", "spruce_leaves", "chorus_flower", "cherry_leaves", "purple_stained_glass",
        "lantern", "end_rod", "short_grass", "air", "fern", "air", "dandelion", "air", "poppy", "air", "cornflower", "air", "oxeye_daisy", "air", "azure_bluet", "air",
        "sand", "end_stone", "quartz_block", "purpur_block", "quartz_pillar", "purpur_pillar");

    /** sceglie a caso una delle 3 varianti: normale, nether, inverno o end (senza = esclusa) */
    private void variante(Map<String, String> senza) {
        java.util.List<Map<String, String>> l = new java.util.ArrayList<>();
        l.add(null); l.add(NETHER); l.add(INVERNO); l.add(END);
        l.remove(senza);
        tinta = l.get(rnd.nextInt(l.size()));
    }

    private void set(int x, int yy, int z, String mat) {
        w.getBlockAt(cx + x, yy, z).setType(m(mat), false);
    }

    /** blocco con proprietà, es. "oak_stairs[facing=north]" */
    private void setData(int x, int yy, int z, String data) {
        if (tinta != null) {
            int q = data.indexOf('[');
            String base = q < 0 ? data : data.substring(0, q);
            String t = tinta.get(base);
            if (t != null) data = t + (q < 0 ? "" : data.substring(q));
        }
        String full = data.startsWith("minecraft:") ? data : "minecraft:" + data;
        BlockData bd = cacheData.get(full);
        if (bd == null && !cacheData.containsKey(full)) {
            try { bd = Bukkit.createBlockData(full); } catch (Throwable t) { bd = null; }
            cacheData.put(full, bd);
        }
        if (bd != null) w.getBlockAt(cx + x, yy, z).setBlockData(bd, false);
        else set(x, yy, z, full.replace("minecraft:", "").replaceAll("\\[.*", ""));
    }

    private boolean aria(int x, int yy, int z) { return w.getBlockAt(cx + x, yy, z).getType().isAir(); }

    private String scegli(String... s) { return s[rnd.nextInt(s.length)]; }

    private boolean dentro(int x, int z) { return Math.abs(x) <= r && Math.abs(z) <= r; }
    private boolean nellaMappa(int x, int z) { return Math.abs(x) <= R && Math.abs(z) <= R; }
    private int h(int x, int z) {
        if (!nellaMappa(x, z)) return y;
        int v = alt[x + R][z + R];
        return v == Integer.MIN_VALUE ? y : v;
    }
    private void setH(int x, int z, int v) { if (nellaMappa(x, z)) alt[x + R][z + R] = v; }

    /** lontano dai punti di partenza (per non mettere ostacoli addosso ai giocatori) */
    private boolean libero(int x, int z, int distanza) {
        int sz = d.kit.distanza;
        return Math.hypot(x, z - sz) > distanza && Math.hypot(x, z + sz) > distanza;
    }

    private static String direzione(int dx, int dz) {
        if (Math.abs(dx) >= Math.abs(dz)) return dx > 0 ? "east" : "west";
        return dz > 0 ? "south" : "north";
    }

    // ================== RUMORE ==================

    private double[][] griglia;
    private static final int PASSO = 7;

    private double rumore(int x, int z) {
        if (griglia == null) {
            int n = (2 * R) / PASSO + 4;
            griglia = new double[n][n];
            for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) griglia[i][j] = rnd.nextDouble();
        }
        double fx = (x + R) / (double) PASSO, fz = (z + R) / (double) PASSO;
        int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
        double tx = liscio(fx - ix), tz = liscio(fz - iz);
        double a = griglia[ix][iz], b = griglia[ix + 1][iz], c = griglia[ix][iz + 1], e = griglia[ix + 1][iz + 1];
        return (a * (1 - tx) + b * tx) * (1 - tz) + (c * (1 - tx) + e * tx) * tz;
    }

    private static double liscio(double t) { return t * t * (3 - 2 * t); }

    // ================== ISOLA SOSPESA ==================

    interface Pavimento { String a(int x, int z, int top); }

    /**
     * Crea l'isola: terreno (con colline se ampiezza > 0) fino a R, e sotto una "punta" di roccia
     * che si stringe verso il basso, come un'isola che vola nel cielo.
     * profondita = blocchi di terra sotto il pavimento dentro l'arena (per i kit che scavano).
     */
    private void isola(Pavimento sopra, String sotto, String roccia, double ampiezza, int profondita, boolean colline) {
        int sz = d.kit.distanza;
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double distBordo = Math.min(R - Math.abs(x), R - Math.abs(z));   // 0 sul bordo esterno
            double cerchio = R - Math.hypot(x, z) * 0.92;                     // angoli arrotondati
            double dentroIsola = Math.min(distBordo + 2, cerchio);
            if (dentroIsola < 0) continue;
            double n = colline ? (rumore(x, z) - 0.5) * 2 * ampiezza : 0;
            double dmin = Math.min(Math.hypot(x, z - sz), Math.hypot(x, z + sz));
            if (dmin < 6) n *= Math.max(0, (dmin - 3) / 3.0);
            // fuori dall'arena il terreno sale un po' (fa da cornice)
            double fuori = Math.max(Math.abs(x), Math.abs(z)) - r;
            if (colline && fuori > 1) n += Math.min(4, fuori * 0.5) * rumore(z, x);
            if (pulito() && Math.max(Math.abs(x), Math.abs(z)) <= r + 1) n = 0;
            int top = y + (int) Math.round(n);
            setH(x, z, top);
            int punta = (int) Math.round(3 + dentroIsola * 0.55 + rumore(-x, z) * 3);
            int fondo = Math.min(y - profondita - 1, top - punta);
            if (dentro(x, z)) set(x, y - profondita - 1, z, "bedrock");
            for (int yy = fondo; yy <= top; yy++) {
                if (dentro(x, z) && yy == y - profondita - 1) continue;
                String mat;
                if (yy == top) mat = sopra.a(x, z, top);
                else if (yy >= top - 2) mat = sotto;
                else if (dentro(x, z) && yy >= y - profondita) mat = sotto;
                else mat = rnd.nextInt(9) == 0 ? scegli("andesite", "cobblestone", "dirt") : roccia;
                set(x, yy, z, mat);
            }
        }
    }

    private void partenze() {
        int sz = d.kit.distanza;
        d.spawnA = new Location(w, cx + 0.5, h(0, -sz) + 1, -sz + 0.5, 0f, 0f);
        d.spawnB = new Location(w, cx + 0.5, h(0, sz) + 1, sz + 0.5, 180f, 0f);
    }

    // ================== PEZZI DI ARREDO ==================

    private void albero(int x, int z, String tronco, String foglie, int altezzaMin) {
        if (!nellaMappa(x, z)) return;
        int base = h(x, z) + 1;
        int altezza = altezzaMin + rnd.nextInt(3);
        for (int i = 0; i < altezza; i++) set(x, base + i, z, tronco);
        String f = foglie + "[persistent=true]";
        int cima = base + altezza;
        for (int dy = -3; dy <= 1; dy++) {
            int raggio = dy <= -1 ? (dy == -3 ? 2 : 3) : (dy == 0 ? 2 : 1);
            for (int dx = -raggio; dx <= raggio; dx++) for (int dz = -raggio; dz <= raggio; dz++) {
                if (dx * dx + dz * dz > raggio * raggio + 1) continue;
                if (dx == 0 && dz == 0 && dy < 0) continue;
                if (dx * dx + dz * dz == raggio * raggio + 1 && rnd.nextBoolean()) continue;
                if (aria(x + dx, cima + dy, z + dz)) setData(x + dx, cima + dy, z + dz, f);
            }
        }
    }

    private void cespuglio(int x, int z, String foglie) {
        int b = h(x, z) + 1;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (Math.abs(dx) + Math.abs(dz) == 2 && rnd.nextBoolean()) continue;
            if (aria(x + dx, h(x + dx, z + dz) + 1, z + dz)) setData(x + dx, h(x + dx, z + dz) + 1, z + dz, foglie + "[persistent=true]");
        }
        if (rnd.nextBoolean()) setData(x, b + 1, z, foglie + "[persistent=true]");
    }

    private void roccia(int x, int z, String... tipi) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (rnd.nextInt(3) == 0) continue;
            int alto = 1 + rnd.nextInt(dx == 0 && dz == 0 ? 3 : 2);
            int b = h(x + dx, z + dz) + 1;
            for (int i = 0; i < alto; i++) set(x + dx, b + i, z + dz, tipi[rnd.nextInt(tipi.length)]);
        }
    }

    /** colonna classica: base larga, fusto, capitello. rotta = più bassa e scheggiata */
    private void colonna(int x, int z, int alto, String fusto, String base, boolean rotta) {
        int b = h(x, z) + 1;
        if (rotta) alto = 2 + rnd.nextInt(Math.max(1, alto - 2));
        set(x, b, z, base);
        for (int i = 1; i < alto; i++) set(x, b + i, z, fusto);
        if (!rotta) set(x, b + alto, z, base);
        else if (rnd.nextBoolean()) {
            // pezzo caduto vicino
            int dx = rnd.nextBoolean() ? 1 : -1;
            for (int i = 2; i <= 3; i++) if (nellaMappa(x + dx * i, z)) set(x + dx * i, h(x + dx * i, z) + 1, z, fusto);
        }
    }

    private void lanterna(int x, int z, String palo, boolean anima) {
        int b = h(x, z) + 1;
        set(x, b, z, palo);
        set(x, b + 1, z, palo);
        setData(x, b + 2, z, (anima ? "soul_lantern" : "lantern") + "[hanging=false]");
    }

    private void fiori(int quanti, String... tipi) {
        for (int i = 0; i < quanti; i++) {
            int x = rnd.nextInt(2 * R + 1) - R, z = rnd.nextInt(2 * R + 1) - R;
            if (!libero(x, z, 3)) continue;
            int t = h(x, z);
            if (!aria(x, t + 1, z)) continue;
            Material sotto = w.getBlockAt(cx + x, t, z).getType();
            if (sotto != m("grass_block") && sotto != m("moss_block") && sotto != m("podzol")) continue;
            setData(x, t + 1, z, tipi[rnd.nextInt(tipi.length)]);
        }
    }

    /** piattaforma sospesa in aria */
    private void isolaVolante(int x, int z, int quota, int raggio, String mat) {
        for (int dx = -raggio; dx <= raggio; dx++) for (int dz = -raggio; dz <= raggio; dz++) {
            int dd = dx * dx + dz * dz;
            if (dd > raggio * raggio + 1) continue;
            set(x + dx, y + quota, z + dz, mat);
            int giu = Math.max(0, raggio - (int) Math.sqrt(dd));
            for (int k = 1; k <= giu + 1; k++) set(x + dx, y + quota - k, z + dz, k == 1 ? "dirt" : "stone");
        }
    }

    /** muro di cinta lungo il bordo (fuori dall'area di gioco), con merli e torri agli angoli */
    private void cinta(String muro, String muro2, String cima, int alto, boolean rovinata, String torcia) {
        int rr = r + 1;
        for (int i = -rr; i <= rr; i++) {
            int[][] punti = {{i, -rr}, {i, rr}, {-rr, i}, {rr, i}};
            for (int[] p : punti) {
                int x = p[0], z = p[1];
                int b = h(x, z) + 1;
                int a = rovinata ? Math.max(0, alto - rnd.nextInt(alto + 1)) : alto;
                for (int k = 0; k < a; k++) set(x, b + k, z, rnd.nextInt(4) == 0 ? muro2 : muro);
                if (!rovinata && cima != null && ((i & 1) == 0)) set(x, b + a, z, cima);
                if (torcia != null && !rovinata && Math.abs(i) % 6 == 3) setData(x, b + a + ((i & 1) == 0 ? 1 : 0), z, torcia);
            }
        }
        if (!rovinata) {
            for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) torre(sx * rr, sz * rr, alto + 4, muro, muro2, torcia);
        }
    }

    private void torre(int x, int z, int alto, String muro, String muro2, String luce) {
        int b = h(x, z) + 1;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            for (int k = 0; k < alto; k++) set(x + dx, b + k, z + dz, rnd.nextInt(5) == 0 ? muro2 : muro);
            if (Math.abs(dx) + Math.abs(dz) == 2 || (dx == 0) != (dz == 0)) if ((dx + dz) % 2 == 0) set(x + dx, b + alto, z + dz, muro);
        }
        if (luce != null) setData(x, b + alto, z, luce.contains("lantern") ? luce : "lantern[hanging=false]");
    }

    /** gradinate del colosseo: anelli che salgono fuori dal muro, con gradini rivolti verso il centro */
    private void gradinate(int daR, int aR, int baseAlt, String gradino, String pieno, String colori) {
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double dist = Math.hypot(x, z);
            if (dist < daR || dist > aR + 0.5) continue;
            int livello = (int) (dist - daR);
            int top = y + baseAlt + livello;
            for (int yy = y + 1; yy < top; yy++) set(x, yy, z, pieno);
            String dir = direzione(x, z);
            if (livello % 3 == 2) set(x, top, z, pieno);
            else setData(x, top, z, gradino + "[facing=" + dir + "]");
            // "pubblico": qualche blocco colorato sui gradini
            if (colori != null && livello % 3 != 2 && rnd.nextInt(7) == 0) {
                String[] c = colori.split(",");
                set(x, top + 1, z, c[rnd.nextInt(c.length)]);
            }
            setH(x, z, top);
        }
    }

    /** cerchio di muro (per il colosseo) */
    private void muroCerchio(double raggio, int alto, String mat, String mat2, String cima, String luce) {
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double dist = Math.hypot(x, z);
            if (dist < raggio - 0.5 || dist >= raggio + 0.5) continue;
            for (int k = 1; k <= alto; k++) set(x, y + k, z, rnd.nextInt(5) == 0 ? mat2 : mat);
            boolean pilastro = Math.abs(Math.atan2(z, x) * 180 / Math.PI) % 30 < 4;
            if (pilastro) {
                for (int k = alto + 1; k <= alto + 3; k++) set(x, y + k, z, "chiseled_stone_bricks");
                if (luce != null) setData(x, y + alto + 4, z, luce);
            } else if (cima != null) set(x, y + alto + 1, z, cima);
            setH(x, z, y + alto);
        }
    }

    // ================== MAPPE ==================

    public void costruisci() {
        switch (d.kit) {
            case SUMO -> { variante(null); sumo(); }
            case COMBO -> tema(Tema.COLOSSEO, Tema.END, Tema.GIAPPONE);
            case COMBO18 -> tema(Tema.COLOSSEO, Tema.GIAPPONE, Tema.ROVINE, Tema.NETHER);
            case ASCIA_SCUDO -> tema(Tema.COLOSSEO, Tema.ROVINE, Tema.GIAPPONE, Tema.DESERTO);
            case SPADA -> tema(Tema.COLOSSEO, Tema.NETHER, Tema.END, Tema.GIAPPONE);
            case SOUP -> tema(Tema.COLOSSEO, Tema.ROVINE, Tema.DESERTO);
            case NODEBUFF -> tema(Tema.COLOSSEO, Tema.NETHER, Tema.END, Tema.GIAPPONE);
            case BRIDGE, BATTLE_RUSH -> { variante(INVERNO); bridge(); }
            case ORBITAL -> tema(Tema.COLOSSEO, Tema.ROVINE, Tema.DESERTO, Tema.NETHER);
            case CLASSICO -> tema(Tema.ROVINE, Tema.GIAPPONE, Tema.COLOSSEO, Tema.DESERTO, Tema.NETHER);
            case GAPPLE -> tema(Tema.NETHER, Tema.END, Tema.COLOSSEO, Tema.GIAPPONE);
            case COBWEB -> tema(Tema.ROVINE, Tema.NETHER, Tema.DESERTO);
            case ARCO -> tema(Tema.ROVINE, Tema.DESERTO, Tema.GIAPPONE);
            case MACE, MACE_SPEAR -> tema(Tema.END, Tema.ROVINE, Tema.NETHER);
            case CRYSTAL -> { variante(null); crystal(); }
            case MACE_ELYTRA -> { variante(null); cielo(); }
            case UHC -> { variante(NETHER); uhc(); }
            case BEDWARS -> { variante(null); bedwars(); }
        }
    }

    private void tema(Tema... scelte) {
        switch (scelte[rnd.nextInt(scelte.length)]) {
            case COLOSSEO -> colosseo(true);
            case ROVINE -> rovine();
            case GIAPPONE -> giappone();
            case NETHER -> nether();
            case END -> end(true, false);
            case DESERTO -> deserto();
        }
    }

    /** ostacoli in base al kit: l'arco vuole coperture, la mazza pilastri alti */
    private boolean vuolePilastri() { return false; } // mace: arena pulita, niente sopra la testa
    private boolean vuoleCoperture() { return d.kit == Kit.ARCO; }
    /** kit da pvp pulito: arena grande e piatta, niente ostacoli dentro (le decorazioni restano fuori) */
    private boolean pulito() { return d.kit == Kit.MACE || d.kit == Kit.MACE_SPEAR || d.kit == Kit.SPADA || d.kit == Kit.NODEBUFF || d.kit == Kit.SOUP || d.kit == Kit.GAPPLE || d.kit == Kit.CLASSICO; }

    // ---------- COLOSSEO ----------
    private void colosseo(boolean ostacoli) {
        isola((x, z, t) -> {
            double dist = Math.hypot(x, z);
            if (dist <= 1.5) return "chiseled_stone_bricks";
            if (dist <= 3.5) return "polished_andesite";
            if (Math.abs(x) <= 1 && dist < r) return "red_terracotta";          // tappeto rosso tra le due partenze
            if ((int) dist % 5 == 0) return "stone_bricks";
            return rnd.nextInt(10) == 0 ? "cracked_stone_bricks" : (rnd.nextInt(6) == 0 ? "andesite" : "smooth_stone");
        }, "stone", "stone", 0, 3, false);
        // il cerchio del muro passa negli angoli del bordo: tutto il resto dell'arena è dentro
        double rm = r * 1.42 + 1.5;
        // pavimento anche dove serve fuori dal cerchio interno
        muroCerchio(rm, 4, "stone_bricks", "mossy_stone_bricks", "stone_brick_wall", "lantern[hanging=false]");
        gradinate((int) Math.ceil(rm + 0.5), R, 5, "stone_brick_stairs", "stone_bricks",
                "red_wool,white_wool,yellow_wool,blue_wool,orange_wool,light_gray_wool");
        // 4 statue/bracieri vicino al centro
        if (!pulito()) for (int[] p : new int[][]{{r - 3, r - 3}, {-(r - 3), r - 3}, {r - 3, -(r - 3)}, {-(r - 3), -(r - 3)}}) {
            int b = h(p[0], p[1]) + 1;
            set(p[0], b, p[1], "chiseled_stone_bricks");
            set(p[0], b + 1, p[1], "stone_brick_wall");
            setData(p[0], b + 2, p[1], "campfire[lit=true,signal_fire=false]");
        }
        if (ostacoli) {
            if (vuolePilastri()) for (int i = 0; i < 6; i++) pilastroLibero("stone_bricks", "chiseled_stone_bricks", 5, 9);
            if (vuoleCoperture()) for (int i = 0; i < 6; i++) { int[] p = puntoLibero(7); colonna(p[0], p[1], 4, "stone_bricks", "chiseled_stone_bricks", true); }
        }
        partenze();
    }

    // ---------- ROVINE (prato, colonne rotte, alberi) ----------
    private void rovine() {
        boolean scuro = d.kit == Kit.COBWEB;
        String tronco = scuro ? "dark_oak_log" : scegli("oak_log", "birch_log");
        String foglie = scuro ? "dark_oak_leaves" : (tronco.startsWith("birch") ? "birch_leaves" : "oak_leaves");
        isola((x, z, t) -> {
            if (Math.abs(x) <= 1 && rnd.nextInt(3) != 0 && dentro(x, z)) return scegli("mossy_stone_bricks", "stone_bricks", "cracked_stone_bricks", "gravel");
            return rnd.nextInt(14) == 0 ? "moss_block" : "grass_block";
        }, "dirt", "stone", 2.2, 3, true);
        cinta("mossy_stone_bricks", "cracked_stone_bricks", null, 3, true, null);
        // tempietto rotto: cerchio di colonne intorno al centro
        int nCol = pulito() ? 0 : 8;
        for (int i = 0; i < nCol; i++) {
            double a = i * Math.PI * 2 / nCol;
            int x = (int) Math.round(Math.cos(a) * 5), z = (int) Math.round(Math.sin(a) * 5);
            if (!libero(x, z, 3)) continue;
            colonna(x, z, 6, "stone_bricks", "chiseled_stone_bricks", rnd.nextInt(3) == 0);
        }
        for (int i = 0; i < (pulito() ? 0 : vuoleCoperture() ? 10 : 5); i++) {
            int[] p = puntoLibero(6);
            if (rnd.nextBoolean()) colonna(p[0], p[1], 5, "mossy_stone_bricks", "stone_bricks", true);
            else roccia(p[0], p[1], "mossy_cobblestone", "cobblestone", "stone", "andesite");
        }
        if (vuolePilastri()) for (int i = 0; i < 6; i++) pilastroLibero("mossy_stone_bricks", "stone_bricks", 5, 10);
        if (d.kit == Kit.ARCO) for (int i = 0; i < 8; i++) { int[] p = puntoLibero(7); muretto(p[0], p[1], "mossy_stone_bricks"); }
        // alberi dentro (pochi) e fuori dal muro (tanti, fanno da cornice)
        if (!pulito()) for (int i = 0; i < 4; i++) { int[] p = puntoLibero(7); albero(p[0], p[1], tronco, foglie, 5); }
        for (int i = 0; i < 26; i++) { int[] p = puntoFuori(); albero(p[0], p[1], tronco, foglie, 5 + rnd.nextInt(3)); }
        if (!pulito()) for (int i = 0; i < 10; i++) { int[] p = puntoLibero(4); cespuglio(p[0], p[1], foglie); }
        if (scuro) for (int i = 0; i < 20; i++) { int[] p = puntoLibero(4); set(p[0], h(p[0], p[1]) + 1, p[1], "cobweb"); }
        fiori(260, "short_grass", "short_grass", "short_grass", "fern", "dandelion", "poppy", "cornflower", "oxeye_daisy", "azure_bluet");
        partenze();
    }

    // ---------- GIARDINO GIAPPONESE (ciliegi, laghetto, lanterne, torii) ----------
    private void giappone() {
        isola((x, z, t) -> {
            if (Math.abs(x) <= 1 && dentro(x, z)) return rnd.nextInt(4) == 0 ? "gravel" : "stone_bricks";
            return rnd.nextInt(18) == 0 ? "podzol" : "grass_block";
        }, "dirt", "stone", 1.6, d.kit == Kit.CRYSTAL ? 8 : 3, true);
        // laghetto fuori dal percorso
        int lx = rnd.nextBoolean() ? r / 2 + 1 : -(r / 2 + 1);
        if (!pulito()) lago(lx, 0, Math.max(2, r / 6), true);
        // ciliegi
        if (!pulito()) for (int i = 0; i < 4; i++) { int[] p = puntoLibero(7); albero(p[0], p[1], "cherry_log", "cherry_leaves", 4); }
        for (int i = 0; i < 24; i++) { int[] p = puntoFuori(); albero(p[0], p[1], "cherry_log", "cherry_leaves", 5); }
        // lanterne di pietra lungo il percorso
        for (int z = -r + 2; z <= r - 2; z += 5) {
            if (pulito()) break;
            if (!libero(2, z, 2)) continue;
            lanterna(3, z, "stone_brick_wall", false);
            lanterna(-3, z, "stone_brick_wall", false);
        }
        // torii dietro alle due partenze (fuori dal bordo)
        torii(-(r + 3));
        torii(r + 3);
        cinta("stone_bricks", "mossy_stone_bricks", null, 1, false, null);
        if (vuoleCoperture()) for (int i = 0; i < 6; i++) { int[] p = puntoLibero(7); roccia(p[0], p[1], "stone", "andesite", "mossy_cobblestone"); }
        fiori(220, "short_grass", "short_grass", "pink_petals[flower_amount=4]", "pink_petals[flower_amount=2]", "allium", "lily_of_the_valley");
        partenze();
    }

    private void torii(int z) {
        int b = h(0, z) + 1;
        for (int k = 0; k < 6; k++) { set(-3, b + k, z, "red_terracotta"); set(3, b + k, z, "red_terracotta"); }
        for (int x = -4; x <= 4; x++) set(x, b + 6, z, "dark_oak_planks");
        for (int x = -3; x <= 3; x++) set(x, b + 4, z, "red_terracotta");
        setData(-5, b + 6, z, "dark_oak_slab[type=bottom]");
        setData(5, b + 6, z, "dark_oak_slab[type=bottom]");
    }

    // ---------- FORTEZZA DEL NETHER ----------
    private void nether() {
        isola((x, z, t) -> {
            if (Math.abs(x) <= 1 && dentro(x, z)) return "polished_blackstone_bricks";
            if (!dentro(x, z)) return scegli("netherrack", "netherrack", "crimson_nylium", "soul_soil");
            int v = rnd.nextInt(20);
            return v == 0 ? "gilded_blackstone" : v < 4 ? "cracked_polished_blackstone_bricks" : (((x + z) & 3) == 0 ? "polished_blackstone" : "polished_blackstone_bricks");
        }, "blackstone", "netherrack", 0, 3, false);
        cinta("nether_bricks", "red_nether_bricks", "nether_brick_fence", 3, false, "soul_lantern[hanging=false]");
        // fossato di lava fuori dal muro (sicuro: i blocchi intorno lo tengono fermo)
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            int m = Math.max(Math.abs(x), Math.abs(z));
            if (m == r + 4 || m == r + 5) { set(x, y, z, "lava"); set(x, y - 1, z, "blackstone"); }
        }
        // pilastri di basalto con luci
        int n = pulito() ? 0 : vuolePilastri() ? 8 : 4;
        for (int i = 0; i < n; i++) {
            int[] p = puntoLibero(6);
            int alto = vuolePilastri() ? 6 + rnd.nextInt(5) : 3 + rnd.nextInt(3);
            int b = h(p[0], p[1]) + 1;
            for (int k = 0; k < alto; k++) setData(p[0], b + k, p[1], "basalt[axis=y]");
            set(p[0], b + alto, p[1], "shroomlight");
            if (vuolePilastri()) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(p[0] + dx, b + alto - 1, p[1] + dz, "polished_blackstone");
        }
        // alberi del nether fuori
        for (int i = 0; i < 16; i++) {
            int[] p = puntoFuori();
            boolean cremisi = rnd.nextBoolean();
            albero(p[0], p[1], cremisi ? "crimson_stem" : "warped_stem", cremisi ? "nether_wart_block" : "warped_wart_block", 4);
        }
        for (int i = 0; i < 40; i++) {
            int[] p = puntoFuori();
            set(p[0], h(p[0], p[1]) + 1, p[1], scegli("crimson_roots", "crimson_fungus", "warped_roots", "nether_sprouts"));
        }
        partenze();
    }

    // ---------- END ----------
    private void end(boolean ostacoli, boolean piatta) {
        isola((x, z, t) -> {
            if (!dentro(x, z)) return "end_stone";
            if (Math.abs(x) <= 1) return "purpur_block";
            return ((x + z) & 1) == 0 ? "end_stone_bricks" : (rnd.nextInt(8) == 0 ? "end_stone" : "end_stone_bricks");
        }, "end_stone", "end_stone", 0, 3, false);
        cinta("purpur_block", "purpur_pillar", "end_rod", 2, false, "end_rod");
        // piante di chorus fuori
        for (int i = 0; i < 18; i++) {
            int[] p = puntoFuori();
            int b = h(p[0], p[1]) + 1, alto = 3 + rnd.nextInt(4);
            for (int k = 0; k < alto; k++) set(p[0], b + k, p[1], "chorus_plant");
            set(p[0], b + alto, p[1], "chorus_flower");
        }
        if (ostacoli && !piatta && !pulito()) {
            int n = vuolePilastri() ? 8 : 4;
            for (int i = 0; i < n; i++) pilastroLibero("purpur_pillar", "purpur_block", vuolePilastri() ? 6 : 3, vuolePilastri() ? 11 : 5);
            // isole volanti
            isolaVolante(-r / 2, 0, 11, 2, "end_stone");
            isolaVolante(r / 2, 0, 11, 2, "end_stone");
        }
        partenze();
    }

    // ---------- DESERTO (oasi e rovine di arenaria) ----------
    private void deserto() {
        isola((x, z, t) -> {
            if (Math.abs(x) <= 1 && dentro(x, z)) return "smooth_sandstone";
            return rnd.nextInt(12) == 0 ? "red_sand" : "sand";
        }, "sandstone", "sandstone", 1.6, 3, true);
        cinta("cut_sandstone", "chiseled_sandstone", "sandstone_wall", 3, false, "lantern[hanging=false]");
        if (!pulito()) lago(rnd.nextBoolean() ? r / 2 + 1 : -(r / 2 + 1), 0, Math.max(2, r / 7), false);
        if (!pulito()) for (int i = 0; i < 6; i++) { int[] p = puntoLibero(7); colonna(p[0], p[1], 5, "cut_sandstone", "chiseled_sandstone", rnd.nextBoolean()); }
        if (d.kit == Kit.ARCO) for (int i = 0; i < 8; i++) { int[] p = puntoLibero(7); muretto(p[0], p[1], "sandstone"); }
        // palme e cactus fuori
        for (int i = 0; i < 12; i++) { int[] p = puntoFuori(); palma(p[0], p[1]); }
        for (int i = 0; i < 16; i++) {
            int[] p = puntoFuori(); int b = h(p[0], p[1]) + 1;
            int alto = 1 + rnd.nextInt(3);
            if (aria(p[0] + 1, b, p[1]) && aria(p[0] - 1, b, p[1]) && aria(p[0], b, p[1] + 1) && aria(p[0], b, p[1] - 1))
                for (int k = 0; k < alto; k++) set(p[0], b + k, p[1], "cactus");
        }
        for (int i = 0; i < 30; i++) { int[] p = puntoLibero(3); if (aria(p[0], h(p[0], p[1]) + 1, p[1])) set(p[0], h(p[0], p[1]) + 1, p[1], "dead_bush"); }
        partenze();
    }

    private void palma(int x, int z) {
        int b = h(x, z) + 1, alto = 5 + rnd.nextInt(3);
        for (int k = 0; k < alto; k++) setData(x, b + k, z, "jungle_log[axis=y]");
        int c = b + alto;
        setData(x, c, z, "jungle_leaves[persistent=true]");
        for (int[] dir : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) for (int i = 1; i <= 3; i++) {
            setData(x + dir[0] * i, c - (i == 3 ? 1 : 0), z + dir[1] * i, "jungle_leaves[persistent=true]");
        }
    }

    // ---------- CRYSTAL: prato piatto, terra profonda (si può distruggere) ----------
    /**
     * CRYSTAL: una piazza gigante (cortile di un castello), tutta libera e senza ostacoli.
     * Il pavimento è profondo 50 blocchi, così con le ancore si può scavare fino in fondo (bedrock).
     * Intorno: muretto basso, tribune a gradoni con il "pubblico" che guarda dall'alto, mura alte e torri.
     */
    private void crystal() {
        final int prof = 50;
        final String[] teste = {"zombie_head", "skeleton_skull", "creeper_head", "player_head", "piglin_head"};
        final String[] corpi = {"red_wool", "blue_wool", "white_wool", "yellow_wool", "orange_wool", "lime_wool", "purple_wool", "light_gray_wool"};
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            int m = Math.max(Math.abs(x), Math.abs(z));
            setH(x, z, y);
            if (m <= r) {
                // piazza: scacchiera di pietra, sotto roccia fino al bedrock
                String top;
                if (Math.abs(x) <= 1 && Math.abs(z) <= 1) top = "chiseled_stone_bricks";
                else if (Math.abs(x) == 0 || Math.abs(z) == 0) top = "polished_andesite";
                else top = ((x + z) & 1) == 0 ? "stone_bricks" : (rnd.nextInt(8) == 0 ? "cracked_stone_bricks" : "polished_andesite");
                set(x, y, z, top);
                for (int yy = y - 1; yy > y - prof; yy--) {
                    String mat = yy < y - 25 && rnd.nextInt(3) == 0 ? "deepslate" : (rnd.nextInt(14) == 0 ? "andesite" : "stone");
                    set(x, yy, z, mat);
                }
                set(x, y - prof, z, "bedrock");
                continue;
            }
            // fuori dalla piazza: fondamenta (profonde vicino al bordo, così scavando non si vede il vuoto)
            int fondo = m <= r + 3 ? y - prof : y - 6;
            for (int yy = fondo; yy < y; yy++) set(x, yy, z, yy <= y - prof ? "bedrock" : "stone");
            if (m == r + 1) {
                // muretto basso intorno alla piazza, con la ringhiera
                set(x, y, z, "stone_bricks");
                set(x, y + 1, z, "stone_bricks");
                set(x, y + 2, z, "stone_brick_wall");
                if (Math.abs(x + z) % 6 == 0) setData(x, y + 3, z, "lantern[hanging=false]");
            } else if (m <= r + 8) {
                // tribune a gradoni che salgono verso l'esterno
                int livello = m - (r + 2);                       // 0..6
                int top = y + 2 + livello;
                set(x, y, z, "stone_bricks");
                for (int yy = y + 1; yy < top; yy++) set(x, yy, z, "stone_bricks");
                setData(x, top, z, "stone_brick_stairs[facing=" + direzione(x, z) + "]");
                setH(x, z, top);
                // pubblico: una persona (corpo + testa) ogni tanto, rivolta verso il centro
                if (livello % 2 == 1 && rnd.nextInt(4) == 0) {
                    int rot = switch (direzione(x, z)) { case "east" -> 4; case "west" -> 12; case "south" -> 8; default -> 0; };
                    set(x, top + 1, z, corpi[rnd.nextInt(corpi.length)]);
                    setData(x, top + 2, z, teste[rnd.nextInt(teste.length)] + "[rotation=" + rot + "]");
                } else if (livello == 6 && Math.abs(x + z) % 5 == 0) {
                    setData(x, top + 1, z, "lantern[hanging=false]");
                }
            } else {
                // mura alte del castello dietro le tribune, con merli e finestre
                int top = y + 20;
                for (int yy = y; yy <= top; yy++) {
                    boolean finestra = m == r + 9 && yy >= y + 14 && yy <= y + 16 && (Math.abs(x) % 8 >= 3 && Math.abs(x) % 8 <= 4 || Math.abs(z) % 8 >= 3 && Math.abs(z) % 8 <= 4);
                    if (finestra) { if (yy == y + 14 || yy == y + 16) set(x, yy, z, "stone_bricks"); else set(x, yy, z, "iron_bars"); continue; }
                    set(x, yy, z, rnd.nextInt(6) == 0 ? "mossy_stone_bricks" : (rnd.nextInt(8) == 0 ? "cracked_stone_bricks" : "stone_bricks"));
                }
                if (m == r + 9 && ((x + z) & 1) == 0) set(x, top + 1, z, "stone_brick_wall");
                if (m == R) set(x, top + 1, z, "stone_brick_wall");
                if (m == r + 9 && Math.abs(x + z) % 7 == 0) setData(x, y + 12, z, "lantern[hanging=false]");
                setH(x, z, top);
            }
        }
        // torri agli angoli e al centro dei lati
        int t = r + 10;
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) torre(sx * t, sz * t, 30, "stone_bricks", "mossy_stone_bricks", "lantern[hanging=false]");
        torre(0, -t, 26, "stone_bricks", "mossy_stone_bricks", "lantern[hanging=false]");
        torre(0, t, 26, "stone_bricks", "mossy_stone_bricks", "lantern[hanging=false]");
        torre(-t, 0, 26, "stone_bricks", "mossy_stone_bricks", "lantern[hanging=false]");
        torre(t, 0, 26, "stone_bricks", "mossy_stone_bricks", "lantern[hanging=false]");
        // l'altezza per i punti di partenza è quella della piazza
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) setH(x, z, y);
        partenze();
    }

    // ---------- MACE ELYTRA: isole nel cielo ----------
    private void cielo() {
        isola((x, z, t) -> rnd.nextInt(16) == 0 ? "moss_block" : "grass_block", "dirt", "stone", 4.0, 3, true);
        int n = 10;
        for (int i = 0; i < n; i++) pilastroLibero("stone_bricks", "mossy_stone_bricks", 9, 22);
        isolaVolante(0, 0, 22, 4, "grass_block");
        isolaVolante(-r / 2, -r / 2, 15, 3, "grass_block");
        isolaVolante(r / 2, r / 2, 15, 3, "grass_block");
        isolaVolante(-r / 2, r / 2, 28, 2, "grass_block");
        isolaVolante(r / 2, -r / 2, 28, 2, "grass_block");
        for (int i = 0; i < 6; i++) { int[] p = puntoLibero(7); albero(p[0], p[1], "birch_log", "birch_leaves", 5); }
        for (int i = 0; i < 22; i++) { int[] p = puntoFuori(); albero(p[0], p[1], "birch_log", "birch_leaves", 6); }
        fiori(220, "short_grass", "short_grass", "dandelion", "poppy", "cornflower");
        partenze();
    }

    // ---------- UHC: natura vera ----------
    private void uhc() {
        isola((x, z, t) -> rnd.nextInt(16) == 0 ? "podzol" : "grass_block", "dirt", "stone", 5.0, 6, true);
        lago(rnd.nextBoolean() ? r / 2 : -r / 2, 0, 3, false);
        for (int i = 0; i < 10; i++) { int[] p = puntoLibero(7); albero(p[0], p[1], rnd.nextBoolean() ? "oak_log" : "birch_log", "oak_leaves", 5); }
        for (int i = 0; i < 26; i++) { int[] p = puntoFuori(); albero(p[0], p[1], "spruce_log", "spruce_leaves", 6); }
        for (int i = 0; i < 6; i++) { int[] p = puntoLibero(5); roccia(p[0], p[1], "cobblestone", "mossy_cobblestone", "stone", "andesite"); }
        for (int i = 0; i < 8; i++) { int[] p = puntoLibero(4); cespuglio(p[0], p[1], "oak_leaves"); }
        fiori(300, "short_grass", "short_grass", "short_grass", "fern", "dandelion", "poppy", "cornflower", "oxeye_daisy");
        partenze();
    }

    // ---------- SUMO: piattaforma rotonda sopra un laghetto ----------
    private void sumo() {
        int pr = 5;
        // laghetto e prato più in basso, per bellezza (chi cade perde prima di toccarlo)
        int giu = y - 8;
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double dist = Math.hypot(x, z);
            if (dist > R) continue;
            int fondo = giu - 3 - (int) ((R - dist) * 0.6);
            for (int yy = fondo; yy <= giu; yy++) set(x, yy, z, yy < giu - 2 ? "stone" : "dirt");
            if (dist < pr + 6) { set(x, giu, z, "water"); set(x, giu - 1, z, "sand"); }
            else set(x, giu, z, "grass_block");
            setH(x, z, giu);
        }
        for (int i = 0; i < 14; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, dd = pr + 8 + rnd.nextDouble() * (R - pr - 10);
            albero((int) (Math.cos(a) * dd), (int) (Math.sin(a) * dd), "cherry_log", "cherry_leaves", 4);
        }
        // piattaforma: anelli di colore, colonna sotto
        for (int x = -pr; x <= pr; x++) for (int z = -pr; z <= pr; z++) {
            double dist = Math.hypot(x, z);
            if (dist > pr + 0.4) continue;
            String mat = dist > pr - 0.8 ? "red_concrete" : dist > pr - 1.8 ? "white_concrete" : (dist < 1.2 ? "chiseled_quartz_block" : "quartz_block");
            set(x, y, z, mat);
            if (dist <= 2.5) for (int yy = giu + 1; yy < y; yy++) set(x, yy, z, "quartz_pillar");
            setH(x, z, y);
        }
        // linee bianche di partenza
        set(-1, y, -d.kit.distanza, "white_concrete"); set(1, y, -d.kit.distanza, "white_concrete");
        set(-1, y, d.kit.distanza, "white_concrete"); set(1, y, d.kit.distanza, "white_concrete");
        partenze();
    }

    // ---------- utilità per gli ostacoli ----------

    /** un punto dentro l'arena lontano dalle partenze */
    private int[] puntoLibero(int dist) {
        for (int t = 0; t < 60; t++) {
            int x = rnd.nextInt(2 * r - 3) - (r - 2), z = rnd.nextInt(2 * r - 3) - (r - 2);
            if (libero(x, z, dist) && Math.abs(x) > 1) return new int[]{x, z};
        }
        return new int[]{r - 2, 0};
    }

    /** un punto fuori dall'arena (sulla cornice) */
    private int[] puntoFuori() {
        for (int t = 0; t < 60; t++) {
            int x = rnd.nextInt(2 * R - 3) - (R - 2), z = rnd.nextInt(2 * R - 3) - (R - 2);
            int m = Math.max(Math.abs(x), Math.abs(z));
            if (m >= r + 3 && m <= R - 2 && Math.hypot(x, z) <= R) return new int[]{x, z};
        }
        return new int[]{R - 3, 0};
    }

    private void pilastroLibero(String mat, String cima, int min, int max) {
        int[] p = puntoLibero(6);
        int b = h(p[0], p[1]) + 1, alto = min + rnd.nextInt(max - min + 1);
        for (int k = 0; k < alto; k++) set(p[0], b + k, p[1], mat);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(p[0] + dx, b + alto, p[1] + dz, cima);
    }

    private void muretto(int x, int z, String mat) {
        boolean lungoX = rnd.nextBoolean();
        int lungo = 3 + rnd.nextInt(3), alto = 2 + rnd.nextInt(2);
        for (int i = 0; i < lungo; i++) {
            int xx = lungoX ? x + i : x, zz = lungoX ? z : z + i;
            if (!dentro(xx, zz)) continue;
            int b = h(xx, zz) + 1;
            for (int k = 0; k < alto; k++) set(xx, b + k, zz, mat);
        }
    }

    private void lago(int cxl, int czl, int raggio, boolean ninfee) {
        for (int dx = -raggio - 2; dx <= raggio + 2; dx++) for (int dz = -raggio - 2; dz <= raggio + 2; dz++) {
            int x = cxl + dx, z = czl + dz;
            if (!nellaMappa(x, z)) continue;
            int top = h(x, z);
            for (int yy = y + 1; yy <= top + 3; yy++) set(x, yy, z, "air");
            setH(x, z, y);
            set(x, y, z, "grass_block");
        }
        for (int dx = -raggio - 1; dx <= raggio + 1; dx++) for (int dz = -raggio - 1; dz <= raggio + 1; dz++) {
            int x = cxl + dx, z = czl + dz;
            if (!nellaMappa(x, z)) continue;
            double dist = Math.hypot(dx, dz);
            if (dist <= raggio) {
                int fondo = y - (dist < raggio - 1 ? 3 : 2);
                set(x, fondo - 1, z, "dirt");
                set(x, fondo, z, "sand");
                for (int yy = fondo + 1; yy <= y; yy++) set(x, yy, z, "water");
                if (ninfee && rnd.nextInt(6) == 0) set(x, y + 1, z, "lily_pad");
                setH(x, z, y - 1);
            } else if (dist <= raggio + 1.2) {
                set(x, y, z, "sand");
            }
        }
    }

    // ================== THE BRIDGE ==================

    public static final int BRIDGE_Z = 20;    // centro delle isole base

    private void bridge() {
        if (d.kit.bridge()) { bridgeClassico(); return; }
        String mat = d.kit.bridge() ? "terracotta" : "concrete";
        isolaBridge(-BRIDGE_Z, "red", -1, mat);
        isolaBridge(BRIDGE_Z, "blue", 1, mat);
        // isola centrale
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            if (Math.abs(dx) == 3 && Math.abs(dz) == 3) continue;
            set(dx, y, dz, Math.abs(dx) + Math.abs(dz) <= 1 ? "sea_lantern" : (((dx + dz) & 1) == 0 ? "white_concrete" : "light_gray_concrete"));
            int dist = Math.max(Math.abs(dx), Math.abs(dz));
            for (int k = 1; k <= 5 - dist; k++) set(dx, y - k, dz, k == 1 ? "stone" : "andesite");
            setH(dx, dz, y);
        }
        d.spawnA = new Location(w, cx + 0.5, y + 1, -BRIDGE_Z + 3.5, 0f, 0f);
        d.spawnB = new Location(w, cx + 0.5, y + 1, BRIDGE_Z - 2.5, 180f, 0f);
    }

    // ---------- THE BRIDGE classico: due basi colorate, porta dietro, isola in mezzo, vuoto da attraversare ----------
    private void bridgeClassico() {
        baseClassica(-BRIDGE_Z, "red", -1);
        baseClassica(BRIDGE_Z, "blue", 1);
        // moli: dalla base fino all'inizio del ponte (davanti alle basi, z da 15 a 11)
        for (int lato = -1; lato <= 1; lato += 2) {
            String col = lato < 0 ? "red" : "blue";
            for (int az = 11; az <= 14; az++) {
                int z = lato * az;
                for (int dx = -3; dx <= 3; dx++) {
                    boolean bordo = Math.abs(dx) == 3;
                    set(dx, y, z, bordo ? col + "_concrete" : (((az + dx) & 1) == 0 ? "stone_bricks" : "polished_andesite"));
                    set(dx, y - 1, z, bordo ? col + "_terracotta" : "stone");
                    set(dx, y - 2, z, "stone");
                    setH(dx, z, y);
                }
            }
            for (int sx = -1; sx <= 1; sx += 2) {
                set(sx * 3, y + 1, lato * 11, "stone_brick_wall");
                setData(sx * 3, y + 2, lato * 11, "lantern[hanging=false]");
            }
        }
        // il ponte: largo 1, lungo 21 (da z -10 a 10), in mezzo al vuoto
        for (int z = -10; z <= 10; z++) {
            set(0, y, z, z == 0 ? "sea_lantern" : (z < 0 ? "red_concrete" : "blue_concrete"));
            set(0, y - 1, z, "stone_brick_slab");
            setH(0, z, y);
        }
        // decorazioni lontane dal ponte: colonne con lanterne appese ai lati, archi, isolette
        for (int z = -8; z <= 8; z += 8) {
            for (int sx = -1; sx <= 1; sx += 2) {
                int x = sx * 6;
                for (int k = -8; k <= 6; k++) set(x, y + k, z, k == 6 ? "chiseled_stone_bricks" : "stone_bricks");
                setData(x, y + 7, z, "lantern[hanging=false]");
                set(x, y - 9, z, "mossy_stone_bricks");
            }
            // arco sopra il ponte (alto, non dà fastidio)
            for (int x = -6; x <= 6; x++) set(x, y + 7, z, Math.abs(x) == 6 ? "chiseled_stone_bricks" : (x == 0 ? "sea_lantern" : "stone_brick_slab"));
            setData(0, y + 6, z, "chain");
            setData(0, y + 5, z, "lantern[hanging=true]");
        }
        for (int sx = -1; sx <= 1; sx += 2) {
            isolaVolante(sx * 16, -6, -4, 3, "grass_block");
            isolaVolante(sx * 16, 6, -4, 3, "grass_block");
            isolaVolante(sx * 12, 0, 6, 2, "grass_block");
            setH(sx * 16, -6, y - 4); setH(sx * 16, 6, y - 4); setH(sx * 12, 0, y + 6);
            albero(sx * 16, -6, "oak_log", "oak_leaves", 4);
            albero(sx * 16, 6, "birch_log", "birch_leaves", 4);
            albero(sx * 12, 0, "cherry_log", "cherry_leaves", 3);
        }
        d.spawnA = new Location(w, cx + 0.5, y + 1, -BRIDGE_Z + 3.5, 0f, 0f);
        d.spawnB = new Location(w, cx + 0.5, y + 1, BRIDGE_Z - 2.5, 180f, 0f);
    }

    /** base 11x11 del colore della squadra: porta 3x3 dietro, arco con vetri, pilastri con lanterne. verso = -1 per A */
    private void baseClassica(int zc, String colore, int verso) {
        for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
            int z = zc + dz;
            boolean bordo = Math.abs(dx) == 5 || Math.abs(dz) == 5;
            String pav = bordo ? colore + "_concrete" : (Math.abs(dx) == 2 || Math.abs(dx) == 0 && dz * verso < 0) ? "white_terracotta" : colore + "_terracotta";
            set(dx, y, z, pav);
            int dist = Math.max(Math.abs(dx), Math.abs(dz));
            for (int k = 1; k <= 8 - dist; k++) set(dx, y - k, z, k == 1 ? colore + "_terracotta" : (k <= 3 ? "stone" : "andesite"));
            setH(dx, z, y);
        }
        // porta 3x3 (stessa posizione di prima: il punteggio non cambia)
        int zg = zc + 2 * verso;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            int z = zg + dz;
            if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
                set(dx, y, z, "air");
                set(dx, y - 1, z, "end_portal");
                set(dx, y - 2, z, "obsidian");
            } else {
                set(dx, y, z, colore + "_concrete");
                set(dx, y - 1, z, "obsidian");
            }
        }
        // arco dietro la porta: pilastri di mattoni, vetri colorati, scritta di colore sopra
        int zb = zc + 5 * verso;
        for (int dx = -5; dx <= 5; dx++) {
            boolean pil = Math.abs(dx) == 5 || Math.abs(dx) == 3;
            for (int k = 1; k <= 5; k++) {
                if (pil) set(dx, y + k, zb, k == 5 ? "chiseled_stone_bricks" : "stone_bricks");
                else if (k == 5) set(dx, y + k, zb, colore + "_concrete");
                else if (Math.abs(dx) == 4) set(dx, y + k, zb, colore + "_stained_glass");
            }
            set(dx, y + 6, zb, Math.abs(dx) % 2 == 1 ? "stone_brick_wall" : "stone_brick_slab");
        }
        setData(-3, y + 7, zb, "lantern[hanging=false]");
        setData(3, y + 7, zb, "lantern[hanging=false]");
        // pilastrini agli angoli davanti, con lanterna
        int zf = zc - 5 * verso;
        for (int sx = -1; sx <= 1; sx += 2) {
            set(sx * 5, y + 1, zf, "stone_bricks");
            set(sx * 5, y + 2, zf, colore + "_concrete");
            setData(sx * 5, y + 3, zf, "lantern[hanging=false]");
        }
    }

    /** isola base 9x9 col portale (porta) dietro. verso = -1 per A (dietro = z più negativo) */
    private void isolaBridge(int zc, String colore, int verso, String mat) {
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            int z = zc + dz;
            boolean bordo = Math.abs(dx) == 4 || Math.abs(dz) == 4;
            set(dx, y, z, bordo ? colore + "_" + mat : (((dx + dz) & 1) == 0 ? "smooth_stone" : "polished_andesite"));
            int dist = Math.max(Math.abs(dx), Math.abs(dz));
            for (int k = 1; k <= 7 - dist; k++) set(dx, y - k, z, k <= 2 ? "stone" : "andesite");
            setH(dx, z, y);
        }
        // porta 3x3: buco con il portale dell'End sul fondo
        int zg = zc + 2 * verso;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            boolean dentroPorta = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
            int z = zg + dz;
            if (dentroPorta) {
                set(dx, y, z, "air");
                set(dx, y - 1, z, "end_portal");
                set(dx, y - 2, z, "obsidian");
            } else {
                set(dx, y, z, colore + "_" + mat);
                set(dx, y - 1, z, "obsidian");
            }
        }
        // lanterne ai lati
        for (int sx = -1; sx <= 1; sx += 2) {
            set(sx * 4, y + 1, zc - 4 * verso + verso * 8, "stone_brick_wall");
            setData(sx * 4, y + 2, zc - 4 * verso + verso * 8, "lantern[hanging=false]");
        }
    }

    // ================== BEDWARS ==================

    private void bedwars() {
        int lz = Duello.LETTO_Z;              // 30
        int zc = 23;                          // centro isole: -23 e +23 (bordo davanti a 12 -> 24 blocchi di vuoto)
        isolaGrande(-zc, "red", 1);
        isolaGrande(zc, "blue", -1);
        lettoDifeso(-lz, -lz - 1, "red", "north");
        lettoDifeso(lz, lz + 1, "blue", "south");
        d.spawnA = new Location(w, cx + 0.5, y + 1, -zc - 1.5, 0f, 0f);
        d.spawnB = new Location(w, cx + 0.5, y + 1, zc + 2.5, 180f, 0f);
    }

    /**
     * Isola grande 27x23 con angoli tondi. verso = +1 se il centro mappa è verso +z.
     * Davanti è libera (pvp e ponte), dietro c'è il letto con un arco, ai lati alberi e "generatori".
     */
    private void isolaGrande(int zc, String colore, int verso) {
        final double AX = 13.5, AZ = 11.5;
        for (int dx = -14; dx <= 14; dx++) for (int dz = -12; dz <= 12; dz++) {
            double f = Math.pow(Math.abs(dx) / AX, 4) + Math.pow(Math.abs(dz) / AZ, 4);
            if (f > 1) continue;
            int x = dx, z = zc + dz;
            int av = dz * verso;                       // >0 = verso il centro mappa
            String top;
            if (f > 0.80) top = colore + "_concrete";                                   // bordo colorato
            else if (Math.abs(dx) <= 1 && av > -6) top = (dz & 1) == 0 ? "stone_bricks" : "polished_andesite"; // sentiero
            else if (av <= -5 && Math.abs(dx) <= 5) top = rnd.nextInt(7) == 0 ? "cracked_stone_bricks" : "stone_bricks"; // piazza del letto
            else top = rnd.nextInt(12) == 0 ? "moss_block" : "grass_block";
            set(x, y, z, top);
            set(x, y - 1, z, "dirt");
            set(x, y - 2, z, "dirt");
            int punta = (int) Math.round(3 + (1 - f) * 9 + rnd.nextInt(3));
            for (int k = 3; k <= punta; k++) set(x, y - k, z, rnd.nextInt(8) == 0 ? scegli("andesite", "cobblestone", "tuff") : "stone");
            setH(x, z, y);
            if (top.equals("grass_block") && rnd.nextInt(9) == 0)
                set(x, y + 1, z, scegli("poppy", "dandelion", "cornflower", "oxeye_daisy", "azure_bluet"));
        }
        // alberi ai lati, a metà isola
        alberoPiccolo(-10, zc + 2 * verso);
        alberoPiccolo(10, zc + 2 * verso);
        alberoPiccolo(-9, zc - 6 * verso);
        alberoPiccolo(9, zc - 6 * verso);
        // "generatori" decorativi vicino alla partenza: ferro a sinistra, oro a destra
        generatore(-6, zc + 3 * verso, "iron_block");
        generatore(6, zc + 3 * verso, "gold_block");
        // arco dietro al letto
        int zb = zc - 10 * verso;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int i = 1; i <= 4; i++) set(sx * 5, y + i, zb, i == 1 ? "chiseled_stone_bricks" : "stone_bricks");
            setData(sx * 5, y + 5, zb, "lantern[hanging=false]");
        }
        for (int x = -4; x <= 4; x++) set(x, y + 5, zb, Math.abs(x) == 4 ? "stone_bricks" : colore + "_stained_glass");
        // lampioni sul bordo davanti (non bloccano il ponte: lasciano libero il centro)
        for (int sx = -1; sx <= 1; sx += 2) {
            int z = zc + 8 * verso;
            set(sx * 9, y + 1, z, "stone_brick_wall");
            set(sx * 9, y + 2, z, "stone_brick_wall");
            setData(sx * 9, y + 3, z, "lantern[hanging=false]");
        }
    }

    private void generatore(int x, int z, String centro) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(x + dx, y, z + dz, "polished_andesite");
        set(x, y, z, centro);
        for (int dx = -1; dx <= 1; dx += 2) for (int dz = -1; dz <= 1; dz += 2) setData(x + dx, y + 1, z + dz, "polished_andesite_slab[type=bottom]");
    }

    private void alberoPiccolo(int x, int z) {
        for (int i = 1; i <= 3; i++) set(x, y + i, z, "oak_log");
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            for (int dy = 3; dy <= 4; dy++) if (!(dx == 0 && dz == 0 && dy == 3)) setData(x + dx, y + dy, z + dz, "oak_leaves[persistent=true]");
    }

    /** letto con la difesa classica: legno attaccato al letto, lana sopra/intorno */
    private void lettoDifeso(int zPiedi, int zTesta, String colore, String direzione) {
        int yy = y + 1;
        setData(0, yy, zTesta, colore + "_bed[facing=" + direzione + ",part=head]");
        setData(0, yy, zPiedi, colore + "_bed[facing=" + direzione + ",part=foot]");
        int[][] letto = {{0, zPiedi}, {0, zTesta}};
        int zLo = Math.min(zPiedi, zTesta) - 3, zHi = Math.max(zPiedi, zTesta) + 3;
        for (int x = -3; x <= 3; x++) for (int z = zLo; z <= zHi; z++) {
            for (int hh = yy; hh <= yy + 2; hh++) {
                int dist = 99;
                for (int[] b : letto) dist = Math.min(dist, Math.abs(x - b[0]) + Math.abs(z - b[1]) + (hh - yy));
                if (dist == 0) continue;
                String mat = dist == 1 ? "oak_planks" : dist == 2 ? colore + "_wool" : null;
                if (mat == null) continue;
                Block bl = w.getBlockAt(cx + x, hh, z);
                if (hh == yy && w.getBlockAt(cx + x, y, z).getType().isAir()) continue; // niente difesa nel vuoto
                bl.setType(m(mat), false);
                d.piazzati.add(Duello.chiave(bl)); // la difesa si può rompere
            }
        }
    }
}
