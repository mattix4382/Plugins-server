package it.suspect;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Capisce le righe scritte nel log da AntiFly e XrayCheck. */
final class Lettore {
    record Segnalazione(String nome, String tipo, String causa) { }

    private static final Pattern FLY = Pattern.compile("^(\\S+) (sembra volare|va troppo veloce.*|vola con .*) \\((\\d+) volte, ping (\\d+)ms\\)$");
    private static final Pattern XRAY = Pattern.compile("^SUSPECT (\\S+) \\| causa: (\\d+) vene di (.+?) nascoste in 20 min scavando solo (\\d+) blocchi.*$");
    static final Pattern RIGA = Pattern.compile("^\\[(\\d\\d:\\d\\d:\\d\\d)\\] \\[[^\\]]*\\]: \\[(AntiFly|XrayCheck)\\] (.*)$");

    static Segnalazione leggi(String plugin, String testo) {
        if (testo == null) return null;
        if (plugin.equals("AntiFly")) {
            Matcher m = FLY.matcher(testo);
            if (!m.matches()) return null;
            String cosa = m.group(2);
            String tipo = cosa.contains("elytra") ? "Elytra" : cosa.startsWith("sembra") ? "Fly" : cosa.startsWith("vola con") ? "Boat fly" : "Speed";
            return new Segnalazione(m.group(1), tipo, tipo + " §8- §7" + cosa + " (" + m.group(3) + "x, ping " + m.group(4) + ")");
        }
        Matcher m = XRAY.matcher(testo);
        if (!m.matches()) return null;
        return new Segnalazione(m.group(1), "X-ray " + m.group(3), "X-ray §8- §7" + m.group(2) + " vene di " + m.group(3) + " con solo " + m.group(4) + " blocchi scavati");
    }
}
