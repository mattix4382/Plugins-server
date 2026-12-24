package it.eclipse;

import java.io.File;
import java.util.*;

/** Uccisioni, morti e shards di ogni giocatore. */
final class Dati {
    static final class G { String nome = "?"; int uccisioni, morti, serie, migliore, settimana; volatile long shards; }

    final Map<UUID, G> tutti = new java.util.concurrent.ConcurrentHashMap<>();
    String settimana = "";
    boolean sporco;
    private final File file;

    Dati(File cartella) {
        file = new File(cartella, "giocatori.properties");
        Properties p = U.carica(file);
        settimana = p.getProperty("settimana", "");
        for (String k : p.stringPropertyNames()) {
            if (k.length() != 36) continue;
            try {
                String[] c = p.getProperty(k).split(";");
                G g = new G();
                g.nome = c[0]; g.uccisioni = Integer.parseInt(c[1]); g.morti = Integer.parseInt(c[2]); g.serie = Integer.parseInt(c[3]);
                g.migliore = Integer.parseInt(c[4]); g.settimana = Integer.parseInt(c[5]); g.shards = Long.parseLong(c[6]);
                tutti.put(UUID.fromString(k), g);
            } catch (Exception ignored) { }
        }
    }

    G di(UUID u, String nome) {
        G g = tutti.computeIfAbsent(u, x -> new G());
        if (nome != null) g.nome = nome;
        return g;
    }

    void salva() {
        Properties p = new Properties();
        p.setProperty("settimana", settimana);
        for (Map.Entry<UUID, G> e : tutti.entrySet()) {
            G g = e.getValue();
            p.setProperty(e.getKey().toString(), g.nome + ";" + g.uccisioni + ";" + g.morti + ";" + g.serie + ";" + g.migliore + ";" + g.settimana + ";" + g.shards);
        }
        if (U.salva(file, p)) sporco = false;
    }
}
