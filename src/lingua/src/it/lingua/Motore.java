package it.lingua;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.*;

/** Riconosce le frasi del server e le riscrive in un'altra lingua, tenendo colori, click e valori. */
final class Motore {
    /** un pezzo di frase tradotta: testo con il suo stile, oppure il valore numero "arg" */
    private record Pezzo(String stile, String testo, int arg) { }

    private static final class Voce {
        String ancora;                 // il pezzo fisso piu' lungo
        int peso;
        Pattern modello;               // null = frase senza valori
        List<Pezzo> sorgente;
        final List<List<Pezzo>> testi = new ArrayList<>(3);   // it, en, es (null = niente)
    }

    private record Trovata(Voce voce, int[] da, int[] a) { }
    private static final Trovata NIENTE = new Trovata(null, null, null);

    /** testo piatto: ogni carattere col suo stile; i pezzi non di testo sono un carattere segnaposto */
    private static final class Testo {
        final StringBuilder s = new StringBuilder();
        final ArrayList<Style> stili = new ArrayList<>();
        final ArrayList<Component> atomi = new ArrayList<>();
        void agg(CharSequence t, Style st) { s.append(t); for (int i = 0; i < t.length(); i++) stili.add(st); }
        void agg(Testo o, int da, int a) { s.append(o.s, da, a); stili.addAll(o.stili.subList(da, a)); }
    }
    private static final char ATOMO = '\uE100';
    private static final int MAX_ATOMI = 200;

    static final List<String> LINGUE = List.of("it", "en", "es");
    private final Map<String, Voce> esatte = new HashMap<>();
    private final Map<String, List<Voce>> indice = new HashMap<>();
    private final List<Voce> corte = new ArrayList<>();
    private final Map<String, Trovata> memoria = new ConcurrentHashMap<>();
    int quante;

    Motore(InputStream dizionario) throws IOException {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(dizionario, StandardCharsets.UTF_8))) {
            for (String l; (l = r.readLine()) != null; ) {
                String[] c = l.split("\t", -1);
                if (c.length != 4) continue;
                aggiungi(c);
            }
        }
    }

    // ---------------- dizionario ----------------
    private static final Pattern SEGNI = Pattern.compile("((?:§.)+)|⟦([^⟧]*)⟧|\\{(\\d+)\\}");

    private static List<Pezzo> pezzi(String t) {
        List<Pezzo> r = new ArrayList<>();
        String stile = "";
        int p = 0;
        Matcher m = SEGNI.matcher(t);
        while (m.find()) {
            if (m.start() > p) r.add(new Pezzo(stile, t.substring(p, m.start()), -1));
            p = m.end();
            if (m.group(1) != null) {
                for (int i = 1; i < m.group(1).length(); i += 2) {
                    char k = Character.toLowerCase(m.group(1).charAt(i));
                    if (k == 'r') stile = "";
                    else if ("0123456789abcdef".indexOf(k) >= 0) stile = "§" + k;
                    else if (!stile.contains("§" + k)) stile += "§" + k;
                }
            } else if (m.group(2) != null) stile = m.group(2).isEmpty() ? "" : "⟦" + m.group(2);
            else r.add(new Pezzo(stile, null, Integer.parseInt(m.group(3))));
        }
        if (p < t.length()) r.add(new Pezzo(stile, t.substring(p), -1));
        return r;
    }

    /** toglie gli spazi in fondo e all'inizio della frase intera */
    private static List<Pezzo> rifila(List<Pezzo> l) {
        while (!l.isEmpty() && l.get(0).arg < 0) {
            String t = l.get(0).testo.stripLeading();
            if (t.isEmpty()) { l.remove(0); continue; }
            l.set(0, new Pezzo(l.get(0).stile, t, -1)); break;
        }
        while (!l.isEmpty() && l.get(l.size() - 1).arg < 0) {
            int u = l.size() - 1;
            String t = l.get(u).testo.stripTrailing();
            if (t.isEmpty()) { l.remove(u); continue; }
            l.set(u, new Pezzo(l.get(u).stile, t, -1)); break;
        }
        return l;
    }

    private void aggiungi(String[] c) {
        Voce v = new Voce();
        v.sorgente = rifila(pezzi(c[0].replace("\\n", "\n")));
        for (int i = 1; i < 4; i++) v.testi.add(c[i].equals("-") ? null : rifila(pezzi(c[i].replace("\\n", "\n"))));
        StringBuilder re = new StringBuilder(), intero = new StringBuilder(), fisso = new StringBuilder();
        String ancora = "";
        boolean valori = false;
        for (Pezzo p : v.sorgente) {
            if (p.arg >= 0) {
                valori = true;
                re.append(Pattern.quote(fisso.toString())).append("(?<a").append(p.arg).append(">.*?)");
                if (fisso.length() > ancora.length()) ancora = fisso.toString();
                fisso.setLength(0);
            } else { fisso.append(p.testo); intero.append(p.testo); v.peso += p.testo.strip().length(); }
        }
        re.append(Pattern.quote(fisso.toString()));
        if (fisso.length() > ancora.length()) ancora = fisso.toString();
        if (v.peso == 0) return;
        quante++;
        if (!valori) { esatte.putIfAbsent(intero.toString(), v); return; }
        // un valore va a capo solo se la frase stessa ha piu' righe
        v.modello = Pattern.compile(re.toString(), intero.indexOf("\n") >= 0 ? Pattern.DOTALL : 0);
        v.ancora = ancora;
        if (ancora.length() < 3) corte.add(v);
        else indice.computeIfAbsent(ancora.substring(0, 3), k -> new ArrayList<>()).add(v);
    }

    private Trovata trova(String t) {
        Trovata x = memoria.get(t);
        if (x != null) return x;
        x = cerca(t);
        if (memoria.size() > 20000) memoria.clear();
        memoria.put(t, x);
        return x;
    }

    private Trovata cerca(String t) {
        Voce e = esatte.get(t);
        if (e != null) return new Trovata(e, null, null);
        if (t.length() > 1500) return NIENTE;
        Voce ok = null; Matcher come = null;
        for (int i = 0; i + 3 <= t.length(); i++) {
            List<Voce> l = indice.get(t.substring(i, i + 3));
            if (l == null) continue;
            for (Voce v : l) {
                if (ok != null && v.peso <= ok.peso || !t.startsWith(v.ancora, i)) continue;
                Matcher m = v.modello.matcher(t);
                if (m.matches()) { ok = v; come = m; }
            }
        }
        if (ok == null) for (Voce v : corte) {
            if (!t.contains(v.ancora)) continue;
            Matcher m = v.modello.matcher(t);
            if (m.matches() && (ok == null || v.peso > ok.peso)) { ok = v; come = m; }
        }
        if (ok == null) return NIENTE;
        int max = 0;
        for (Pezzo p : ok.sorgente) max = Math.max(max, p.arg + 1);
        int[] da = new int[max], a = new int[max];
        for (Pezzo p : ok.sorgente) if (p.arg >= 0) { da[p.arg] = come.start("a" + p.arg); a[p.arg] = come.end("a" + p.arg); }
        return new Trovata(ok, da, a);
    }

    // ---------------- componenti ----------------
    /** null = niente da tradurre. chat = messaggio che puo' contenere parole scritte da un giocatore */
    Component traduci(Component c, String lingua, boolean chat) { return traduci(c, lingua, chat, 0); }

    private Component traduci(Component c, String lingua, boolean chat, int livello) {
        int l = LINGUE.indexOf(lingua);
        if (c == null || l < 0 || livello > 3) return null;
        Testo t = new Testo();
        if (!spiana(c, Style.empty(), t) || t.s.length() == 0) return null;
        Testo r = frase(t, 0, t.s.length(), l, 0, chat);
        // i testi che compaiono passando il mouse
        Map<Style, Style> nuovi = null;
        for (Style s : new HashSet<>((r == null ? t : r).stili)) {
            HoverEvent<?> h = s.hoverEvent();
            if (h == null || !(h.value() instanceof Component hc)) continue;
            Component n = traduci(hc, lingua, false, livello + 1);
            if (n == null) continue;
            if (nuovi == null) nuovi = new HashMap<>();
            nuovi.put(s, s.hoverEvent(HoverEvent.showText(n)));
        }
        if (r == null && nuovi == null) return null;
        return monta(r == null ? t : r, t.atomi, nuovi);
    }

    private static boolean spiana(Component c, Style sopra, Testo t) {
        Style s = c.style().merge(sopra, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        if (c instanceof TextComponent x) {
            String k = x.content();
            for (int i = 0; i < k.length(); i++) if (k.charAt(i) >= ATOMO && k.charAt(i) < ATOMO + MAX_ATOMI) return false;
            if (k.indexOf('§') < 0) t.agg(k, s);
            else vecchi(k, s, t);
        } else {
            if (t.atomi.size() >= MAX_ATOMI) return false;
            t.agg(String.valueOf((char) (ATOMO + t.atomi.size())), s);
            t.atomi.add(c.children(List.of()));
        }
        for (Component f : c.children()) if (!spiana(f, s, t)) return false;
        return true;
    }

    /** testo con dentro i vecchi codici § */
    private static void vecchi(String k, Style base, Testo t) {
        Style s = base;
        int p = 0;
        for (int i = 0; i + 1 < k.length(); i++) {
            if (k.charAt(i) != '§') continue;
            Style n = codice(s, base, k.charAt(i + 1));
            if (n == null) continue;
            t.agg(k.substring(p, i), s);
            s = n; i++; p = i + 1;
        }
        t.agg(k.substring(p), s);
    }

    private static final NamedTextColor[] COLORI = {NamedTextColor.BLACK, NamedTextColor.DARK_BLUE, NamedTextColor.DARK_GREEN, NamedTextColor.DARK_AQUA,
        NamedTextColor.DARK_RED, NamedTextColor.DARK_PURPLE, NamedTextColor.GOLD, NamedTextColor.GRAY, NamedTextColor.DARK_GRAY, NamedTextColor.BLUE,
        NamedTextColor.GREEN, NamedTextColor.AQUA, NamedTextColor.RED, NamedTextColor.LIGHT_PURPLE, NamedTextColor.YELLOW, NamedTextColor.WHITE};

    private static Style codice(Style s, Style base, char k) {
        k = Character.toLowerCase(k);
        int i = "0123456789abcdef".indexOf(k);
        if (i >= 0) {
            Style n = s.color(COLORI[i]);
            for (TextDecoration d : TextDecoration.values()) n = n.decoration(d, TextDecoration.State.FALSE);
            return n;
        }
        return switch (k) {
            case 'k' -> s.decoration(TextDecoration.OBFUSCATED, TextDecoration.State.TRUE);
            case 'l' -> s.decoration(TextDecoration.BOLD, TextDecoration.State.TRUE);
            case 'm' -> s.decoration(TextDecoration.STRIKETHROUGH, TextDecoration.State.TRUE);
            case 'n' -> s.decoration(TextDecoration.UNDERLINED, TextDecoration.State.TRUE);
            case 'o' -> s.decoration(TextDecoration.ITALIC, TextDecoration.State.TRUE);
            case 'r' -> base;
            default -> null;
        };
    }

    private static Component monta(Testo t, List<Component> atomi, Map<Style, Style> nuovi) {
        List<Component> r = new ArrayList<>();
        int n = t.s.length();
        for (int i = 0; i < n; ) {
            Style s = t.stili.get(i), z = nuovi == null ? s : nuovi.getOrDefault(s, s);
            char k = t.s.charAt(i);
            if (k >= ATOMO && k < ATOMO + MAX_ATOMI) { r.add(atomi.get(k - ATOMO).style(z)); i++; continue; }
            int j = i + 1;
            while (j < n && t.stili.get(j).equals(s) && !(t.s.charAt(j) >= ATOMO && t.s.charAt(j) < ATOMO + MAX_ATOMI)) j++;
            r.add(Component.text(t.s.substring(i, j), z));
            i = j;
        }
        return r.size() == 1 ? r.get(0) : Component.empty().children(r);
    }

    // ---------------- traduzione ----------------
    /** null = resta com'e' */
    private Testo frase(Testo t, int da, int a, int l, int livello, boolean chat) {
        int x = da, y = a;
        while (x < y && t.s.charAt(x) <= ' ') x++;
        while (y > x && t.s.charAt(y - 1) <= ' ') y--;
        if (y - x < 2) return null;
        String s = t.s.substring(x, y);
        Trovata v = trova(s);
        if (v != NIENTE) {
            Testo r = componi(t, x, y, v, l, livello);
            if (r == null) return null;
            Testo o = new Testo();
            o.agg(t, da, x); o.agg(r, 0, r.s.length()); o.agg(t, y, a);
            return o;
        }
        if (livello > 0) return null;
        // non e' una frase intera: prima riga per riga, poi colore per colore
        if (s.indexOf('\n') >= 0) return spezza(t, da, a, l, chat, true);
        return spezza(t, da, a, l, chat, false);
    }

    private Testo spezza(Testo t, int da, int a, int l, boolean chat, boolean righe) {
        Testo o = new Testo();
        boolean si = false;
        for (int i = da; i < a; ) {
            int j = i + 1;
            if (righe) { while (j < a && t.s.charAt(j - 1) != '\n') j++; }
            else while (j < a && t.stili.get(j).equals(t.stili.get(i))) j++;
            Testo r = null;
            if (righe) r = frase(t, i, j, l, 0, chat);
            // parole corte dentro la chat: potrebbero essere di un giocatore, non si toccano
            else if (!(chat && j - i < 12)) r = frase(t, i, j, l, 1, chat);
            if (r == null) o.agg(t, i, j); else { o.agg(r, 0, r.s.length()); si = true; }
            i = j;
        }
        return si ? o : null;
    }

    private Testo componi(Testo t, int x, int y, Trovata v, int l, int livello) {
        List<Pezzo> scelta = v.voce.testi.get(l);
        // la frase e' gia' nella lingua giusta, ma i valori dentro potrebbero non esserlo
        boolean uguale = scelta == null;
        if (uguale) { if (v.da == null) return null; scelta = v.voce.sorgente; }
        // stile vero di ogni colore del modello
        Map<String, Style> stili = new HashMap<>();
        int p = x;
        for (Pezzo z : v.voce.sorgente) {
            if (z.arg >= 0) { p = x + v.a[z.arg]; continue; }
            int q = p;
            while (q < p + z.testo.length() - 1 && t.s.charAt(q) <= ' ') q++;
            stili.putIfAbsent(z.stile, t.stili.get(q));
            p += z.testo.length();
        }
        Testo o = new Testo();
        boolean si = !uguale;
        if (v.da == null && scelta.size() == 1 && sfumato(t, x, y)) {   // scritta sfumata: la sfumatura si stende sulla nuova parola
            String n = scelta.get(0).testo;
            for (int i = 0; i < n.length(); i++) o.agg(n.substring(i, i + 1), t.stili.get(x + i * (y - x) / n.length()));
            return o;
        }
        p = x;
        for (Pezzo z : scelta) {
            if (z.arg >= 0) {
                int d = x + v.da[z.arg], f = x + v.a[z.arg];
                Testo r = livello < 3 ? frase(t, d, f, l, livello + 1, false) : null;
                if (r == null) o.agg(t, d, f); else { o.agg(r, 0, r.s.length()); si = true; }
                p = f;
            } else if (uguale) { o.agg(t, p, p + z.testo.length()); p += z.testo.length(); }
            else {
                Style s = stili.get(z.stile);
                if (s == null) {
                    s = t.stili.get(x);
                    for (int i = 0; z.stile.startsWith("§") && i + 1 < z.stile.length(); i += 2) {
                        Style n = codice(s, s, z.stile.charAt(i + 1));
                        if (n != null) s = n;
                    }
                }
                o.agg(z.testo, s);
            }
        }
        return si ? o : null;
    }

    private static boolean sfumato(Testo t, int x, int y) {
        int cambi = 0;
        for (int i = x + 1; i < y; i++) if (!t.stili.get(i).equals(t.stili.get(i - 1))) cambi++;
        return cambi >= 3;
    }
}
