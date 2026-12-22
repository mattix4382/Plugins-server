package it.antifly;

/** Barche e animali cavalcati: guarda ogni 5 tick se restano in aria senza cadere. */
final class Mezzo {
    static final long ARIA = 2500, FINESTRA = 1000;
    static final double CADUTA = 1.5; // blocchi minimi da perdere nell'ultimo secondo
    private long inizio = -1;
    private final long[] t = new long[16];
    private final double[] y = new double[16];
    private int n;

    void azzera() { inizio = -1; n = 0; }

    boolean passo(boolean appoggiato, double quota, long ora) {
        if (appoggiato) { azzera(); return false; }
        if (inizio < 0) inizio = ora;
        t[n % 16] = ora; y[n % 16] = quota; n++;
        if (ora - inizio < ARIA) return false;
        for (int i = n - 1; i >= Math.max(0, n - 16); i--)
            if (ora - t[i % 16] >= FINESTRA) return y[i % 16] - quota < CADUTA;
        return false;
    }
}
