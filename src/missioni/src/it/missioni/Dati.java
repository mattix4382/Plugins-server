package it.missioni;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Le missioni di oggi di un giocatore, salvate in dati/<uuid>.properties */
final class Dati {
    static final class Voce { Missione m; long fatti; boolean pagata; final Set<String> visti = new LinkedHashSet<>(); }

    final UUID id;
    String giorno = "", ultimoCompleto = "";
    int serie;
    boolean bonus, sporco;
    final Voce[] voci = new Voce[3];
    final Deque<String> recenti = new ArrayDeque<>();   // ultime uscite, per non ripeterle subito

    // solo in memoria
    final long[] prima = {-1, -1, -1};
    float yaw, pitch; long ultimoMovimento; long ultimaBarra;

    Dati(UUID id) { this.id = id; }

    static Dati carica(File cartella, UUID u, Map<String, Missione> tutte) {
        Dati d = new Dati(u);
        File f = new File(cartella, u + ".properties");
        if (!f.exists()) return d;
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(f)) { p.load(in); } catch (Exception e) { return d; }
        d.giorno = p.getProperty("giorno", ""); d.ultimoCompleto = p.getProperty("ultimoCompleto", "");
        d.bonus = Boolean.parseBoolean(p.getProperty("bonus"));
        try { d.serie = Integer.parseInt(p.getProperty("serie", "0")); } catch (NumberFormatException ignored) { }
        for (String s : p.getProperty("recenti", "").split(";")) if (!s.isEmpty()) d.recenti.add(s);
        for (int i = 0; i < 3; i++) {
            Missione m = tutte.get(p.getProperty(i + ".id", ""));
            if (m == null) continue;
            Voce v = new Voce(); v.m = m;
            try { v.fatti = Long.parseLong(p.getProperty(i + ".fatti", "0")); } catch (NumberFormatException ignored) { }
            v.pagata = Boolean.parseBoolean(p.getProperty(i + ".pagata"));
            for (String s : p.getProperty(i + ".visti", "").split(";")) if (!s.isEmpty()) v.visti.add(s);
            d.voci[i] = v;
        }
        return d;
    }

    void salva(File cartella, java.util.logging.Logger log) {
        Properties p = new Properties();
        p.setProperty("giorno", giorno); p.setProperty("ultimoCompleto", ultimoCompleto);
        p.setProperty("serie", "" + serie); p.setProperty("bonus", "" + bonus); p.setProperty("recenti", String.join(";", recenti));
        for (int i = 0; i < 3; i++) if (voci[i] != null) {
            p.setProperty(i + ".id", voci[i].m.id); p.setProperty(i + ".fatti", "" + voci[i].fatti);
            p.setProperty(i + ".pagata", "" + voci[i].pagata); p.setProperty(i + ".visti", String.join(";", voci[i].visti));
        }
        try {
            cartella.mkdirs();
            Path tmp = new File(cartella, id + ".tmp").toPath(), fine = new File(cartella, id + ".properties").toPath();
            try (OutputStream out = Files.newOutputStream(tmp)) { p.store(out, null); }
            Files.move(tmp, fine, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            sporco = false;
        } catch (Exception e) { log.warning("Non salvo le missioni di " + id + ": " + e); }
    }
}
