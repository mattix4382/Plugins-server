package it.comandi;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** L'auto regear a 4 kit (res/regear.txt), girato verso dove guarda il giocatore. Niente Bukkit: si prova anche fuori. */
final class Regear {
    /** posizione rispetto ai piedi del giocatore, blocco con le proprieta, righe del cartello (o null) */
    record Pezzo(int x, int y, int z, String blocco, String[] cartello) { }
    private static final String GIRO = "NESW";

    /** giri: 0 = guarda nord, 1 = est, 2 = sud, 3 = ovest */
    static List<Pezzo> pezzi(int giri) throws IOException {
        List<Pezzo> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Objects.requireNonNull(Regear.class.getResourceAsStream("/regear.txt")), StandardCharsets.UTF_8))) {
            for (String l; (l = r.readLine()) != null; ) {
                String[] a = l.split("\\|", -1);
                // nel disegno il giocatore sta in (6,1,9) e guarda nord
                int x = Integer.parseInt(a[0]) - 6, y = Integer.parseInt(a[1]) - 1, z = Integer.parseInt(a[2]) - 9;
                for (int i = 0; i < giri; i++) { int t = x; x = -z; z = t; }
                List<String> p = new ArrayList<>();
                if (!a[4].equals("-")) p.add("facing=" + verso(a[4].charAt(0), giri));
                if (a[3].equals("spruce_sign")) p.add("rotation=" + giri * 4);
                if (!a[5].isEmpty()) p.add(a[5]);
                out.add(new Pezzo(x, y, z, "minecraft:" + a[3] + (p.isEmpty() ? "" : "[" + String.join(",", p) + "]"), a[6].isEmpty() ? null : a[6].split(";", -1)));
            }
        }
        return out;
    }

    private static String verso(char c, int giri) {
        int i = GIRO.indexOf(c);
        if (i >= 0) c = GIRO.charAt((i + giri) % 4);
        return switch (c) { case 'N' -> "north"; case 'E' -> "east"; case 'S' -> "south"; case 'W' -> "west"; case 'U' -> "up"; default -> "down"; };
    }

    /** 0 = nord, 1 = est, 2 = sud, 3 = ovest */
    static int giri(float yaw) { return Math.floorMod(Math.round(yaw / 90f) + 2, 4); }
}
