package it.duelli;

import org.bukkit.Location;
import org.bukkit.World;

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

    enum Tema { COLOSSEO, ROVINE, GIAPPONE, NETHER, END, DESERTO, NEVE, GIUNGLA, PIRATI, VULCANO, FUNGHI, NEON }

    private final Duello d;
    private final World w;
    private final Random rnd;
    private final int r, cx, y, R;           // R = r + extra
    private final int[][] alt;                // altezza del terreno (assoluta) per ogni colonna, anche fuori dal bordo

    /** quanto la mappa esce dal bordo: l'arena romana ha le gradinate intorno a tutto il campo */
    public static int extra(Kit k) { return romana(k) ? (int) Math.ceil(raggioCampo(k.raggio) + 17) - k.raggio : EXTRA; }
    static boolean romana(Kit k) { return k == Kit.MACE || k == Kit.MACE_SPEAR || k == Kit.MACE_ELYTRA; }
    private static double raggioCampo(int raggio) { return raggio * 1.42 + 1.5; } // il cerchio passa fuori dagli angoli del bordo

    /** forza una mappa precisa (solo per le prove): -1 = a caso */
    int scelta = -1;

    public Arena(Duello d) { this(d, new Random()); }
    Arena(Duello d, Random caso) {
        this.d = d; this.rnd = caso; this.w = d.mondo; this.r = d.kit.raggio; this.cx = d.cx; this.y = d.y;
        this.R = r + extra(d.kit);
        this.alt = new int[2 * R + 1][2 * R + 1];
        for (int[] riga : alt) java.util.Arrays.fill(riga, Integer.MIN_VALUE);
        L = R + 4; lato = 2 * L + 1;
        blocchi = new String[lato * lato * ALTO];
    }

    // ================== BLOCCHI ==================
    // La mappa si disegna tutta in memoria (fuori dal thread del gioco), poi il plugin la mette nel mondo un po' alla volta.

    static final int SOTTO = 55, SOPRA = 60, ALTO = SOTTO + SOPRA + 1;
    final int L, lato;
    final String[] blocchi;
    /** persone vere (manichini) in prima fila: x, y, z, direzione dello sguardo, colore del vestito */
    final java.util.List<double[]> pubblico = new java.util.ArrayList<>();

    private int posto(int x, int yy, int z) {
        int a = yy - y + SOTTO;
        if (a < 0 || a >= ALTO || Math.abs(x) > L || Math.abs(z) > L) return -1;
        return ((x + L) * lato + z + L) * ALTO + a;
    }
    private String blocco(int x, int yy, int z) { int p = posto(x, yy, z); return p < 0 || blocchi[p] == null ? "air" : blocchi[p]; }
    private void metti(int x, int yy, int z, String b) { int p = posto(x, yy, z); if (p >= 0) blocchi[p] = b.equals("air") ? null : b; }

    /** variante di colori della mappa (null = normale): cambia i blocchi con quelli del tema */
    private Map<String, String> tinta;

    private String tinto(String n) {
        if (tinta == null) return n;
        String t = tinta.get(n);
        return t != null ? t : n;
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

    private static Map<String, String> tutti(String erba, String terra, String pietra, String pietra2, String mattoni, String mattoni2, String cesello,
                                             String muro, String scala, String lastra, String tronco, String foglie, String pianta, String luce) {
        Map<String, String> m = mappa("grass_block", erba, "moss_block", erba, "podzol", erba, "dirt", terra, "stone", pietra, "deepslate", pietra, "andesite", pietra2, "cobblestone", pietra2,
            "tuff", pietra2, "polished_andesite", pietra2, "smooth_stone", pietra2, "stone_bricks", mattoni, "cracked_stone_bricks", mattoni2, "mossy_stone_bricks", mattoni2,
            "chiseled_stone_bricks", cesello, "stone_brick_wall", muro, "stone_brick_stairs", scala, "stone_brick_slab", lastra, "lantern", luce);
        for (String l : new String[] {"oak", "birch", "spruce", "cherry"}) { m.put(l + "_log", tronco); m.put(l + "_leaves", foglie); }
        for (String f : new String[] {"short_grass", "fern", "dandelion", "poppy", "cornflower", "oxeye_daisy", "azure_bluet"}) m.put(f, pianta);
        return m;
    }
    static final Map<String, String> T_GIUNGLA = tutti("grass_block", "dirt", "stone", "mossy_cobblestone", "mossy_stone_bricks", "cracked_stone_bricks", "chiseled_stone_bricks",
        "mossy_stone_brick_wall", "mossy_stone_brick_stairs", "mossy_stone_brick_slab", "jungle_log", "jungle_leaves", "fern", "lantern");
    static final Map<String, String> T_MARE = tutti("sand", "sandstone", "sandstone", "prismarine", "prismarine_bricks", "dark_prismarine", "sea_lantern",
        "prismarine_wall", "prismarine_brick_stairs", "prismarine_brick_slab", "stripped_jungle_log", "jungle_leaves", "dead_bush", "lantern");
    static final Map<String, String> T_CILIEGI = tutti("grass_block", "dirt", "stone", "calcite", "polished_diorite", "diorite", "chiseled_quartz_block",
        "diorite_wall", "polished_diorite_stairs", "polished_diorite_slab", "cherry_log", "cherry_leaves", "pink_tulip", "lantern");
    static final Map<String, String> T_NEON = tutti("black_concrete", "gray_concrete", "gray_concrete", "light_gray_concrete", "gray_concrete", "cyan_concrete", "magenta_concrete",
        "polished_blackstone_wall", "polished_blackstone_stairs", "polished_blackstone_slab", "black_concrete", "purple_stained_glass", "air", "sea_lantern");

    /** monumento da mettere intorno (solo per le mappe nuove) */
    private Tema contorno;

    /** sceglie a caso: le varianti di prima (senza = esclusa) o una delle 4 nuove */
    private void variante(Map<String, String> senza) {
        java.util.List<Map<String, String>> l = new java.util.ArrayList<>();
        l.add(null); l.add(NETHER); l.add(INVERNO); l.add(END);
        l.remove(senza);
        l.add(T_GIUNGLA); l.add(T_MARE); l.add(T_CILIEGI); l.add(T_NEON);
        tinta = l.get(scelta >= 0 ? scelta % l.size() : rnd.nextInt(l.size()));
        contorno = tinta == T_GIUNGLA ? Tema.GIUNGLA : tinta == T_MARE ? Tema.PIRATI : tinta == T_CILIEGI ? Tema.GIAPPONE : tinta == T_NEON ? Tema.NEON : null;
    }

    private void set(int x, int yy, int z, String mat) { metti(x, yy, z, tinto(mat)); }

    /** blocco con proprietà, es. "oak_stairs[facing=north]" */
    private void setData(int x, int yy, int z, String data) {
        int q = data.indexOf('[');
        String base = q < 0 ? data : data.substring(0, q), t = tinto(base);
        // se il tema lo cambia con un blocco senza quelle proprieta ci pensa DuelliPlugin a toglierle
        metti(x, yy, z, t + (q < 0 ? "" : data.substring(q)));
    }

    private boolean aria(int x, int yy, int z) { return blocco(x, yy, z).equals("air"); }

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
            String sotto = blocco(x, t, z);
            if (!sotto.equals(tinto("grass_block")) && !sotto.equals(tinto("moss_block")) && !sotto.equals(tinto("podzol"))) continue;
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
            case COMBO -> tema(Tema.COLOSSEO, Tema.END, Tema.GIAPPONE, Tema.NEON, Tema.VULCANO, Tema.PIRATI, Tema.NEVE);
            case COMBO18 -> tema(Tema.COLOSSEO, Tema.GIAPPONE, Tema.ROVINE, Tema.NETHER, Tema.NEON, Tema.VULCANO, Tema.PIRATI, Tema.GIUNGLA);
            case ASCIA_SCUDO -> tema(Tema.COLOSSEO, Tema.ROVINE, Tema.GIAPPONE, Tema.DESERTO, Tema.PIRATI, Tema.VULCANO, Tema.NEVE, Tema.GIUNGLA);
            case SPADA -> tema(Tema.COLOSSEO, Tema.NETHER, Tema.END, Tema.GIAPPONE, Tema.NEVE, Tema.VULCANO, Tema.NEON, Tema.GIUNGLA);
            case SOUP -> tema(Tema.COLOSSEO, Tema.ROVINE, Tema.DESERTO, Tema.FUNGHI, Tema.PIRATI, Tema.NEVE, Tema.GIUNGLA);
            case NODEBUFF -> tema(Tema.COLOSSEO, Tema.NETHER, Tema.END, Tema.GIAPPONE, Tema.NEON, Tema.VULCANO, Tema.NEVE, Tema.FUNGHI);
            case BRIDGE -> bridge();
            case BATTLE_RUSH -> { variante(INVERNO); bridge(); monumentiVolanti(29); }
            case ORBITAL -> tema(Tema.COLOSSEO, Tema.ROVINE, Tema.DESERTO, Tema.NETHER, Tema.VULCANO, Tema.NEVE, Tema.PIRATI, Tema.NEON);
            case CLASSICO -> tema(Tema.ROVINE, Tema.GIAPPONE, Tema.COLOSSEO, Tema.DESERTO, Tema.NETHER, Tema.NEVE, Tema.GIUNGLA, Tema.PIRATI, Tema.FUNGHI);
            case GAPPLE -> tema(Tema.NETHER, Tema.END, Tema.COLOSSEO, Tema.GIAPPONE, Tema.VULCANO, Tema.NEON, Tema.PIRATI, Tema.FUNGHI);
            case COBWEB -> tema(Tema.ROVINE, Tema.NETHER, Tema.DESERTO, Tema.GIUNGLA, Tema.FUNGHI, Tema.VULCANO, Tema.NEVE);
            case ARCO -> tema(Tema.ROVINE, Tema.DESERTO, Tema.GIAPPONE, Tema.GIUNGLA, Tema.NEVE, Tema.PIRATI, Tema.NEON);
            case MACE, MACE_SPEAR, MACE_ELYTRA -> romana();
            case CRYSTAL -> { variante(null); crystal(); }
            case UHC -> { variante(NETHER); uhc(); }
            case BEDWARS -> { variante(null); bedwars(); monumentiVolanti(31); }
        }
    }

    private void tema(Tema... scelte) {
        switch (scelte[scelta >= 0 ? scelta % scelte.length : rnd.nextInt(scelte.length)]) {
            case COLOSSEO -> colosseo(true);
            case ROVINE -> rovine();
            case GIAPPONE -> giappone();
            case NETHER -> nether();
            case END -> end(true, false);
            case DESERTO -> deserto();
            case NEVE -> neve();
            case GIUNGLA -> giungla();
            case PIRATI -> pirati();
            case VULCANO -> vulcano();
            case FUNGHI -> funghi();
            case NEON -> neon();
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
                    int rot = switch (direzione(x, z)) { case "east" -> 12; case "west" -> 4; case "south" -> 0; default -> 8; };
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

    // ---------- ARENA ROMANA: campo di sabbia piatto all'aperto, gradinate piene di gente tutto intorno ----------

    private void romana() {
        final double rm = raggioCampo(r);
        final int file = 12, inizio = y + 4;                  // prima fila sopra il muro del campo
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double dist = Math.hypot(x, z);
            if (dist > rm + 16.5) continue;
            double gradi = Math.toDegrees(Math.atan2(z, x));
            // sotto: guscio di roccia che si stringe, come un'isola nel cielo
            int fondo = y - 6 - (int) ((rm + 16.5 - dist) * 0.45);
            for (int yy = fondo; yy < fondo + 3; yy++) set(x, yy, z, rnd.nextInt(5) == 0 ? "andesite" : "stone");
            if (dist <= rm) {
                // campo: tutto alla stessa altezza, nessun ostacolo
                boolean riga = Math.abs(dist - 7) < 0.5 || Math.abs(dist - (rm - 2)) < 0.5;
                set(x, y, z, riga ? "smooth_sandstone" : "sand");
                set(x, y - 1, z, "sandstone"); set(x, y - 2, z, "sandstone");
                set(x, y - 3, z, dentro(x, z) ? "bedrock" : "sandstone");
                setH(x, z, y);
                continue;
            }
            for (int yy = y - 3; yy <= y; yy++) set(x, yy, z, "sandstone");
            if (dist <= rm + 1) {
                // muro del campo, con i cancelli dei gladiatori sui quattro lati
                boolean cancello = Math.min(Math.abs(x), Math.abs(z)) <= 2;
                for (int k = 1; k <= 3; k++) {
                    if (cancello && k < 3) { set(x, y + k, z, "iron_bars"); continue; }
                    set(x, y + k, z, k == 2 ? "red_terracotta" : k == 3 ? "chiseled_sandstone" : "smooth_sandstone");
                }
                set(x, y + 4, z, "smooth_sandstone_slab");
                setH(x, z, y + 4);
                continue;
            }
            int fila = (int) (dist - rm - 1);
            if (fila < file) {
                int top = inizio + fila;
                set(x, top - 1, z, "sandstone"); set(x, top - 2, z, "sandstone");
                boolean passaggio = fila == 6;                                     // corridoio a meta tribuna
                double a = Math.abs(((gradi % 30) + 30) % 30 - 15) * Math.PI / 180 * dist; // distanza dalla scala piu vicina
                boolean scala = a < 1.1;
                String dir = direzione(x, z);
                if (passaggio) set(x, top, z, "smooth_red_sandstone");
                else if (scala) set(x, top, z, "red_concrete");
                else setData(x, top, z, "sandstone_stairs[facing=" + dir + "]");
                setH(x, z, top);
                if (!passaggio && !scala && rnd.nextInt(100) < 72) {
                    if (fila == 1 && pubblico.size() < 40 && rnd.nextInt(3) == 0) pubblico.add(new double[] {x, top + 1, z, versoCentro(x, z), rnd.nextInt(TOGHE.length)});
                    else persona(x, top + 1, z);
                }
                if (passaggio && (Math.floorMod((int) Math.round(gradi), 15) == 0) && !scala) setData(x, top + 1, z, "lantern[hanging=false]");
                continue;
            }
            // galleria in cima: colonne bianche, archi e stendardi rossi, aperta verso il cielo
            int cima = inizio + file;
            double passo = ((gradi % 8) + 8) % 8, arco = Math.min(passo, 8 - passo) * Math.PI / 180 * dist;
            boolean colonna = arco < 0.75;
            set(x, cima, z, "smooth_sandstone"); set(x, cima - 1, z, "sandstone");
            if (dist > rm + 15) {
                // facciata esterna con due piani di archi
                for (int yy = y - 3; yy < cima; yy++) {
                    int p = Math.floorMod(yy - y, 8);
                    boolean vano = !colonna && yy > y && p >= 1 && p <= 5 && !(p == 5 && arco < 1.6);
                    if (!vano) set(x, yy, z, p == 7 ? "cut_sandstone" : colonna ? "quartz_pillar" : "smooth_sandstone");
                    else set(x, yy, z, p == 1 ? "sandstone_wall" : "air");
                }
                for (int k = 1; k <= 7; k++) {
                    if (k == 7) set(x, cima + k, z, "smooth_sandstone");
                    else if (k == 6) set(x, cima + k, z, "chiseled_sandstone");
                    else if (colonna) set(x, cima + k, z, "quartz_pillar");
                    else if (k == 5 && arco < 1.6) set(x, cima + k, z, "smooth_sandstone");
                }
                set(x, cima + 8, z, ((x + z) & 1) == 0 ? "sandstone_wall" : "smooth_sandstone_slab");
            } else if (dist <= rm + 14) {
                if (!colonna && rnd.nextInt(100) < 45) persona(x, cima + 1, z);
            }
            setH(x, z, cima);
        }
        // bandiere rosse sopra le colonne, tutto intorno
        for (int g = 0; g < 360; g += 24) {
            int x = (int) Math.round(Math.cos(Math.toRadians(g)) * (rm + 15.6)), z = (int) Math.round(Math.sin(Math.toRadians(g)) * (rm + 15.6));
            int b = inizio + file + 9;
            for (int k = 0; k < 6; k++) set(x, b + k, z, k == 5 ? "gold_block" : "dark_oak_fence");
            int tx = Math.abs(z) > Math.abs(x) ? 1 : 0, tz = 1 - tx;
            for (int i = 1; i <= 3; i++) for (int k = 2; k <= 4; k++) set(x + tx * i, b + k, z + tz * i, "red_wool");
        }
        // bracieri sul muro del campo
        for (int g = 15; g < 360; g += 30) {
            int x = (int) Math.round(Math.cos(Math.toRadians(g)) * (rm + 0.6)), z = (int) Math.round(Math.sin(Math.toRadians(g)) * (rm + 0.6));
            set(x, y + 4, z, "chiseled_sandstone"); setData(x, y + 5, z, "campfire[lit=true,signal_fire=false]");
        }
        palcoImperatore((int) Math.ceil(rm));
        partenze();
    }

    private static final String[] TOGHE = {"white", "white", "white", "white", "white", "red", "yellow", "light_gray", "orange", "purple", "light_blue"};

    /** dove deve guardare chi sta qui per vedere il centro (gradi come nel gioco) */
    private static float versoCentro(double x, double z) { return (float) Math.toDegrees(Math.atan2(x, -z)); }

    /** una persona del pubblico: vestito e testa girata verso il centro */
    private void persona(int x, int yy, int z) {
        metti(x, yy, z, TOGHE[rnd.nextInt(TOGHE.length)] + "_wool");
        // la testa in terra guarda dalla parte opposta al suo numero
        int rot = Math.floorMod(Math.round((versoCentro(x, z) + 180f) / 22.5f), 16);
        metti(x, yy + 1, z, "player_head[rotation=" + rot + "]");
    }

    /** palco dell'imperatore: quarzo, oro e tende viola, sul lato est */
    private void palcoImperatore(int bordo) {
        int x0 = bordo + 1, x1 = bordo + 9, piano = y + 6;
        for (int x = x0; x <= x1; x++) for (int z = -6; z <= 6; z++) {
            for (int yy = y + 1; yy <= y + 24; yy++) set(x, yy, z, "air");
            for (int yy = y + 1; yy < piano; yy++) set(x, yy, z, x == x0 ? (yy == y + 3 ? "gold_block" : "smooth_quartz") : "sandstone");
            set(x, piano, z, Math.abs(z) <= 1 ? "red_wool" : "smooth_quartz");
            if (x == x0) set(x, piano + 1, z, "quartz_slab");
            // fianchi e fondo chiusi, tetto viola col bordo d'oro
            if (Math.abs(z) == 6 && (x - x0) % 4 == 0) for (int k = 1; k <= 7; k++) set(x, piano + k, z, "quartz_pillar");
            if (x == x1) for (int k = 1; k <= 7; k++) set(x, piano + k, z, Math.abs(z) % 3 == 0 ? "quartz_pillar" : "purple_wool");
            boolean orlo = x == x0 || Math.abs(z) == 6;
            set(x, piano + 8, z, orlo ? "gold_block" : "purple_wool");
        }
        // trono e imperatore, con quattro senatori ai lati
        int t = x0 + 3; piano++;
        for (int z = -1; z <= 1; z++) { set(t, piano, z, "smooth_quartz"); set(t + 1, piano, z, "smooth_quartz"); set(t, piano + 1, z, "gold_block"); set(t + 1, piano + 1, z, "gold_block"); set(t + 1, piano + 2, z, "gold_block"); set(t + 1, piano + 3, z, "gold_block"); }
        metti(t, piano + 2, 0, "purple_wool"); metti(t, piano + 3, 0, "player_head[rotation=4]");
        piano--;
        for (int z : new int[] {-4, -3, 3, 4}) { metti(t - 1, piano + 1, z, z % 2 == 0 ? "white_wool" : "red_wool"); metti(t - 1, piano + 2, z, "player_head[rotation=4]"); }
    }

    // ---------- NEVE ----------

    private void neve() {
        isola((x, z, t) -> Math.abs(x) <= 1 && dentro(x, z) ? scegli("cobblestone", "stone_bricks", "andesite") : rnd.nextInt(12) == 0 ? "calcite" : "snow_block", "dirt", "stone", 1.6, 3, true);
        cinta("stripped_spruce_log", "spruce_log", "spruce_fence", 2, false, "lantern[hanging=false]");
        coperture("packed_ice", "snow_block", "spruce_log");
        for (int i = 0; i < 26; i++) { int[] p = puntoFuori(); abete(p[0], p[1], 6 + rnd.nextInt(5)); }
        for (int i = 0; i < 8; i++) { int[] p = puntoFuori(); int b = h(p[0], p[1]) + 1, a = 4 + rnd.nextInt(6); for (int k = 0; k < a; k++) set(p[0], b + k, p[1], k > a - 3 ? "blue_ice" : "packed_ice"); }
        monumenti(Tema.NEVE);
        partenze();
    }

    private void abete(int x, int z, int alto) {
        if (!nellaMappa(x, z)) return;
        int b = h(x, z) + 1;
        for (int k = 0; k < alto; k++) set(x, b + k, z, "spruce_log");
        for (int k = 2; k <= alto + 1; k++) {
            int g = k > alto ? 0 : Math.min(3, (alto + 1 - k) / 2 + (k % 2));
            for (int dx = -g; dx <= g; dx++) for (int dz = -g; dz <= g; dz++) if (Math.abs(dx) + Math.abs(dz) <= g + 1 && aria(x + dx, b + k, z + dz)) {
                setData(x + dx, b + k, z + dz, "spruce_leaves[persistent=true]");
                if (aria(x + dx, b + k + 1, z + dz) && g > 0 && Math.abs(dx) + Math.abs(dz) >= g) setData(x + dx, b + k + 1, z + dz, "snow[layers=1]");
            }
        }
    }

    // ---------- GIUNGLA (tempio maya) ----------

    private void giungla() {
        isola((x, z, t) -> Math.abs(x) <= 1 && dentro(x, z) ? scegli("mossy_cobblestone", "mossy_stone_bricks", "cobblestone") : rnd.nextInt(5) == 0 ? "moss_block" : "grass_block", "dirt", "stone", 1.8, 3, true);
        cinta("mossy_cobblestone", "mossy_stone_bricks", null, 3, true, null);
        coperture("mossy_cobblestone", "mossy_stone_bricks", "jungle_log");
        for (int i = 0; i < 24; i++) { int[] p = puntoFuori(); albero(p[0], p[1], "jungle_log", "jungle_leaves", 7 + rnd.nextInt(5)); }
        for (int i = 0; i < 16; i++) { int[] p = puntoFuori(); if (aria(p[0], h(p[0], p[1]) + 1, p[1])) set(p[0], h(p[0], p[1]) + 1, p[1], scegli("melon", "jungle_leaves[persistent=true]", "azalea")); }
        monumenti(Tema.GIUNGLA);
        fiori(320, "short_grass", "fern", "fern", "blue_orchid", "short_grass");
        partenze();
    }

    // ---------- SPIAGGIA DEI PIRATI ----------

    private void pirati() {
        isola((x, z, t) -> Math.abs(x) <= 1 && dentro(x, z) ? "spruce_planks" : !dentro(x, z) && Math.max(Math.abs(x), Math.abs(z)) > r + 3 ? "sand" : rnd.nextInt(14) == 0 ? "gravel" : "sand", "sandstone", "sandstone", 0, 3, false);
        cinta("stripped_spruce_log", "spruce_planks", "spruce_fence", 1, false, null);
        // mare intorno al campo (l'ultima fila di sabbia lo tiene fermo)
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            int m = Math.max(Math.abs(x), Math.abs(z));
            if (m < r + 3 || aria(x, y, z) || aria(x + 2, y, z) || aria(x - 2, y, z) || aria(x, y, z + 2) || aria(x, y, z - 2)) continue;
            set(x, y, z, "water"); set(x, y - 1, z, rnd.nextInt(6) == 0 ? "sea_lantern" : "sand");
        }
        coperture("barrel", "spruce_planks", "stripped_spruce_log");
        monumenti(Tema.PIRATI);
        for (int i = 0; i < 12; i++) { int[] p = puntoFuori(); if (blocco(p[0], y, p[1]).equals("water") && aria(p[0], y + 1, p[1])) { set(p[0], y, p[1], "sand"); palma(p[0], p[1]); } }
        partenze();
    }

    // ---------- VULCANO ----------

    private void vulcano() {
        isola((x, z, t) -> Math.abs(x) <= 1 && dentro(x, z) ? "polished_blackstone" : scegli("smooth_basalt", "smooth_basalt", "blackstone", "deepslate"), "basalt", "blackstone", 0, 3, false);
        cinta("polished_blackstone_bricks", "cracked_polished_blackstone_bricks", "polished_blackstone_wall", 2, false, null);
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            int m = Math.max(Math.abs(x), Math.abs(z));
            if ((m == r + 3 || m == r + 4) && !aria(x, y, z)) { set(x, y, z, "lava"); set(x, y - 1, z, "blackstone"); }
        }
        coperture("blackstone", "smooth_basalt", "basalt");
        for (int i = 0; i < 18; i++) { int[] p = puntoFuori(); int b = h(p[0], p[1]) + 1, a = 2 + rnd.nextInt(5); for (int k = 0; k < a; k++) set(p[0], b + k, p[1], k == a - 1 && rnd.nextInt(3) == 0 ? "shroomlight" : "basalt"); }
        monumenti(Tema.VULCANO);
        partenze();
    }

    // ---------- FUNGHI GIGANTI ----------

    private void funghi() {
        isola((x, z, t) -> Math.abs(x) <= 1 && dentro(x, z) ? "dirt_path" : rnd.nextInt(9) == 0 ? "podzol" : "mycelium", "dirt", "stone", 1.8, 3, true);
        cinta("mushroom_stem", "stripped_birch_log", null, 1, false, null);
        coperture("mushroom_stem", "brown_mushroom_block", "mushroom_stem");
        for (int i = 0; i < 14; i++) { int[] p = puntoFuori(); fungo(p[0], p[1], 4 + rnd.nextInt(5), 2, rnd.nextBoolean()); }
        monumenti(Tema.FUNGHI);
        for (int i = 0; i < 120; i++) { int[] p = rnd.nextInt(3) == 0 ? puntoLibero(3) : puntoFuori(); int b = h(p[0], p[1]); if (aria(p[0], b + 1, p[1]) && blocco(p[0], b, p[1]).equals("mycelium")) set(p[0], b + 1, p[1], scegli("red_mushroom", "brown_mushroom")); }
        partenze();
    }

    private void fungo(int x, int z, int alto, int g, boolean rosso) {
        int b = h(x, z) + 1;
        for (int k = 0; k < alto; k++) set(x, b + k, z, "mushroom_stem");
        String c = rosso ? "red_mushroom_block" : "brown_mushroom_block";
        for (int dx = -g; dx <= g; dx++) for (int dz = -g; dz <= g; dz++) {
            boolean angolo = Math.abs(dx) == g && Math.abs(dz) == g, orlo = Math.abs(dx) == g || Math.abs(dz) == g;
            if (!angolo) set(x + dx, b + alto, z + dz, rosso && !orlo ? "shroomlight" : c);
            if (rosso && orlo && !angolo) { set(x + dx, b + alto - 1, z + dz, c); }
            if (rosso && !orlo) set(x + dx, b + alto + 1, z + dz, rnd.nextInt(5) == 0 ? "white_wool" : c);
        }
    }

    // ---------- CITTA NEON ----------

    private void neon() {
        isola((x, z, t) -> {
            if (!dentro(x, z)) return "gray_concrete";
            if (Math.abs(x) == 1) return "magenta_concrete";
            if (x == 0) return "black_concrete";
            if (Math.floorMod(x, 6) == 3 && Math.floorMod(z, 6) == 3) return "sea_lantern";
            return Math.floorMod(x, 6) == 3 || Math.floorMod(z, 6) == 3 ? "cyan_concrete" : "black_concrete";
        }, "gray_concrete", "gray_concrete", 0, 3, false);
        cinta("black_concrete", "gray_concrete", "magenta_stained_glass", 2, false, "sea_lantern");
        coperture("black_concrete", "cyan_stained_glass", "gray_concrete");
        monumenti(Tema.NEON);
        for (int i = 0; i < 9; i++) { int[] p = puntoFuori(); if (aria(p[0], y + 1, p[1])) { for (int k = 1; k <= 4; k++) set(p[0], y + k, p[1], "gray_concrete"); set(p[0], y + 5, p[1], scegli("sea_lantern", "shroomlight", "pearlescent_froglight")); } }
        partenze();
    }

    /** qualche riparo basso dentro l'arena, solo per i kit che li vogliono (arco, cobweb, ...) */
    private void coperture(String a, String b, String palo) {
        if (pulito()) return;
        int n = vuoleCoperture() ? 9 : d.kit == Kit.COMBO || d.kit == Kit.COMBO18 || d.kit == Kit.ORBITAL ? 0 : 4;
        for (int i = 0; i < n; i++) { int[] p = puntoLibero(7); if (i % 2 == 0) muretto(p[0], p[1], a); else colonna(p[0], p[1], 4, palo, b, true); }
        if (d.kit == Kit.COBWEB) for (int i = 0; i < 18; i++) { int[] p = puntoLibero(4); if (aria(p[0], h(p[0], p[1]) + 1, p[1])) set(p[0], h(p[0], p[1]) + 1, p[1], "cobweb"); }
    }

    // ---------- monumenti intorno al campo: danno il carattere alla mappa ----------

    private void monumenti(Tema t) {
        int m = r + 7, q = Math.max(6, r / 2);
        int[][] posti = r < 14 ? new int[][] {{m, 0}, {-m, 0}, {0, m}, {0, -m}} : new int[][] {{m, 0}, {-m, 0}, {q, m}, {-q, -m}, {-q, m}, {q, -m}};
        for (int[] p : posti) monumento(t, p[0], p[1], 4);
    }

    /** libera lo spazio e costruisce; g = meta larghezza (4 = 9x9) */
    private void monumento(Tema t, int x, int z, int g) {
        int b = h(x, z);
        for (int dx = -g; dx <= g; dx++) for (int dz = -g; dz <= g; dz++) {
            if (!nellaMappa(x + dx, z + dz) || dentro(x + dx, z + dz) && !d.kit.portali() && !d.kit.bedwars() && !d.kit.sumo()) continue;
            for (int k = 1; k <= 22; k++) set(x + dx, b + k, z + dz, "air");
        }
        Map<String, String> prima = tinta; tinta = null; // i monumenti hanno i loro colori
        switch (t) {
            case GIUNGLA -> piramide(x, b, z, g);
            case NEVE -> igloo(x, b, z, g);
            case PIRATI -> nave(x, b, z, g);
            case VULCANO -> cono(x, b, z, g);
            case FUNGHI -> { setH(x, z, b); fungo(x, z, 9 + rnd.nextInt(5), g, rnd.nextBoolean()); }
            case NEON -> grattacielo(x, b, z, g);
            case GIAPPONE -> pagoda(x, b, z, g);
            default -> { }
        }
        tinta = prima;
    }

    private void piramide(int x, int b, int z, int g) {
        for (int k = 0; k < g; k++) {
            int l = g - k;
            for (int dx = -l; dx <= l; dx++) for (int dz = -l; dz <= l; dz++) for (int a = 1; a <= 2; a++)
                if (Math.abs(dx) == l || Math.abs(dz) == l || a == 2) {
                    boolean scala = Math.abs(dx) == 0 || Math.abs(dz) == 0;
                    set(x + dx, b + k * 2 + a, z + dz, scala ? "chiseled_stone_bricks" : scegli("mossy_stone_bricks", "mossy_cobblestone", "stone_bricks", "cracked_stone_bricks"));
                }
        }
        int c = b + g * 2;
        for (int[] p : new int[][] {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) for (int a = 1; a <= 3; a++) set(x + p[0], c + a, z + p[1], "stone_brick_wall");
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) set(x + dx, c + 4, z + dz, Math.abs(dx) == 2 || Math.abs(dz) == 2 ? "stone_brick_slab" : "gold_block");
        setData(x, c + 1, z, "campfire[lit=true,signal_fire=false]");
    }

    private void igloo(int x, int b, int z, int g) {
        for (int dx = -g; dx <= g; dx++) for (int dz = -g; dz <= g; dz++) for (int k = 1; k <= g + 1; k++) {
            double q = Math.sqrt(dx * dx + dz * dz + (k - 1) * (k - 1));
            if (q > g + 0.3 || q < g - 0.8) continue;
            boolean porta = Math.abs(x) >= Math.abs(z) ? dz == 0 && dx * x < 0 : dx == 0 && dz * z < 0;
            if (porta && k <= 2) continue;
            set(x + dx, b + k, z + dz, k == 2 && (dx + dz) % 3 == 0 ? "light_blue_stained_glass" : k == g + 1 ? "packed_ice" : "snow_block");
        }
        setData(x, b + 1, z, "campfire[lit=true,signal_fire=false]");
    }

    /** nave con l'albero e le vele, girata lungo il bordo del campo */
    private void nave(int x, int b, int z, int g) {
        boolean lungoZ = Math.abs(x) >= Math.abs(z);
        int lungo = g + 3;
        for (int i = -lungo; i <= lungo; i++) {
            int largo = Math.abs(i) >= lungo - 1 ? (Math.abs(i) == lungo ? 0 : 1) : 2;
            for (int j = -largo; j <= largo; j++) {
                boolean bordo = Math.abs(j) == largo || Math.abs(i) == lungo;
                asse(x, z, i, j, b, "spruce_planks", lungoZ);
                asse(x, z, i, j, b + 1, bordo ? "dark_oak_planks" : "spruce_planks", lungoZ);
                if (bordo) { asse(x, z, i, j, b + 2, "dark_oak_planks", lungoZ); asse(x, z, i, j, b + 3, Math.abs(i) > lungo - 3 ? "dark_oak_planks" : "dark_oak_fence", lungoZ); }
                else if (i > lungo - 4) asse(x, z, i, j, b + 3, "spruce_planks", lungoZ); // cassero
            }
        }
        for (int m : new int[] {-3, 2}) {
            int alto = m < 0 ? 12 : 14;
            for (int k = 2; k <= alto; k++) asse(x, z, m, 0, b + k, "spruce_log", lungoZ);
            for (int j = -3; j <= 3; j++) for (int k = 6; k <= alto - 2; k++) if (Math.abs(j) <= 3 - (k > alto - 3 ? 1 : 0)) asse(x, z, m + 1, j, b + k, k % 3 == 0 ? "red_wool" : "white_wool", lungoZ);
            asse(x, z, m, 0, b + alto + 1, "black_wool", lungoZ); asse(x, z, m - 1, 0, b + alto + 1, "black_wool", lungoZ);
        }
        asse(x, z, lungo, 0, b + 4, "lantern[hanging=false]", lungoZ);
    }
    private void asse(int x, int z, int i, int j, int yy, String m, boolean lungoZ) { int a = lungoZ ? x + j : x + i, c = lungoZ ? z + i : z + j; if (nellaMappa(a, c)) set(a, yy, c, m); }

    private void cono(int x, int b, int z, int g) {
        for (int dx = -g; dx <= g; dx++) for (int dz = -g; dz <= g; dz++) {
            double q = Math.hypot(dx, dz);
            if (q > g + 0.4) continue;
            int alto = q < 1.2 ? 10 : q < 2.1 ? 12 : (int) Math.round(12 - (q - 1.6) * 3.6) + rnd.nextInt(2);
            for (int k = 1; k <= alto; k++) set(x + dx, b + k, z + dz, k >= alto - 1 && rnd.nextInt(4) == 0 ? "magma_block" : scegli("blackstone", "basalt", "smooth_basalt", "deepslate"));
            if (q < 1.2) set(x + dx, b + 11, z + dz, "lava");
        }
    }

    private void grattacielo(int x, int b, int z, int g) {
        int l = g - 1, alto = 13 + rnd.nextInt(8);
        String luce = scegli("cyan", "magenta", "purple", "lime", "orange");
        for (int k = 1; k <= alto; k++) for (int dx = -l; dx <= l; dx++) for (int dz = -l; dz <= l; dz++) {
            boolean lato = Math.abs(dx) == l || Math.abs(dz) == l, spigolo = Math.abs(dx) == l && Math.abs(dz) == l;
            if (!lato && k != alto) continue;
            boolean finestra = k % 3 != 0 && !spigolo;
            set(x + dx, b + k, z + dz, spigolo ? luce + "_concrete" : finestra ? (rnd.nextInt(3) == 0 ? "sea_lantern" : luce + "_stained_glass") : "black_concrete");
        }
        for (int k = 1; k <= 4 && alto + k <= 22; k++) set(x, b + alto + k, z, k == 4 ? "sea_lantern" : "iron_bars");
    }

    private void pagoda(int x, int b, int z, int g) {
        int l = g - 1, yy = b + 1;
        for (int piano = 0; piano < 3; piano++, l--) {
            for (int k = 0; k < 3; k++) for (int dx = -l; dx <= l; dx++) for (int dz = -l; dz <= l; dz++) {
                boolean lato = Math.abs(dx) == l || Math.abs(dz) == l, spigolo = Math.abs(dx) == l && Math.abs(dz) == l;
                if (lato) set(x + dx, yy + k, z + dz, spigolo ? "red_terracotta" : k == 1 && (dx + dz) % 2 == 0 ? "shroomlight" : "white_terracotta");
            }
            yy += 3;
            int s = l + 1;
            for (int dx = -s; dx <= s; dx++) for (int dz = -s; dz <= s; dz++) {
                boolean spigolo = Math.abs(dx) == s && Math.abs(dz) == s;
                set(x + dx, yy, z + dz, "dark_oak_planks");
                if (spigolo) set(x + dx, yy + 1, z + dz, "dark_oak_slab");
            }
            yy++;
        }
        for (int k = 0; k < 3; k++) set(x, yy + k, z, k == 2 ? "gold_block" : "dark_oak_fence");
    }

    /** per le mappe con le isole (Bridge, Battle Rush, BedWars): due monumenti su isole volanti ai lati, fuori dal gioco */
    private void monumentiVolanti(int x) {
        if (contorno == null) return;
        for (int s = -1; s <= 1; s += 2) {
            isolaVolante(s * x, 0, -7, 6, "grass_block");
            setH(s * x, 0, y - 7);
            monumento(contorno, s * x, 0, 4);
        }
    }

    // ---------- UHC: natura vera ----------
    private void uhc() {
        if (tinta == T_MARE) { uhcPiatta(); return; }
        isola((x, z, t) -> rnd.nextInt(16) == 0 ? "podzol" : "grass_block", "dirt", "stone", 5.0, 6, true);
        lago(rnd.nextBoolean() ? r / 2 : -r / 2, 0, 3, false);
        for (int i = 0; i < 10; i++) { int[] p = puntoLibero(7); albero(p[0], p[1], rnd.nextBoolean() ? "oak_log" : "birch_log", "oak_leaves", 5); }
        for (int i = 0; i < 26; i++) { int[] p = puntoFuori(); albero(p[0], p[1], "spruce_log", "spruce_leaves", 6); }
        for (int i = 0; i < 6; i++) { int[] p = puntoLibero(5); roccia(p[0], p[1], "cobblestone", "mossy_cobblestone", "stone", "andesite"); }
        for (int i = 0; i < 8; i++) { int[] p = puntoLibero(4); cespuglio(p[0], p[1], "oak_leaves"); }
        fiori(300, "short_grass", "short_grass", "short_grass", "fern", "dandelion", "poppy", "cornflower", "oxeye_daisy");
        if (contorno != null) monumenti(contorno);
        partenze();
    }

    /** UHC in spiaggia: campo tutto piatto e vuoto, palme e navi solo fuori dal bordo */
    private void uhcPiatta() {
        isola((x, z, t) -> "grass_block", "dirt", "stone", 0, 6, false);
        int m = r + 6;
        for (int[] p : new int[][] {{m, -m + 6}, {-m, m - 6}, {m - 6, m}, {-m + 6, -m}, {m, m / 2}, {-m, -m / 2}}) albero(p[0], p[1], "oak_log", "oak_leaves", 6);
        monumento(Tema.PIRATI, r + 7, 0, 4);
        monumento(Tema.PIRATI, -r - 7, 0, 4);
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
        if (contorno != null) for (int[] p : new int[][] {{13, 0}, {-13, 0}, {0, 14}, {0, -14}}) monumento(contorno, p[0], p[1], 3);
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

    // ---------- THE BRIDGE: due templi sulle nuvole, uno rosso e uno blu, e in mezzo il muro-ponte ----------
    private void bridgeClassico() {
        tempio("red", -1);
        tempio("blue", 1);
        // il ponte: largo 1, alto 5, meta rosso e meta blu, con la riga chiara al centro
        for (int z = -10; z <= 10; z++) for (int k = 0; k <= 4; k++)
            set(0, y - k, z, z == 0 ? "light_gray_concrete" : z < 0 ? "red_terracotta" : "blue_terracotta");
        d.spawnA = new Location(w, cx + 0.5, y + 1, -BRIDGE_Z + 3.5, 0f, 0f);
        d.spawnB = new Location(w, cx + 0.5, y + 1, BRIDGE_Z - 2.5, 180f, 0f);
    }

    /** v = -1 tempio di A (z negativi), +1 tempio di B. "a" = distanza dal centro della mappa */
    private void tempio(String colore, int v) {
        String fronte = v < 0 ? "south" : "north";
        // pavimento e due gradini tutto intorno
        for (int g = 2; g >= 0; g--) for (int x = -7 - g; x <= 7 + g; x++) for (int a = 11 - g; a <= 27 + g; a++) {
            boolean bordo = Math.abs(x) == 7 + g || a == 11 - g || a == 27 + g;
            String mat = g == 0 && !bordo ? (((x + a) & 1) == 0 ? "smooth_quartz" : "polished_diorite") : "smooth_quartz";
            if (g == 0 && !bordo && Math.abs(x) <= 1) mat = colore + "_terracotta";
            set(x, y - g, v * a, mat);
        }
        // nuvola sotto, che si stringe
        for (int x = -8; x <= 8; x++) for (int a = 11; a <= 28; a++) {
            double f = Math.hypot(x / 9.0, (a - 19.5) / 9.5);
            int giu = (int) Math.round((1.1 - f) * 10 + (rumore(x * 2, a) - 0.5) * 4);
            for (int k = 0; k < giu; k++) set(x, y - 3 - k, v * a, k % 2 == 0 ? "white_concrete" : "snow_block");
        }
        // colonne intorno (davanti il centro resta libero) e trave sopra
        for (int x = -6; x <= 6; x++) for (int a = 12; a <= 26; a++) {
            boolean lato = Math.abs(x) == 6, testa = a == 12 || a == 26;
            if (!lato && !testa) continue;
            for (int k = 7; k <= 8; k++) set(x, y + k, v * a, k == 7 ? "smooth_quartz" : "quartz_bricks");
            boolean col = lato ? a % 2 == 0 : Math.abs(x) == 4 || Math.abs(x) == 2 && a == 26;
            if (col) {
                set(x, y + 1, v * a, "chiseled_quartz_block");
                for (int k = 2; k <= 5; k++) set(x, y + k, v * a, "quartz_pillar");
                set(x, y + 6, v * a, "chiseled_quartz_block");
                boolean fuoriLato = lato && a % 4 == 0 && !testa;
                if (fuoriLato) setData(x + Integer.signum(x), y + 4, v * a, colore + "_wall_banner[facing=" + (x > 0 ? "east" : "west") + "]");
                if (a == 12) setData(x, y + 4, v * 11, colore + "_wall_banner[facing=" + fronte + "]");
            } else if (a == 26) for (int k = 1; k <= 6; k++) set(x, y + k, v * a, x == 0 || k == 6 ? colore + "_wool" : "quartz_bricks"); // dietro e chiuso
        }
        // soffitto con le luci
        for (int x = -5; x <= 5; x++) for (int a = 13; a <= 25; a++)
            set(x, y + 7, v * a, Math.abs(x) == 3 && a % 4 == 0 ? "sea_lantern" : "smooth_quartz");
        // tetto a punta, col triangolo colorato davanti e dietro
        for (int a = 11; a <= 27; a++) for (int x = -8; x <= 8; x++) {
            int alto = 9 + (8 - Math.abs(x)) / 2;
            boolean mezzo = (8 - Math.abs(x)) % 2 == 0;
            set(x, y + alto, v * a, "smooth_quartz_slab");
            if (!mezzo) set(x, y + alto, v * a, "smooth_quartz");
            if (Math.abs(x) >= 7) set(x, y + 8, v * a, "smooth_quartz");
            for (int k = 9; k < alto; k++) {
                if (a == 12 || a == 26) set(x, y + k, v * a, Math.abs(x) <= 11 - k + 1 - (k - 9) && k <= 11 ? colore + "_wool" : "quartz_bricks");
                else if (k == alto - 1) set(x, y + k, v * a, "smooth_quartz");
            }
        }
        // bandiera sul tetto
        for (int k = 13; k <= 19; k++) set(0, y + k, v * 14, "quartz_pillar");
        for (int i = 1; i <= 6; i++) for (int k = 0; k < 3; k++) set(0, y + 17 + k - (i >= 4 ? 1 : 0), v * (14 + i), colore + "_wool");
        // porta 3x3 (stessa posizione di sempre: il punteggio non cambia)
        int zg = v * (BRIDGE_Z + 2);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            boolean buco = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
            set(dx, y, zg + dz, buco ? "air" : colore + "_concrete");
            set(dx, y - 1, zg + dz, buco ? "end_portal" : "obsidian");
            set(dx, y - 2, zg + dz, "obsidian");
        }
        // due bracieri ai lati del ponte
        for (int sx = -1; sx <= 1; sx += 2) {
            int x = sx * 7, z = v * 5;
            for (int g = 0; g <= 2; g++) for (int dx = -g; dx <= g; dx++) for (int dz = -g; dz <= g; dz++)
                if (g < 2 || Math.abs(dx) + Math.abs(dz) < 4) set(x + dx, y - g, z + dz, "smooth_quartz");
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(x + dx, y - 3, z + dz, "white_concrete");
            for (int k = 1; k <= 4; k++) set(x, y + k, z, "quartz_pillar");
            set(x, y + 5, z, "chiseled_quartz_block");
            setData(x, y + 6, z, (v < 0 ? "campfire" : "soul_campfire") + "[lit=true]");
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
                if (hh == yy && aria(x, y, z)) continue; // niente difesa nel vuoto
                metti(x, hh, z, mat);
                d.piazzati.add((cx + x) + "," + hh + "," + z); // la difesa si può rompere
            }
        }
    }
}
