package it.teamdiscord;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Parte che parla con Discord. Non usa niente di Bukkit e gira sempre fuori dal thread del gioco.
 * Tocca SOLO i ruoli che ha creato lui (segnati in ruoli.txt).
 */
final class Ponte {
    private static final long DURATA_CODICE = 10 * 60 * 1000L;
    /** colori del plugin Team resi leggibili sul tema scuro di Discord */
    private static final Map<String, Integer> COLORI = Map.of(
            "§1", 0x3B6CFF, "§2", 0x2ECC71, "§3", 0x1ABC9C, "§4", 0xE74C3C,
            "§5", 0x9B59B6, "§8", 0x95A5A6, "§0", 0x4F545C);

    record Team(String nome, String colore, Set<UUID> membri) { }
    private record Codice(UUID chi, long quando) { }
    private static final class Ruolo { String id, nome; int colore; }
    private static final class Attesa extends IOException { final long ms; Attesa(long ms) { super("Discord chiede di aspettare"); this.ms = ms; } }

    private final String api, token, server, canale;
    private final Path fileTeam, fileLink, fileRuoli, fileDati;
    private final Consumer<String> log;
    private final BiConsumer<UUID, String> avvisa;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final SecureRandom caso = new SecureRandom();

    private final Map<String, Codice> codici = new ConcurrentHashMap<>();
    private final Map<UUID, String> link = new ConcurrentHashMap<>();      // giocatore -> id Discord
    private final Map<String, Ruolo> ruoli = new HashMap<>();               // team minuscolo -> ruolo
    private final Map<String, String> dati = new HashMap<>();               // id Discord -> id ruolo dato
    private String ultimoMessaggio, teamPrima;
    private long fermoFino;

    Ponte(String api, String token, String server, String canale, Path fileTeam, Path cartella,
          Consumer<String> log, BiConsumer<UUID, String> avvisa) throws IOException {
        this.api = api; this.token = token; this.server = server; this.canale = canale; this.fileTeam = fileTeam;
        this.log = log; this.avvisa = avvisa;
        fileLink = cartella.resolve("collegati.txt"); fileRuoli = cartella.resolve("ruoli.txt"); fileDati = cartella.resolve("dati.txt");
        for (String[] c : righe(fileLink)) if (c.length == 2) link.put(UUID.fromString(c[0]), c[1]);
        for (String[] c : righe(fileRuoli)) if (c.length == 4) {
            Ruolo r = new Ruolo(); r.id = c[1]; r.nome = c[2]; r.colore = Integer.parseInt(c[3]); ruoli.put(c[0], r);
        }
        for (String[] c : righe(fileDati)) if (c.length == 2) dati.put(c[0], c[1]);
    }

    // ---- chiamati dal gioco ----

    String nuovoCodice(UUID chi) {
        codici.values().removeIf(c -> c.chi().equals(chi) || System.currentTimeMillis() - c.quando() > DURATA_CODICE);
        String c;
        do c = String.valueOf(100000 + caso.nextInt(900000)); while (codici.containsKey(c));
        codici.put(c, new Codice(chi, System.currentTimeMillis()));
        return c;
    }

    boolean collegato(UUID u) { return link.containsKey(u); }

    synchronized boolean scollega(UUID u) {
        if (link.remove(u) == null) return false;
        salvaLink();
        return true;
    }

    // ---- ciclo ----

    synchronized void giro() {
        if (System.currentTimeMillis() < fermoFino) return;
        try { leggiCodici(); ruoliTeam(); }
        catch (Attesa a) { fermoFino = System.currentTimeMillis() + a.ms; }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        catch (Exception e) { log.accept("Problema con Discord: " + e.getMessage()); fermoFino = System.currentTimeMillis() + 60_000; }
    }

    private void leggiCodici() throws IOException, InterruptedException {
        codici.values().removeIf(c -> System.currentTimeMillis() - c.quando() > DURATA_CODICE);
        if (codici.isEmpty()) { ultimoMessaggio = null; return; }
        String q = ultimoMessaggio == null ? "?limit=20" : "?limit=50&after=" + ultimoMessaggio;
        HttpResponse<String> r = chiama("GET", "/channels/" + canale + "/messages" + q, null);
        if (r.statusCode() != 200) throw new IOException("non riesco a leggere il canale collega (" + r.statusCode() + ")");
        for (Object o : (List<?>) Json.leggi(r.body())) {
            Map<?, ?> m = (Map<?, ?>) o;
            String id = (String) m.get("id");
            if (ultimoMessaggio == null || Long.parseUnsignedLong(id) > Long.parseUnsignedLong(ultimoMessaggio)) ultimoMessaggio = id;
            Map<?, ?> autore = (Map<?, ?>) m.get("author");
            if (Boolean.TRUE.equals(autore.get("bot"))) continue;
            String testo = String.valueOf(m.get("content")).replaceAll("\\D", "");
            Codice c = codici.remove(testo);
            if (c == null) continue;
            String discord = (String) autore.get("id");
            link.values().removeIf(discord::equals);           // un Discord = un solo giocatore
            link.put(c.chi(), discord);
            salvaLink();
            chiama("DELETE", "/channels/" + canale + "/messages/" + id, null);
            avvisa.accept(c.chi(), "§aDiscord collegato! Il tuo team si vedrà anche lì.");
        }
    }

    private void ruoliTeam() throws IOException, InterruptedException {
        if (!Files.exists(fileTeam)) return;
        String ora = Files.readString(fileTeam, StandardCharsets.UTF_8);
        // Team riscrive il file da zero: ci si fida solo se due letture di fila sono uguali
        boolean stabile = ora.equals(teamPrima);
        teamPrima = ora;
        if (!stabile) return;

        Map<String, Team> team = leggiTeam(ora);
        Map<String, String> giusti = new HashMap<>();
        for (Map.Entry<String, Team> e : team.entrySet()) {
            Team t = e.getValue();
            boolean qualcuno = false;
            for (UUID u : t.membri()) if (link.containsKey(u)) qualcuno = true;
            Ruolo r = ruoli.get(e.getKey());
            if (r == null && !qualcuno) continue;               // niente ruoli per team senza nessuno su Discord
            int colore = COLORI.getOrDefault(t.colore(), 0x1ABC9C);
            String corpo = "{\"name\":" + Json.testo("⚑ " + t.nome()) + ",\"color\":" + colore
                    + ",\"hoist\":true,\"mentionable\":false,\"permissions\":\"0\"}";
            if (r != null && (r.colore != colore || !r.nome.equals(t.nome()))) {
                int s = chiama("PATCH", "/guilds/" + server + "/roles/" + r.id, corpo).statusCode();
                if (s == 404) { togliDati(r.id); ruoli.remove(e.getKey()); r = null; }
                else if (s == 200) { r.colore = colore; r.nome = t.nome(); salvaRuoli(); }
                else throw new IOException("non riesco a cambiare il ruolo di " + t.nome() + " (" + s + ")");
            }
            if (r == null) {
                HttpResponse<String> x = chiama("POST", "/guilds/" + server + "/roles", corpo);
                if (x.statusCode() != 200) throw new IOException("non riesco a creare il ruolo di " + t.nome() + " (" + x.statusCode() + ")");
                r = new Ruolo(); r.id = (String) ((Map<?, ?>) Json.leggi(x.body())).get("id"); r.nome = t.nome(); r.colore = colore;
                ruoli.put(e.getKey(), r); salvaRuoli();
            }
            for (UUID u : t.membri()) { String d = link.get(u); if (d != null) giusti.put(d, r.id); }
        }
        // toglie i ruoli vecchi, poi mette quelli nuovi
        for (String d : new ArrayList<>(dati.keySet())) {
            String vecchio = dati.get(d);
            if (vecchio.equals(giusti.get(d))) continue;
            int s = chiama("DELETE", "/guilds/" + server + "/members/" + d + "/roles/" + vecchio, null).statusCode();
            if (s != 204 && s != 404) throw new IOException("non riesco a togliere un ruolo (" + s + ")");
            dati.remove(d); salvaDati();
        }
        for (Map.Entry<String, String> g : giusti.entrySet()) {
            if (g.getValue().equals(dati.get(g.getKey()))) continue;
            int s = chiama("PUT", "/guilds/" + server + "/members/" + g.getKey() + "/roles/" + g.getValue(), null).statusCode();
            if (s == 204) { dati.put(g.getKey(), g.getValue()); salvaDati(); }
            else if (s == 404) {
                // uscito dal Discord, oppure ruolo cancellato a mano: si dimentica il collegamento solo nel primo caso
                if (chiama("GET", "/guilds/" + server + "/members/" + g.getKey(), null).statusCode() == 404) { link.values().removeIf(g.getKey()::equals); salvaLink(); }
                else { togliDati(g.getValue()); ruoli.values().removeIf(r -> r.id.equals(g.getValue())); salvaRuoli(); }
            }
            else throw new IOException("non riesco a dare un ruolo (" + s + ")");
        }
        // team sciolti: si cancella il ruolo creato dal plugin
        for (String k : new ArrayList<>(ruoli.keySet())) if (!team.containsKey(k)) {
            int s = chiama("DELETE", "/guilds/" + server + "/roles/" + ruoli.get(k).id, null).statusCode();
            if (s != 204 && s != 404) throw new IOException("non riesco a cancellare un ruolo (" + s + ")");
            togliDati(ruoli.remove(k).id); salvaRuoli();
        }
    }

    /** riga: nome|capo|pvp|creato|uuid:nome,uuid:nome|colore */
    static Map<String, Team> leggiTeam(String testo) {
        Map<String, Team> out = new LinkedHashMap<>();
        for (String riga : testo.split("\n")) {
            String[] c = riga.trim().split("\\|");
            if (c.length < 5) continue;
            Set<UUID> m = new LinkedHashSet<>();
            for (String x : c[4].split(",")) try { m.add(UUID.fromString(x.substring(0, x.indexOf(':')))); } catch (RuntimeException ignored) { }
            if (!m.isEmpty()) out.put(c[0].toLowerCase(Locale.ROOT), new Team(c[0], c.length > 5 ? c[5] : "§3", m));
        }
        return out;
    }

    private HttpResponse<String> chiama(String metodo, String dove, String corpo) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(api + dove)).timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bot " + token)
                .header("User-Agent", "DiscordBot (https://github.com/Mattix4382/Plugins-server, 1.0)")
                .header("Content-Type", "application/json")
                .method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(corpo));
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() == 429) {
            double s = 5;
            try { s = Double.parseDouble(String.valueOf(((Map<?, ?>) Json.leggi(r.body())).get("retry_after"))); } catch (RuntimeException ignored) { }
            throw new Attesa((long) (s * 1000) + 500);
        }
        if (r.statusCode() == 401) throw new IOException("il token del bot è sbagliato");
        return r;
    }

    // ---- file ----

    private void togliDati(String ruolo) { dati.values().removeIf(ruolo::equals); salvaDati(); }
    private void salvaLink() { StringBuilder b = new StringBuilder(); link.forEach((k, v) -> b.append(k).append('|').append(v).append('\n')); scrivi(fileLink, b); }
    private void salvaDati() { StringBuilder b = new StringBuilder(); dati.forEach((k, v) -> b.append(k).append('|').append(v).append('\n')); scrivi(fileDati, b); }
    private void salvaRuoli() { StringBuilder b = new StringBuilder(); ruoli.forEach((k, r) -> b.append(k).append('|').append(r.id).append('|').append(r.nome).append('|').append(r.colore).append('\n')); scrivi(fileRuoli, b); }

    private void scrivi(Path f, CharSequence t) {
        try {
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            Files.writeString(tmp, t, StandardCharsets.UTF_8);
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { log.accept("Non riesco a salvare " + f.getFileName() + ": " + e.getMessage()); }
    }

    private static List<String[]> righe(Path f) throws IOException {
        List<String[]> l = new ArrayList<>();
        if (Files.exists(f)) for (String r : Files.readAllLines(f, StandardCharsets.UTF_8)) if (!r.isBlank()) l.add(r.split("\\|"));
        return l;
    }
}
