package it.antifly;

/**
 * Rifa i conti del volo con l'elytra come il gioco e guarda quanta spinta in piu si prende il giocatore.
 * Chi plana normale sta sempre vicino a zero, chi usa fly o boost continua ad aggiungere. Nessuna dipendenza da Bukkit.
 */
final class Elitra {
    static final int GRUPPO = 30;
    static final double SOGLIA = 0.42; // chi vola normale resta vicino a zero
    private boolean partito;
    private double vx, vy, vz, su, spinta;
    private int n, sospetti;

    void azzera() { partito = false; n = 0; sospetti = 0; su = 0; spinta = 0; }

    /** un movimento in volo (gradi come nel gioco); vero se sta barando */
    boolean passo(double dx, double dy, double dz, float yaw, float pitch) {
        if (!partito) { partito = true; vx = dx; vy = dy; vz = dz; return false; }
        double p = Math.toRadians(pitch), y = Math.toRadians(yaw);
        double lx = -Math.sin(y) * Math.cos(p), lz = Math.cos(y) * Math.cos(p), piano = Math.sqrt(lx * lx + lz * lz);
        double ax = vx, ay = vy, az = vz, orizz = Math.sqrt(ax * ax + az * az), c2 = Math.cos(p) * Math.cos(p);
        ay += 0.08 * (-1 + c2 * 0.75);
        if (ay < 0 && piano > 0) { double k = ay * -0.1 * c2; ax += lx * k / piano; ay += k; az += lz * k / piano; }
        if (p < 0 && piano > 0) { double k = orizz * -Math.sin(p) * 0.04; ax -= lx * k / piano; ay += k * 3.2; az -= lz * k / piano; }
        if (piano > 0) { ax += (lx / piano * orizz - ax) * 0.1; az += (lz / piano * orizz - az) * 0.1; }
        ax *= 0.99; ay *= 0.98; az *= 0.99;
        // due movimenti arrivati insieme (lag): non conta
        if (Math.sqrt(dx * dx + dy * dy + dz * dz) > 1.6 * Math.sqrt(ax * ax + ay * ay + az * az) + 0.1) { partito = false; return false; }
        su += dy - ay;
        spinta += Math.sqrt(dx * dx + dz * dz) - Math.sqrt(ax * ax + az * az);
        vx = dx; vy = dy; vz = dz;
        if (++n < GRUPPO) return false;
        boolean strano = su + spinta > SOGLIA;
        sospetti = strano ? sospetti + 1 : 0;
        n = 0; su = 0; spinta = 0;
        return sospetti >= 2;
    }
}
