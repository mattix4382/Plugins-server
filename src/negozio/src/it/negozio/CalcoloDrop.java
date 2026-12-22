package it.negozio;

import java.util.*;
import java.util.function.ToDoubleFunction;

/**
 * Gli spawner danno MOLT volte piu materiale: il drop vale MOLT volte meno, cosi il profitto resta uguale.
 * Anche quello che si crafta con i drop scende, ma solo per la parte che viene dal drop.
 * Tutto il resto non cambia. Lavora solo con i nomi, senza Bukkit.
 */
final class CalcoloDrop {
    static final double MOLT = 50;
    /** se il drop e meno di questa parte dei materiali, l'oggetto non si tocca (es. il colorante nel cemento) */
    static final double PARTE_MINIMA = 0.10;

    record Ricetta(int quanti, List<List<String>> slot) { }
    /** altro = valore dei materiali che non vengono dai drop; nuovo = nuovo prezzo di vendita */
    record Esito(double vecchio, double altro, double nuovo, boolean daDrop) { }

    private final Map<String, Double> drop;                 // drop -> valore vecchio
    private final Map<String, List<Ricetta>> ricette;
    private final ToDoubleFunction<String> valore;          // prezzo di vendita vecchio
    private final Map<String, Esito> fatti = new HashMap<>();
    private final Set<String> inCorso = new HashSet<>();

    CalcoloDrop(Map<String, Double> drop, Map<String, List<Ricetta>> ricette, ToDoubleFunction<String> valore) {
        this.drop = drop; this.ricette = ricette; this.valore = valore;
    }

    Map<String, Double> calcola() {
        Map<String, Double> out = new HashMap<>();
        Set<String> tutti = new TreeSet<>(ricette.keySet());
        tutti.addAll(drop.keySet());
        for (String s : new String[] {"water_bucket", "lava_bucket", "powder_snow_bucket", "milk_bucket"}) tutti.add(s);
        for (String m : tutti) {
            Esito e = esito(m);
            if (e != null && e.daDrop && e.nuovo < e.vecchio && e.nuovo > 0) out.put(m, e.nuovo);
        }
        return out;
    }

    /** null = si sta gia calcolando (giro blocco <-> lingotto) */
    private Esito esito(String m) {
        Esito f = fatti.get(m);
        if (f != null) return f;
        Double d = drop.get(m);
        if (d != null) { f = new Esito(d, 0, d / MOLT, true); fatti.put(m, f); return f; }
        if (!inCorso.add(m)) return null;
        double v = Math.max(0, valore.applyAsDouble(m));
        Esito best = new Esito(v, v, v, false);
        List<Ricetta> rs = new ArrayList<>(ricette.getOrDefault(m, List.of()));
        // il secchio pieno e' un secchio: si riempie gratis
        if (m.endsWith("_bucket")) rs.add(new Ricetta(1, List.of(List.of("bucket"))));
        for (Ricetta r : rs) {
            double tot = 0, altro = 0, nuovo = 0; boolean ok = !r.slot.isEmpty();
            for (List<String> scelte : r.slot) {
                Esito min = null;
                for (String c : scelte) {
                    Esito x = esito(c);
                    if (x != null && (min == null || x.altro < min.altro)) min = x;
                }
                if (min == null) { ok = false; break; }
                tot += min.vecchio; altro += min.altro; nuovo += min.nuovo;
            }
            if (!ok || tot <= 0 || (tot - altro) < tot * PARTE_MINIMA) continue;
            int q = Math.max(1, r.quanti);
            altro /= q; nuovo /= q;
            double n = Math.min(v, Math.max(altro + Math.max(0, v - altro) / MOLT, nuovo));
            if (!best.daDrop || n < best.nuovo) best = new Esito(v, Math.min(v, altro), n, true);
        }
        inCorso.remove(m);
        fatti.put(m, best);
        return best;
    }
}
