package it.negozio;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Niente soldi infiniti: un oggetto non si vende mai a piu di quanto costa farselo
 * comprando i materiali nel negozio (crafting, tagliapietre, fornace, anche in piu passaggi).
 * Lavora solo con i nomi, senza Bukkit.
 */
final class SenzaGiri {
    /** chi compra, lavora e rivende riceve al massimo questa parte di quello che ha speso */
    static final double MASSIMO = 0.95;

    /** costo piu basso di ogni oggetto, partendo dai prezzi del negozio */
    static Map<String, Double> costi(Map<String, Double> compra, Map<String, List<CalcoloDrop.Ricetta>> ricette) {
        Map<String, Double> costo = new HashMap<>(compra);
        for (int giro = 0; giro < 60; giro++) {
            boolean cambiato = false;
            for (Map.Entry<String, List<CalcoloDrop.Ricetta>> e : ricette.entrySet()) for (CalcoloDrop.Ricetta r : e.getValue()) {
                double tot = 0; boolean ok = !r.slot().isEmpty();
                for (List<String> scelte : r.slot()) {
                    double min = Double.MAX_VALUE;
                    for (String s : scelte) min = Math.min(min, costo.getOrDefault(s, Double.MAX_VALUE));
                    if (min == Double.MAX_VALUE) { ok = false; break; }
                    tot += min;
                }
                if (!ok) continue;
                double c = tot / Math.max(1, r.quanti());
                if (c < costo.getOrDefault(e.getKey(), Double.MAX_VALUE) * 0.9999) { costo.put(e.getKey(), c); cambiato = true; }
            }
            if (!cambiato) break;
        }
        return costo;
    }

    private SenzaGiri() { }
}
