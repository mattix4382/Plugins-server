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
    static final double CRAFT = 1.40;

    record Ricetta(int quanti, List<List<String>> slot) { }
    /** altro = valore dei materiali che non vengono dai drop; nuovo = nuovo prezzo di vendita */
    record Esito(double vecchio, double altro, double nuovo, boolean daDrop) { }

    private final Map<String, Double> drop;                 // drop -> valore vecchio
    private final Map<String, List<Ricetta>> ricette;
    private final ToDoubleFunction<String> valore;          // prezzo di vendita vecchio
    private final Map<String, Esito> fatti = new HashMap<>();

    CalcoloDrop(Map<String, Double> drop, Map<String, List<Ricetta>> ricette, ToDoubleFunction<String> valore) {
        this.drop = drop; this.ricette = ricette; this.valore = valore;
    }

    Map<String, Double> calcola() {
        Set<String> tutti = new TreeSet<>(ricette.keySet());
        tutti.addAll(drop.keySet());
        for (String s : new String[] {"water_bucket", "lava_bucket", "powder_snow_bucket", "milk_bucket"}) tutti.add(s);
        // si riparte dai conti di prima finche non cambia piu niente: cosi i giri (osso -> polvere <-> blocco) tornano giusti
        for (int giro = 0; giro < 40; giro++) {
            boolean cambiato = false;
            for (String m : tutti) {
                Esito prima = esito(m), dopo = conto(m);
                if (dopo.nuovo < prima.nuovo * 0.9999 || dopo.altro < prima.altro * 0.9999) { fatti.put(m, dopo); cambiato = true; }
            }
            if (!cambiato) break;
        }
        Map<String, Double> out = new HashMap<>();
        for (String m : tutti) {
            Esito e = esito(m);
            if (e.daDrop && e.nuovo < e.vecchio && e.nuovo > 0) out.put(m, e.nuovo);
        }
        return out;
    }

    private Esito esito(String m) {
        Esito f = fatti.get(m);
        if (f != null) return f;
        Double d = drop.get(m);
        if (d != null) f = new Esito(d, 0, d / MOLT, true);
        else { double v = Math.max(0, valore.applyAsDouble(m)); f = new Esito(v, v, v, false); }
        fatti.put(m, f);
        return f;
    }

    private Esito conto(String m) {
        Esito best = esito(m);
        if (drop.containsKey(m)) return best;
        double v = best.vecchio;
        List<Ricetta> rs = new ArrayList<>(ricette.getOrDefault(m, List.of()));
        // il secchio pieno e' un secchio: si riempie gratis
        if (m.endsWith("_bucket")) rs.add(new Ricetta(1, List.of(List.of("bucket"))));
        for (Ricetta r : rs) {
            double tot = 0, altro = 0, nuovo = 0; boolean ok = !r.slot.isEmpty();
            for (List<String> scelte : r.slot) {
                Esito min = null;
                for (String c : scelte) {
                    Esito x = esito(c);
                    if (min == null || x.altro < min.altro) min = x;
                }
                if (min == null) { ok = false; break; }
                tot += min.vecchio; altro += min.altro; nuovo += min.nuovo;
            }
            if (!ok || tot <= 0 || (tot - altro) < tot * PARTE_MINIMA) continue;
            int q = Math.max(1, r.quanti);
            altro /= q; nuovo /= q;
            // mai piu del 40% sopra i materiali, come tutti gli oggetti craftati
            double n = Math.min(v, Math.min(nuovo * CRAFT, Math.max(altro + Math.max(0, v - altro) / MOLT, nuovo)));
            if (!best.daDrop || n < best.nuovo) best = new Esito(v, Math.min(v, altro), n, true);
        }
        return best;
    }
}
