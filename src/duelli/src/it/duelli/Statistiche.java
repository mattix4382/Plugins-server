package it.duelli;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.*;

/** Vittorie, sconfitte e serie di vittorie di ogni giocatore, salvate in statistiche.properties. */
public class Statistiche {

    public static final class Riga {
        public final UUID id;
        public String nome = "?";
        public int vinte, perse, serie, migliore, elo = 1000;
        Riga(UUID id) { this.id = id; }
        public int giocate() { return vinte + perse; }
        public int percentuale() { return giocate() == 0 ? 0 : Math.round(vinte * 100f / giocate()); }
    }

    private final File file;
    private final Map<UUID, Riga> dati = new HashMap<>();

    public Statistiche(File cartellaPlugin) {
        if (!cartellaPlugin.exists()) cartellaPlugin.mkdirs();
        file = new File(cartellaPlugin, "statistiche.properties");
        carica();
    }

    private void carica() {
        if (!file.exists()) return;
        Properties pr = new Properties();
        try (InputStream in = new FileInputStream(file)) { pr.load(in); } catch (Exception e) { return; }
        for (String k : pr.stringPropertyNames()) {
            int dot = k.indexOf('.');
            if (dot < 0) continue;
            UUID u;
            try { u = UUID.fromString(k.substring(0, dot)); } catch (Exception e) { continue; }
            Riga r = dati.computeIfAbsent(u, Riga::new);
            String campo = k.substring(dot + 1), v = pr.getProperty(k);
            try {
                switch (campo) {
                    case "nome" -> r.nome = v;
                    case "vinte" -> r.vinte = Integer.parseInt(v);
                    case "perse" -> r.perse = Integer.parseInt(v);
                    case "serie" -> r.serie = Integer.parseInt(v);
                    case "elo" -> r.elo = Integer.parseInt(v);
                    case "migliore" -> r.migliore = Integer.parseInt(v);
                    default -> { }
                }
            } catch (NumberFormatException ignored) { }
        }
    }

    public synchronized void salva() {
        Properties pr = new Properties();
        for (Riga r : dati.values()) {
            String b = r.id + ".";
            pr.setProperty(b + "nome", r.nome);
            pr.setProperty(b + "vinte", String.valueOf(r.vinte));
            pr.setProperty(b + "perse", String.valueOf(r.perse));
            pr.setProperty(b + "serie", String.valueOf(r.serie));
            pr.setProperty(b + "migliore", String.valueOf(r.migliore));
            pr.setProperty(b + "elo", String.valueOf(r.elo));
        }
        try {
            File tmp = new File(file.getPath() + ".tmp");
            try (OutputStream out = new FileOutputStream(tmp)) { pr.store(out, "Statistiche Duelli"); }
            java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception ignored) { }
    }

    public Riga di(UUID u, String nome) {
        Riga r = dati.computeIfAbsent(u, Riga::new);
        if (nome != null) r.nome = nome;
        return r;
    }

    /** Cerca per nome (anche offline). */
    public Riga cerca(String nome) {
        for (Riga r : dati.values()) if (r.nome.equalsIgnoreCase(nome)) return r;
        return null;
    }

    public void vittoria(UUID vincitore, String nomeV, UUID perdente, String nomeP) {
        Riga w = di(vincitore, nomeV);
        w.vinte++; w.serie++;
        if (w.serie > w.migliore) w.migliore = w.serie;
        Riga l = di(perdente, nomeP);
        l.perse++; l.serie = 0;
        salva();
    }

    /** ELO: chi batte uno piu forte guadagna di piu. Nei 2v2 conta la media della squadra. Ritorna i punti passati di mano. */
    public int elo(List<UUID> vincenti, List<UUID> perdenti) {
        double a = 0, b = 0;
        for (UUID u : vincenti) a += di(u, null).elo;
        for (UUID u : perdenti) b += di(u, null).elo;
        a /= vincenti.size(); b /= perdenti.size();
        int punti = Math.max(1, (int) Math.round(32 * (1 - 1 / (1 + Math.pow(10, (b - a) / 400)))));
        for (UUID u : vincenti) di(u, null).elo += punti;
        for (UUID u : perdenti) { Riga r = di(u, null); r.elo = Math.max(100, r.elo - punti); }
        salva();
        return punti;
    }

    public static String grado(int elo) {
        return elo >= 1700 ? "§d§lLeggenda" : elo >= 1500 ? "§8§lNetherite" : elo >= 1350 ? "§b§lDiamante" : elo >= 1200 ? "§6§lOro" : elo >= 1050 ? "§f§lArgento" : elo >= 900 ? "§c§lBronzo" : "§7§lFerro";
    }

    public Riga cerca(UUID u) { return dati.get(u); }

    /** Classifica per ELO. */
    public List<Riga> top(int quanti) {
        List<Riga> l = new ArrayList<>();
        for (Riga r : dati.values()) if (r.vinte > 0 || r.elo != 1000) l.add(r);
        l.sort((x, y) -> x.elo != y.elo ? y.elo - x.elo : x.vinte != y.vinte ? y.vinte - x.vinte : x.perse - y.perse);
        return l.size() > quanti ? l.subList(0, quanti) : l;
    }
}
