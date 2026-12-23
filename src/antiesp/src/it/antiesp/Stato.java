package it.antiesp;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Cosa vede un giocatore. "coperti" lo scrive la rete, "nascosto" il server: niente Bukkit qui. */
final class Stato {
    volatile boolean nascosto;
    /** chunk che ha ricevuto senza il sottosuolo -> ultima volta che gliel'ho rimandato */
    final Map<Long, Long> coperti = new ConcurrentHashMap<>();
    double ultimaY = Double.NaN;

    static long chiave(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }
    static int x(long k) { return (int) (k >> 32); }
    static int z(long k) { return (int) k; }

    /** deve avere il sottosuolo nascosto? Chi cade veloce lo riceve prima di arrivarci */
    static boolean decidi(boolean ora, double y, double caduta, int mostraSotto, int nascondiSopra) {
        double arrivo = y - Math.max(0, caduta) * 20;
        if (arrivo < mostraSotto) return false;
        return ora || y > nascondiSopra;
    }

    /** i chunk da rimandare adesso, prima i piu vicini */
    List<Long> prossimi(int cx, int cz, int quanti, long ora) {
        List<Long> l = new ArrayList<>();
        for (Map.Entry<Long, Long> e : coperti.entrySet()) if (ora - e.getValue() > 2000) l.add(e.getKey());
        l.sort(Comparator.comparingInt(k -> { int a = x(k) - cx, b = z(k) - cz; return a * a + b * b; }));
        if (l.size() > quanti) l = new ArrayList<>(l.subList(0, quanti));
        for (Long k : l) coperti.computeIfPresent(k, (q, v) -> ora);
        return l;
    }
}
