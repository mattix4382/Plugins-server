package it.extra;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** /disc <link youtube / youtube music / soundcloud / spotify> <nome> : disco con la canzone (via CustomDiscs). */
final class Disc {

    private static final String P = "§6§lDisc §8» ";
    private static final java.util.logging.Logger LOG = java.util.logging.Logger.getLogger("Extra-Disc");
    private final ExtraPlugin plugin;
    private final Map<UUID, Long> ultimo = new HashMap<>();

    Disc(ExtraPlugin plugin) { this.plugin = plugin; }

    boolean comando(Player p, String[] a) {
        if (a.length < 2) {
            p.sendMessage(P + "§f/disc <link> <nome>");
            p.sendMessage("§7Link: YouTube, YouTube Music, SoundCloud o Spotify.");
            p.sendMessage("§8(YouTube e Spotify: cerco la stessa canzone su SoundCloud)");
            p.sendMessage("§7Per sentirla serve la mod §fSimple Voice Chat§7.");
            return true;
        }
        if (Bukkit.getPluginManager().getPlugin("CustomDiscs") == null) {
            p.sendMessage(P + "§cCustomDiscs non è attivo sul server."); return true;
        }
        long ora = System.currentTimeMillis();
        Long u = ultimo.get(p.getUniqueId());
        if (u != null && ora - u < 10_000 && !p.isOp()) {
            p.sendMessage(P + "§cAspetta " + ((10_000 - (ora - u)) / 1000 + 1) + "s."); return true;
        }
        String link = a[0].trim();
        String nome = String.join(" ", Arrays.copyOfRange(a, 1, a.length)).replace("\"", "").trim();
        if (nome.length() > 40) nome = nome.substring(0, 40);
        if (!link.startsWith("http://") && !link.startsWith("https://")) link = "https://" + link;
        ultimo.put(p.getUniqueId(), ora);
        final String fLink = link, fNome = nome;
        p.sendMessage(P + "§7Preparo il disco...");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String url;
            try { url = risolvi(fLink); } catch (Throwable t) { url = null; LOG.warning("[Disc] errore " + fLink + " -> " + t); }
            LOG.info("[Disc] " + fLink + " -> " + url);
            final String fin = url;
            Bukkit.getScheduler().runTask(plugin, () -> crea(p, fin, fNome));
        });
        return true;
    }

    /** Porta il link a uno che CustomDiscs sa suonare. */
    static String risolvi(String link) throws Exception {
        URI uri = URI.create(link);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
        // YouTube / YouTube Music: YouTube blocca il server, quindi prendo il titolo e cerco la canzone su SoundCloud
        if (host.contains("youtube.com") || host.equals("youtu.be")) {
            String id = null;
            if (host.equals("youtu.be")) id = uri.getPath().replaceFirst("^/", "");
            else {
                String q = uri.getRawQuery();
                if (q != null) for (String kv : q.split("&")) if (kv.startsWith("v=")) id = kv.substring(2);
                if (id == null && uri.getPath().startsWith("/shorts/")) id = uri.getPath().substring(8);
            }
            if (id == null || id.isBlank()) return null;
            id = id.replaceAll("[^A-Za-z0-9_-]", "");
            String titolo = titoloYoutube(id);
            LOG.info("[Disc] titolo YouTube: " + titolo);
            return titolo == null ? null : cercaSoundcloud(titolo);
        }
        // SoundCloud: togli tutto dopo ?
        if (host.contains("soundcloud.com")) {
            if (host.equals("on.soundcloud.com")) link = segui(link); // link corto
            int q = link.indexOf('?');
            return q > 0 ? link.substring(0, q) : link;
        }
        // Spotify: prendo titolo + artista e cerco la canzone su YouTube
        if (host.contains("spotify.com") || host.equals("spotify.link")) {
            String titolo = titoloSpotify(link);
            LOG.info("[Disc] titolo Spotify: " + titolo);
            if (titolo == null) return null;
            return cercaSoundcloud(titolo);
        }
        return null;
    }

    private static String titoloSpotify(String link) throws Exception {
        if (link.contains("spotify.link")) link = segui(link);              // link corto
        Matcher idm = Pattern.compile("/track/([A-Za-z0-9]+)").matcher(link);
        if (!idm.find()) {
            // album o playlist: prendo il primo brano
            Matcher al = Pattern.compile("/(album|playlist)/([A-Za-z0-9]+)").matcher(link);
            if (!al.find()) return null;
            String pg = scarica("https://open.spotify.com/embed/" + al.group(1) + "/" + al.group(2));
            if (pg == null) return null;
            idm = Pattern.compile("spotify:track:([A-Za-z0-9]{22})").matcher(pg);
            if (!idm.find()) return null;
        }
        String id = idm.group(1);
        // titolo dal servizio oembed di Spotify
        String titolo = null;
        String j = scarica("https://open.spotify.com/oembed?url=" + URLEncoder.encode("https://open.spotify.com/track/" + id, StandardCharsets.UTF_8));
        if (j != null) {
            Matcher t = Pattern.compile("\"title\":\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(j);
            if (t.find()) titolo = json(t.group(1));
        }
        // artista dalla pagina embed
        String artista = "";
        String e = scarica("https://open.spotify.com/embed/track/" + id);
        if (e != null) {
            Matcher a = Pattern.compile("\"artists\":\\[\\{\"name\":\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(e);
            if (a.find()) artista = json(a.group(1));
            if (titolo == null) {
                Matcher n = Pattern.compile("\"name\":\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(e);
                if (n.find()) titolo = json(n.group(1));
            }
        }
        if (titolo == null) return null;
        titolo = titolo.replaceAll("(?i)\\s*[\\(\\[]\\s*(feat|ft|with)\\.?[^\\)\\]]*[\\)\\]]", "");
        return (artista + " " + titolo).replaceAll("\\s+", " ").trim();
    }

    private static String titoloYoutube(String id) throws Exception {
        String j = scarica("https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode("https://www.youtube.com/watch?v=" + id, StandardCharsets.UTF_8));
        if (j == null) return null;
        Matcher t = Pattern.compile("\"title\":\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(j);
        Matcher a = Pattern.compile("\"author_name\":\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(j);
        if (!t.find()) return null;
        String titolo = json(t.group(1));
        String autore = a.find() ? json(a.group(1)).replace(" - Topic", "").replace("VEVO", "") : "";
        // pulisco: (Official Video), [Lyrics], ft. ...
        titolo = titolo.replaceAll("(?i)[\\(\\[][^\\)\\]]*(official|video|audio|lyric|testo|visualizer|hd|4k|remaster)[^\\)\\]]*[\\)\\]]", "");
        if (!titolo.toLowerCase().contains(autore.toLowerCase().trim())) titolo = autore + " " + titolo;
        return titolo.replaceAll("\\s+", " ").trim();
    }

    private static String json(String s) {
        Matcher u = Pattern.compile("\\\\u([0-9a-fA-F]{4})").matcher(s);
        StringBuilder sb = new StringBuilder();
        while (u.find()) u.appendReplacement(sb, Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(u.group(1), 16))));
        u.appendTail(sb);
        s = sb.toString();
        return s.replace("\\\"", "\"").replace("\\/", "/").replace("\\u0026", "&").replace("\\\\", "\\");
    }

    private static volatile String clientId;

    /** Cerca su SoundCloud: prima con l'API (come fa lavaplayer), poi con la pagina di ricerca. */
    static String cercaSoundcloud(String query) throws Exception {
        // provo più ricerche, dalla più precisa alla più semplice
        List<String> prove = new ArrayList<>();
        prove.add(query);
        String pulita = query.replace('\u2019', '\'').replaceAll("(?i)\\b(feat|ft)\\.?\\s.*?(?=\\s-\\s|$)", "")
                .replaceAll("(?i)\\b(parody|cover|remix|slowed|reverb|sped up|official|music video|lyrics?)\\b", "")
                .replaceAll("[^\\p{L}\\p{N}' ]", " ").replaceAll("\\s+", " ").trim();
        prove.add(pulita);
        String[] p = pulita.split(" ");
        if (p.length > 4) prove.add(String.join(" ", Arrays.copyOfRange(p, 0, 4)));
        if (p.length > 2) prove.add(String.join(" ", Arrays.copyOfRange(p, p.length > 3 ? 1 : 0, Math.min(p.length, 4))));
        for (String q : new LinkedHashSet<>(prove)) {
            if (q.isBlank()) continue;
            String r = cercaUna(q);
            if (r != null) return r;
        }
        return null;
    }

    private static String cercaUna(String query) throws Exception {
        LOG.info("[Disc] cerco su SoundCloud: " + query);
        for (int prova = 0; prova < 2; prova++) {
            try {
                String id = clientId;
                if (id == null) id = clientId = trovaClientId();
                if (id == null) break;
                String j = scarica("https://api-v2.soundcloud.com/search/tracks?limit=5&q=" + URLEncoder.encode(query, StandardCharsets.UTF_8) + "&client_id=" + id);
                if (j == null) { clientId = null; continue; }
                Matcher m = Pattern.compile("\"permalink_url\":\"(https://soundcloud\\.com/[^\"/]+/[^\"/?]+)\"").matcher(j);
                while (m.find()) { String u = m.group(1); if (!u.contains("/sets/")) return u; }
                break;
            } catch (Throwable t) { LOG.warning("[Disc] api: " + t); clientId = null; }
        }
        String pagina = scarica("https://soundcloud.com/search/sounds?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8));
        if (pagina == null) return null;
        Matcher m = Pattern.compile("<h2><a href=\"(/[^\"/]+/[^\"/?]+)\"").matcher(pagina);
        while (m.find()) {
            String path = m.group(1);
            if (path.startsWith("/search") || path.contains("/sets/") || path.startsWith("/you/")) continue;
            return "https://soundcloud.com" + path;
        }
        LOG.warning("[Disc] nessun risultato nella pagina (" + pagina.length() + " caratteri)");
        return null;
    }

    private static String trovaClientId() throws Exception {
        String home = scarica("https://soundcloud.com/");
        if (home == null) return null;
        Matcher m = Pattern.compile("<script[^>]+src=\"(https://a-v2\\.sndcdn\\.com/assets/[^\"]+\\.js)\"").matcher(home);
        List<String> js = new ArrayList<>();
        while (m.find()) js.add(m.group(1));
        Collections.reverse(js); // di solito è negli ultimi script
        Pattern cid = Pattern.compile("client_id[=:]\\s*\"?([A-Za-z0-9]{32})");
        for (String u : js) {
            String c = scarica(u);
            if (c == null) continue;
            Matcher k = cid.matcher(c);
            if (k.find()) { LOG.info("[Disc] client_id trovato"); return k.group(1); }
        }
        LOG.warning("[Disc] client_id non trovato (" + js.size() + " script)");
        return null;
    }

    private static String cercaYoutube(String query) throws Exception {
        String pagina = scarica("https://www.youtube.com/results?search_query=" + URLEncoder.encode(query, StandardCharsets.UTF_8));
        if (pagina == null) return null;
        Matcher m = Pattern.compile("\"videoId\":\"([A-Za-z0-9_-]{11})\"").matcher(pagina);
        return m.find() ? "https://www.youtube.com/watch?v=" + m.group(1) : null;
    }

    private static String html(String s) {
        return s.replace("&amp;", "&").replace("&#x27;", "'").replace("&#39;", "'").replace("&quot;", "\"");
    }

    private static String segui(String link) throws Exception {
        HttpURLConnection c = (HttpURLConnection) URI.create(link).toURL().openConnection();
        c.setInstanceFollowRedirects(true);
        c.setConnectTimeout(8000); c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0");
        c.getResponseCode();
        return c.getURL().toString();
    }

    private static String scarica(String link) throws Exception {
        HttpURLConnection c = (HttpURLConnection) URI.create(link).toURL().openConnection();
        c.setInstanceFollowRedirects(true);
        c.setConnectTimeout(8000); c.setReadTimeout(10000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Safari/537.36");
        c.setRequestProperty("Accept-Language", "it-IT,it;q=0.9,en;q=0.8");
        int rc = c.getResponseCode();
        if (rc != 200) { LOG.warning("[Disc] HTTP " + rc + " da " + link); return null; }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = c.getInputStream()) {
            byte[] b = new byte[8192]; int n, tot = 0;
            while ((n = in.read(b)) > 0) { tot += n; if (tot > 3_000_000) break; out.write(b, 0, n); }
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private org.bukkit.NamespacedKey chiave() { return new org.bukkit.NamespacedKey(plugin, "disco_vuoto"); }

    /** disco ancora senza canzone: e' segnato, cosi non si puo vendere e se la canzone non arriva lo tolgo */
    private ItemStack grezzo() {
        ItemStack i = ItemStack.of(Material.matchMaterial("music_disc_cat"), 1);
        org.bukkit.inventory.meta.ItemMeta m = i.getItemMeta();
        m.getPersistentDataContainer().set(chiave(), org.bukkit.persistence.PersistentDataType.INTEGER, 1);
        i.setItemMeta(m);
        return i;
    }

    private boolean togliGrezzi(Player p) {
        boolean tolto = false;
        ItemStack[] c = p.getInventory().getContents();
        for (int k = 0; k < c.length; k++) {
            if (c[k] == null || c[k].getType() != Material.matchMaterial("music_disc_cat")) continue;
            org.bukkit.inventory.meta.ItemMeta m = c[k].getItemMeta();
            if (m == null || m.getPersistentDataContainer().get(chiave(), org.bukkit.persistence.PersistentDataType.INTEGER) == null) continue;
            if (m.hasLore() || m.hasDisplayName() || m.getPersistentDataContainer().getKeys().size() > 1) continue; // CustomDiscs ci ha messo la canzone
            p.getInventory().setItem(k, null);
            tolto = true;
        }
        return tolto;
    }

    private void crea(Player p, String url, String nome) {
        if (!p.isOnline()) return;
        if (url == null) {
            ultimo.remove(p.getUniqueId());
            p.sendMessage(P + "§cLink non valido o canzone non trovata. Usa YouTube, SoundCloud o Spotify.");
            return;
        }
        // il disco va in mano: se la mano è occupata sposto l'oggetto nell'inventario
        ItemStack mano = p.getInventory().getItemInMainHand();
        boolean vuota = mano == null || mano.getType() == null || mano.getType().isAir();
        if (!vuota) {
            int libero = p.getInventory().firstEmpty(); // la mano e' piena, quindi e' per forza un altro slot
            if (libero < 0) { p.sendMessage(P + "§cLibera uno slot dell'inventario."); ultimo.remove(p.getUniqueId()); return; }
            p.getInventory().setItemInMainHand(null);
            p.getInventory().setItem(libero, mano);
        }
        p.getInventory().setItemInMainHand(grezzo());
        // permesso temporaneo per il comando di CustomDiscs
        Object att = null;
        try {
            att = p.getClass().getMethod("addAttachment", org.bukkit.plugin.Plugin.class).invoke(p, plugin);
            att.getClass().getMethod("setPermission", String.class, boolean.class).invoke(att, "customdiscs.create.remote", true);
            att.getClass().getMethod("setPermission", String.class, boolean.class).invoke(att, "customdiscs.create", true);
        } catch (Throwable ignored) { }
        String args = " create remote \"" + url + "\" \"" + nome + "\"";
        boolean ok = false;
        try { ok = p.performCommand("cd" + args); } catch (Throwable ignored) { }
        if (!ok) try { ok = p.performCommand("customdiscs" + args); } catch (Throwable ignored) { }
        LOG.info("[Disc] comando CustomDiscs: " + ok);
        final Object fAtt = att;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            boolean fallito = togliGrezzi(p);
            if (fallito) p.sendMessage(P + "§cLa canzone non si è caricata, disco tolto. Riprova con un altro link.");
            else p.sendMessage(P + "§aDisco creato: §f" + nome + "§a. Mettilo in un jukebox!");
            if (fAtt != null) try { p.getClass().getMethod("removeAttachment", Class.forName("org.bukkit.permissions.PermissionAttachment")).invoke(p, fAtt); } catch (Throwable ignored) { }
        }, 100L);
        p.sendMessage("§7Serve la mod §fSimple Voice Chat§7 per sentirla.");
    }
}
