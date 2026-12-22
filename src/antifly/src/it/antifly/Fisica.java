package it.antifly;

/** Confronta la caduta vera con quella di Minecraft, a gruppi di 12 movimenti. Nessuna dipendenza da Bukkit. */
final class Fisica {
    static final int GRUPPO = 12;
    private boolean partito;
    private double atteso, eccesso;
    private int n, sospetti;

    void azzera() { partito = false; n = 0; sospetti = 0; eccesso = 0; }

    /** un movimento in aria; vero se il giocatore sta volando */
    boolean passo(double dy, double soglia) {
        if (!partito) { partito = true; atteso = dy; n = 0; eccesso = 0; return false; }
        atteso = (atteso - 0.08) * 0.98; // gravita del gioco
        eccesso += dy - atteso;
        if (++n < GRUPPO) return false;
        sospetti = eccesso > soglia ? sospetti + 1 : 0;
        atteso = dy; n = 0; eccesso = 0;
        return sospetti >= 2;
    }
}
