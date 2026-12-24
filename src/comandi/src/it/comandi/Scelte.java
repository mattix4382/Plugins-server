package it.comandi;

import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Le impostazioni spente di ogni giocatore (di base e' tutto acceso). */
final class Scelte {
    private final Map<String, Set<UUID>> spente = new ConcurrentHashMap<>();
    private final File file;
    Scelte(File file) {
        this.file = file;
        Properties p = new Properties();
        if (file.exists()) try (Reader r = new FileReader(file)) { p.load(r); } catch (IOException ignored) { }
        for (String k : p.stringPropertyNames()) for (String u : p.getProperty(k).split(",")) try { set(k).add(UUID.fromString(u)); } catch (IllegalArgumentException ignored) { }
    }
    private Set<UUID> set(String k) { return spente.computeIfAbsent(k, x -> ConcurrentHashMap.newKeySet()); }
    boolean accesa(String k, UUID u) { return !set(k).contains(u); }
    void metti(String k, UUID u, boolean accesa) {
        if (accesa) set(k).remove(u); else set(k).add(u);
        Properties p = new Properties();
        spente.forEach((n, s) -> { if (!s.isEmpty()) p.setProperty(n, String.join(",", s.stream().map(UUID::toString).toList())); });
        try (Writer w = new FileWriter(file)) { p.store(w, "impostazioni spente"); } catch (IOException ignored) { }
    }

    /** "/msg Luca ciao" -> {"msg", "Luca"}; null se il comando non riguarda un'impostazione */
    static String[] richiesta(String riga) {
        String[] a = riga.substring(1).trim().split("\\s+");
        String c = nome(riga);
        return switch (c) {
            case "msg", "tell", "w", "whisper", "m", "t", "pm", "emsg", "etell", "ewhisper", "epm" -> a.length > 2 ? new String[] {"msg", a[1]} : null;
            case "tpa", "tpahere", "etpa", "etpahere", "tpask", "call" -> a.length > 1 ? new String[] {"tpa", a[1]} : null;
            case "duel", "duelli" -> a.length > 1 ? new String[] {"duel", a[1]} : null;
            case "team", "clan", "squadra", "party" -> a.length > 2 && (a[1].equalsIgnoreCase("invita") || a[1].equalsIgnoreCase("invite")) ? new String[] {"inviti", a[2]} : null;
            default -> null;
        };
    }
    static String nome(String riga) {
        String c = riga.substring(1).trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
        return c.substring(c.indexOf(':') + 1);
    }
}
