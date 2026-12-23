package it.comandi;

import java.util.*;

/** Cosa suggerire dopo ogni comando. Niente Bukkit: si prova anche fuori dal server. */
final class Regole {
    /** comandi dello staff: ai giocatori normali non compaiono */
    static final Set<String> STAFF = Set.of("sus", "suspect", "antifly", "antiesp", "bantotem", "resetpassword", "manutenzione", "maintenance", "orbital",
        "poptotem", "ruoli", "shardpickaxe", "sistemaend", "vanish", "v", "vault", "spawner", "puff", "sellaxe",
        "plugins", "pl", "version", "ver", "about", "icanhasbukkit", "?", "bukkit", "paper", "spigot", "minecraft");

    private static final String G = "@";   // nomi dei giocatori online
    private static final Map<String, String[][]> R = new HashMap<>();
    private static void metti(String nomi, String[]... argomenti) { for (String n : nomi.split(" ")) R.put(n, argomenti); }
    private static String[] a(String... x) { return x; }

    static {
        // senza argomenti: meglio niente che i nomi dei giocatori a caso
        metti("rtpq rtpqueue shop sell vendi worth valore shopgui nv collega scollega kit kits register reg login l cambiapassword changepassword tc teamchat sus suspect vanish v bantotem");
        metti("rtp", a("normale", "nether", "end"));
        metti("mobspawn", a("on", "off"));
        metti("tpauto", a(G, "list"), a("on", "off"));
        metti("spec spectate", a(G));
        metti("train allenamento", a("leave"));
        metti("img", a(), a("1x1", "2x2", "3x3", "5x5"));
        metti("disc");
        metti("bounty taglia taglie bounties", a("top", "check", G), a("1k", "5k", "10k", "50k"));
        // staff
        metti("antifly", a("on", "off", "fly", "speed", "barca", "elytra"), a("on", "off"));
        metti("antiesp manutenzione maintenance", a("on", "off"));
        metti("resetpassword poptotem", a(G));
        metti("puff sellaxe", a("give"), a(G));
        metti("orbital", a("give"), a(G), a("mini"));
        metti("sistemaend", a("annulla"));
        metti("vault", a("1", "2", "3"));
    }

    /** null = non e' roba nostra, risponde il plugin del comando */
    static List<String> suggerisci(String riga, boolean staff, Collection<String> giocatori) {
        if (!riga.startsWith("/")) return null;
        int sp = riga.indexOf(' ');
        if (sp < 0) return null;
        String cmd = riga.substring(1, sp).toLowerCase(Locale.ROOT);
        String[] p = riga.substring(sp + 1).split(" ", -1);
        int n = p.length - 1;
        if (cmd.equals("ec") || cmd.equals("enderchest") || cmd.equals("echest") || cmd.equals("cec"))
            return !staff ? List.of() : n == 0 ? filtra(a("view", "info", "vanilla", "vecchia", G), p[0], giocatori) : n == 1 ? filtra(a(G), p[1], giocatori) : List.of();
        String[][] r = R.get(cmd);
        if (r == null) return null;
        if (!staff && STAFF.contains(cmd)) return List.of();
        if (n >= r.length) return List.of();
        if (n == 1) {
            if (cmd.equals("antifly") && (p[0].equalsIgnoreCase("on") || p[0].equalsIgnoreCase("off"))) return List.of();
            if (cmd.equals("tpauto") && p[0].equalsIgnoreCase("list")) return List.of();
            if (r[0].length > 1 && r[0][0].equals("top")) { // taglie
                if (p[0].equalsIgnoreCase("top")) return List.of();
                if (p[0].equalsIgnoreCase("check")) return null; // il plugin sa chi ha una taglia
            }
        }
        return filtra(r[n], p[n], giocatori);
    }

    private static List<String> filtra(String[] scelte, String inizio, Collection<String> giocatori) {
        String s = inizio.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String x : scelte) {
            if (x.equals(G)) { for (String g : new TreeSet<>(giocatori)) if (g.toLowerCase(Locale.ROOT).startsWith(s)) out.add(g); }
            else if (x.startsWith(s)) out.add(x);
        }
        return out;
    }

    /** toglie dalla lista: comandi staff, doppioni "plugin:comando" e i doppioni di Essentials con la e davanti */
    static boolean daNascondere(String c, Collection<String> tutti) {
        if (c.indexOf(':') >= 0 || STAFF.contains(c)) return true;
        return c.length() > 3 && c.charAt(0) == 'e' && !c.equals("echest") && tutti.contains(c.substring(1));
    }
}
