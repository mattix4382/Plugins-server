package it.antifly;

/**
 * Serbatoio di blocchi: si riempie col tempo e si svuota camminando.
 * Uno scatto dovuto al lag ci sta dentro, chi va sempre troppo veloce lo svuota.
 */
final class Velocita {
    static final double SECONDI = 3;
    private double resto = -1, max = 1;
    private long ultimo;

    void azzera() { resto = -1; }
    boolean pieno() { return resto >= max * 0.7; }

    /** blocchi percorsi e limite in blocchi al secondo; vero se va troppo veloce */
    boolean passo(double blocchi, double limite, long ora) {
        max = limite * SECONDI;
        if (resto < 0) { resto = max; ultimo = ora; }
        resto = Math.min(max, resto + limite * Math.max(0, ora - ultimo) / 1000.0) - blocchi;
        ultimo = ora;
        if (resto >= 0) return false;
        resto = max * 0.5; // se continua, viene ripreso prima
        return true;
    }
}
