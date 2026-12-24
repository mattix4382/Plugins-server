package it.zonaafk;

import java.util.*;

/** La zona AFK in stile Eclipse, blocco per blocco. Niente Bukkit: si puo disegnare anche fuori dal server. */
final class Disegno {
    static final int Y = 100;               // livello del pavimento
    static final int RAGGIO = 36;
    /** chiave -> blocco ("polished_blackstone_stairs[facing=north]") */
    final Map<Long, String> blocchi = new LinkedHashMap<>();
    private final Random r = new Random(20261224);

    static long chiave(int x, int y, int z) { return ((long) (x + 512) << 40) | ((long) y << 20) | (z + 512); }
    static int x(long k) { return (int) (k >> 40) - 512; }
    static int y(long k) { return (int) (k >> 20) & 0xfffff; }
    static int z(long k) { return (int) (k & 0xfffff) - 512; }

    private void m(int x, int y, int z, String b) { blocchi.put(chiave(x, y, z), b); }
    private String c(int x, int y, int z) { return blocchi.get(chiave(x, y, z)); }
    private void aria(int x, int y, int z) { blocchi.remove(chiave(x, y, z)); }
    private String uno(String... b) { return b[r.nextInt(b.length)]; }

    Disegno() {
        isola();
        piazza();
        canale();
        colonne();
        salotti();
        alberi();
        eclissi();
        scala();
        lune();
        muri();
    }

    // ---------------- isola che galleggia ----------------
    private void isola() {
        for (int x = -RAGGIO; x <= RAGGIO; x++) for (int z = -RAGGIO; z <= RAGGIO; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d > RAGGIO + 0.3) continue;
            double onda = Math.sin(x * 0.35) * 1.8 + Math.cos(z * 0.31) * 1.8 + Math.sin((x + z) * 0.17) * 2.2;
            int giu = (int) Math.round(3 + 25 * Math.pow(1 - d / (RAGGIO + 1), 0.75) + onda * (1 - d / (RAGGIO + 4)));
            for (int k = 1; k <= Math.max(2, giu); k++) {
                String b = k <= 2 ? "polished_deepslate" : r.nextInt(26) == 0 ? "crying_obsidian" : k > giu - 3 ? uno("obsidian", "blackstone", "blackstone") : uno("deepslate", "deepslate", "blackstone", "cobbled_deepslate");
                m(x, Y - k, z, b);
            }
            // cristalli che pendono
            if (d < 26 && r.nextInt(70) == 0) { int l = 2 + r.nextInt(5); for (int k = 0; k < l; k++) m(x, Y - giu - 1 - k, z, k == l - 1 ? "amethyst_block" : "purple_stained_glass"); }
        }
    }

    // ---------------- pavimento: luna nera, corona d'oro, raggi viola ----------------
    private void piazza() {
        for (int x = -RAGGIO; x <= RAGGIO; x++) for (int z = -RAGGIO; z <= RAGGIO; z++) {
            double d = Math.sqrt(x * x + z * z), a = Math.atan2(z, x);
            if (d > RAGGIO + 0.3) continue;
            String b;
            if (d <= 13.4) {
                b = "polished_blackstone";
                for (int[] q : new int[][] {{-5, -4, 3}, {5, 3, 4}, {-4, 6, 2}, {6, -6, 2}, {0, -9, 1}, {-9, 1, 2}}) {
                    double e = Math.hypot(x - q[0], z - q[1]);
                    if (e <= q[2] + 0.3) b = e > q[2] - 0.8 ? "deepslate_tiles" : "black_concrete";
                }
            } else if (d <= 14.6) b = "ochre_froglight";
            else if (d <= 16.4) b = "gold_block";
            else if (d <= 17.5) b = "orange_concrete";
            else if (d <= 21.4) {
                double f = Math.abs(((a / (Math.PI / 8)) % 1 + 1) % 1 - 0.5);
                b = f < 0.5 - (d - 17) * 0.085 && f > (d - 17) * 0.085 ? "purple_concrete" : "polished_blackstone_bricks";
                if (f > 0.5 - 0.42 + (d - 17.5) * 0.02) b = (d < 19.5 && f > 0.36) ? "yellow_terracotta" : b;
            } else if (d <= 25.6) b = "polished_blackstone_bricks"; // qui passa il canale
            else if (d <= 26.6) b = "gilded_blackstone";
            else if (d <= 33.4) b = ((int) Math.floor(d) % 3 == 0) ? "purpur_block" : (x + z & 1) == 0 ? "polished_blackstone_bricks" : "polished_deepslate";
            else b = "chiseled_polished_blackstone";
            m(x, Y, z, b);
            // bordo basso con lanterne, aperto verso l'eclissi
            if (d > RAGGIO - 0.8) {
                boolean porta = z < 0 && Math.abs(x) <= 4;
                if (!porta) {
                    m(x, Y + 1, z, "polished_blackstone_brick_wall");
                    int g = (int) Math.round(Math.toDegrees(a) + 360) % 360;
                    if (g % 15 < 2) { m(x, Y + 1, z, "polished_blackstone"); m(x, Y + 2, z, "soul_lantern"); }
                }
            }
        }
    }

    // ---------------- anello d'acqua luminosa con 4 ponti ----------------
    private void canale() {
        for (int x = -27; x <= 27; x++) for (int z = -27; z <= 27; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d < 21.6 || d > 25.4) continue;
            if (Math.abs(x) <= 3 || Math.abs(z) <= 3) { // ponti
                m(x, Y, z, Math.abs(x) == 3 || Math.abs(z) == 3 ? "gold_block" : "purpur_block");
                continue;
            }
            m(x, Y - 2, z, "polished_deepslate");
            m(x, Y - 1, z, (x * 7 + z * 13) % 9 == 0 ? "sea_lantern" : "purple_stained_glass");
            m(x, Y, z, "water");
        }
    }

    // ---------------- 12 colonne con archi e piccole eclissi in cima ----------------
    private void colonne() {
        int n = 12;
        double rag = 30;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n + Math.PI / n;
            int px = (int) Math.round(Math.cos(a) * rag), pz = (int) Math.round(Math.sin(a) * rag);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                m(px + dx, Y + 1, pz + dz, "polished_blackstone");
                m(px + dx, Y + 12, pz + dz, "polished_blackstone");
                if (dx == 0 || dz == 0) m(px + dx, Y + 2, pz + dz, "gilded_blackstone");
                if (dx == 0 || dz == 0) m(px + dx, Y + 11, pz + dz, "gilded_blackstone");
            }
            for (int y = 2; y <= 12; y++) m(px, Y + y, pz, y % 4 == 0 ? "ochre_froglight" : "purpur_pillar");
            // piccola eclissi: palla nera con anello d'oro
            palla(px, Y + 16, pz, 2.3, "black_concrete", "black_concrete", "obsidian");
            for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) { double e = Math.hypot(dx, dz); if (e > 2.9 && e < 4.1) m(px + dx, Y + 16, pz + dz, "gold_block"); }
            m(px, Y + 13, pz, "polished_blackstone_brick_wall");
            // arco verso la colonna dopo (non davanti all'eclissi)
            double b = Math.PI * 2 * (i + 1) / n + Math.PI / n, mezzo = (a + b) / 2;
            if (Math.sin(mezzo) < -0.9) continue;
            for (int k = 0; k <= 40; k++) {
                double t = k / 40.0, q = a + (b - a) * t;
                int ax = (int) Math.round(Math.cos(q) * rag), az = (int) Math.round(Math.sin(q) * rag), ay = Y + 12 + (int) Math.round(Math.sin(t * Math.PI) * 3);
                if (c(ax, ay, az) == null) m(ax, ay, az, "polished_blackstone_bricks");
                if (c(ax, ay + 1, az) == null) m(ax, ay + 1, az, "polished_blackstone_slab[type=bottom]");
                if (k == 20) { m(ax, ay - 1, az, "chain"); m(ax, ay - 2, az, "chain"); m(ax, ay - 3, az, "soul_lantern[hanging=true]"); }
            }
        }
    }

    // ---------------- 4 salotti dove stare seduti ----------------
    private void salotti() {
        for (int[] q : new int[][] {{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) {
            int cx = q[0] * 7, cz = q[1] * 7;
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                if (Math.abs(dx) == 3 && Math.abs(dz) == 3) continue;
                m(cx + dx, Y + 1, cz + dz, (dx + dz & 1) == 0 ? "purple_carpet" : "magenta_carpet");
            }
            for (int k = -2; k <= 2; k++) {
                m(cx + q[0] * 3, Y + 1, cz + k, "purpur_stairs[facing=" + (q[0] > 0 ? "east" : "west") + "]");
                m(cx + k, Y + 1, cz + q[1] * 3, "purpur_stairs[facing=" + (q[1] > 0 ? "south" : "north") + "]");
            }
            m(cx + q[0] * 3, Y + 1, cz + q[1] * 3, "polished_blackstone"); m(cx + q[0] * 3, Y + 2, cz + q[1] * 3, "soul_lantern");
            m(cx, Y + 1, cz, "soul_campfire");
        }
        // al centro: una sfera d'eclissi che galleggia su un cristallo
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (Math.abs(dx) + Math.abs(dz) < 4) m(dx, Y + 1, dz, Math.abs(dx) + Math.abs(dz) >= 2 ? "gold_block" : "crying_obsidian");
        for (int y = 2; y <= 4; y++) m(0, Y + y, 0, "amethyst_block");
        m(0, Y + 5, 0, "purple_stained_glass");
        palla(0, Y + 8, 0, 2.3, "black_concrete", "black_concrete", "obsidian");
        for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
            double e = Math.hypot(dx, dz); int dy = (int) Math.round(dx * 0.3);
            if (e > 2.9 && e < 3.9) m(dx, Y + 8 + dy, dz, "ochre_froglight"); else if (e >= 3.9 && e < 4.9) m(dx, Y + 8 + dy, dz, "gold_block");
        }
    }

    // ---------------- alberi viola ----------------
    private void alberi() {
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i + Math.PI / 8;
            int x = (int) Math.round(Math.cos(a) * 19.3), z = (int) Math.round(Math.sin(a) * 19.3);
            if (Math.abs(x) <= 3 || Math.abs(z) <= 3) continue;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) m(x + dx, Y + 1, z + dz, dx == 0 && dz == 0 ? "rooted_dirt" : "polished_blackstone_slab[type=bottom]");
            int h = 5 + i % 3;
            for (int y = 1; y <= h; y++) m(x, Y + y, z, "dark_oak_log");
            for (int dx = -3; dx <= 3; dx++) for (int dy = -2; dy <= 3; dy++) for (int dz = -3; dz <= 3; dz++) {
                double e = Math.sqrt(dx * dx + dy * dy * 1.7 + dz * dz) + r.nextDouble() * 0.7;
                if (e > 3.3 || c(x + dx, Y + h + dy, z + dz) != null) continue;
                m(x + dx, Y + h + dy, z + dz, r.nextInt(14) == 0 ? "pearlescent_froglight" : "cherry_leaves[persistent=true]");
            }
        }
    }

    // ---------------- la grande eclissi ----------------
    private void eclissi() {
        int cy = Y + 33, cz = -62, rl = 20;
        for (int x = -46; x <= 46; x++) for (int y = -46; y <= 46; y++) {
            double d = Math.sqrt(x * x + y * y), a = Math.atan2(y, x);
            // raggi di lunghezza diversa
            double raggio = 5.5 + 8 * Math.pow(Math.abs(Math.sin(a * 6 + 0.4)), 7) + 11 * Math.pow(Math.abs(Math.cos(a * 4)), 22) + 2 * Math.sin(a * 23);
            if (d <= rl) {
                // luna nera, un po' tonda verso chi guarda
                int gobba = (int) Math.round(Math.sqrt(rl * rl - d * d) * 0.35);
                for (int k = 0; k <= gobba; k++) {
                    boolean fuori = k == gobba;
                    String b = "black_concrete";
                    if (fuori) for (int[] q : new int[][] {{-7, 6, 4}, {8, -3, 5}, {-4, -9, 3}, {3, 10, 2}, {-13, -3, 2}, {11, 8, 2}, {2, -14, 2}}) {
                        double e = Math.hypot(x - q[0], y - q[1]);
                        if (e <= q[2] + 0.3) b = e > q[2] - 0.9 ? "deepslate" : "obsidian";
                    }
                    m(x, cy + y, cz + k, b);
                }
            } else if (d <= rl + raggio) {
                double t = (d - rl) / raggio;
                String b = d <= rl + 1.6 ? "ochre_froglight" : d <= rl + 3 ? "gold_block" : t < 0.6 ? uno("shroomlight", "orange_concrete", "yellow_concrete") : uno("orange_stained_glass", "orange_concrete");
                m(x, cy + y, cz - (int) (t * 2), b);
            }
        }
        // anello di diamante: il lampo in alto a destra
        int lx = 15, ly = 15;
        for (int k = -7; k <= 7; k++) { m(lx + k, cy + ly, cz + 1, "pearlescent_froglight"); m(lx, cy + ly + k, cz + 1, "pearlescent_froglight"); }
        palla(lx, cy + ly, cz + 1, 2.4, "pearlescent_froglight", "sea_lantern", "sea_lantern");
    }

    // ---------------- passerella e terrazza per guardarla ----------------
    private void scala() {
        for (int z = -37; z >= -48; z--) for (int x = -4; x <= 4; x++) {
            boolean bordo = Math.abs(x) == 4;
            m(x, Y, z, bordo ? "gilded_blackstone" : Math.abs(x) == 0 ? "ochre_froglight" : "polished_blackstone_bricks");
            m(x, Y - 1, z, "deepslate");
            if (bordo) m(x, Y + 1, z, z % 4 == 0 ? "polished_blackstone" : "polished_blackstone_brick_wall");
            if (bordo && z % 4 == 0) m(x, Y + 2, z, "soul_lantern");
        }
        for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) {
            double d = Math.hypot(x, z);
            if (d > 8.5) continue;
            int zz = -51 + z;
            if (zz > -47 && Math.abs(x) <= 4 && c(x, Y, zz) != null) continue;
            m(x, Y, zz, d < 3 ? "black_concrete" : d < 4.2 ? "gold_block" : d < 7.4 ? "polished_blackstone_bricks" : "purpur_block");
            int giu = (int) Math.round(7 * (1 - d / 9.5));
            for (int k = 1; k <= giu + 1; k++) m(x, Y - k, zz, uno("deepslate", "blackstone"));
            if (d > 7.6 && !(z > 0 && Math.abs(x) <= 3)) m(x, Y + 1, zz, "purple_stained_glass");
        }
        for (int s : new int[] {-1, 1}) for (int k = -2; k <= 1; k++) m(s * 5, Y + 1, -51 + k, "purpur_stairs[facing=" + (s > 0 ? "east" : "west") + "]");
        // toglie quello che chiudeva il passaggio
        for (int x = -3; x <= 3; x++) for (int z = -44; z <= -33; z++) for (int y = 1; y <= 3; y++) if (Math.hypot(x, z) > RAGGIO - 1.5) aria(x, Y + y, z);
    }

    // ---------------- piccole lune nel cielo ----------------
    private void lune() {
        int[][] l = {{48, 22, 10, 5}, {-50, 30, 6, 6}, {40, -6, 38, 4}, {-42, -10, 36, 5}, {0, 40, 52, 7}, {-56, 8, -26, 4}, {57, 12, -24, 5}};
        for (int[] q : l) {
            palla(q[0], Y + q[1], q[2], q[3], "end_stone", "end_stone_bricks", "yellow_terracotta");
            int g = q[3] + 4;
            if (q[3] >= 5) for (int dx = -g; dx <= g; dx++) for (int dz = -g; dz <= g; dz++) {
                double e = Math.hypot(dx, dz);
                if (e > q[3] + 1.6 && e < q[3] + 3.4) m(q[0] + dx, Y + q[1] + (int) Math.round(dx * 0.35 + dz * 0.15), q[2] + dz, e < q[3] + 2.4 ? "purple_stained_glass" : "amethyst_block");
            }
        }
    }

    /** i muretti si collegano ai vicini (il server non lo fa da solo se si piazza senza aggiornamenti) */
    private void muri() {
        for (Map.Entry<Long, String> e : blocchi.entrySet()) {
            if (!e.getValue().equals("polished_blackstone_brick_wall")) continue;
            int x = x(e.getKey()), y = y(e.getKey()), z = z(e.getKey());
            boolean n = unisce(x, y, z - 1), s = unisce(x, y, z + 1), o = unisce(x - 1, y, z), es = unisce(x + 1, y, z);
            boolean dritto = n && s && !o && !es || o && es && !n && !s;
            e.setValue("polished_blackstone_brick_wall[north=" + l(n) + ",south=" + l(s) + ",west=" + l(o) + ",east=" + l(es) + ",up=" + !dritto + "]");
        }
    }
    private static String l(boolean b) { return b ? "low" : "none"; }
    private boolean unisce(int x, int y, int z) { String b = c(x, y, z); return b != null && (b.startsWith("polished_blackstone_brick_wall") || b.equals("polished_blackstone") || b.equals("polished_deepslate")); }

    private void palla(int cx, int cy, int cz, double rag, String... b) {
        int g = (int) Math.ceil(rag);
        for (int x = -g; x <= g; x++) for (int y = -g; y <= g; y++) for (int z = -g; z <= g; z++) {
            double d = Math.sqrt(x * x + y * y + z * z);
            if (d <= rag + 0.2 && d > rag - 1.9) m(cx + x, cy + y, cz + z, uno(b));
        }
    }
}
