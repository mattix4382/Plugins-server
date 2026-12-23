package it.teamdiscord;

import java.util.*;

/** Lettore JSON minimo: oggetti -> Map, liste -> List, testi -> String, numeri -> String. */
final class Json {
    private final String s; private int i;
    private Json(String s) { this.s = s; }

    static Object leggi(String s) { Json j = new Json(s); return j.valore(); }

    static String testo(String v) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : v.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 32) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    private void spazi() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }

    private Object valore() {
        spazi();
        char c = s.charAt(i);
        if (c == '{') {
            Map<String, Object> m = new LinkedHashMap<>(); i++; spazi();
            if (s.charAt(i) == '}') { i++; return m; }
            while (true) {
                spazi(); String k = stringa(); spazi(); i++; m.put(k, valore()); spazi();
                if (s.charAt(i++) == '}') return m;
            }
        }
        if (c == '[') {
            List<Object> l = new ArrayList<>(); i++; spazi();
            if (s.charAt(i) == ']') { i++; return l; }
            while (true) { l.add(valore()); spazi(); if (s.charAt(i++) == ']') return l; }
        }
        if (c == '"') return stringa();
        int a = i;
        while (i < s.length() && ",]} \n\r\t".indexOf(s.charAt(i)) < 0) i++;
        String v = s.substring(a, i);
        return switch (v) { case "null" -> null; case "true" -> Boolean.TRUE; case "false" -> Boolean.FALSE; default -> v; };
    }

    private String stringa() {
        StringBuilder b = new StringBuilder(); i++;
        while (true) {
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c != '\\') { b.append(c); continue; }
            c = s.charAt(i++);
            switch (c) {
                case 'n' -> b.append('\n'); case 't' -> b.append('\t'); case 'r' -> b.append('\r');
                case 'b', 'f' -> { }
                case 'u' -> { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; }
                default -> b.append(c);
            }
        }
    }
}
