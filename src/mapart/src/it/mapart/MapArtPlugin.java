package it.mapart;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.MapInitializeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.plugin.java.JavaPlugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** /img <link> : crea una mappa con la foto del link */
public class MapArtPlugin extends JavaPlugin implements Listener {

    private static final String P = "§b§lImg §8» ";
    private static final long COOLDOWN = 20_000;
    private static final int MAX_BYTE = 10 * 1024 * 1024;
    private final Map<UUID, Long> ultimo = new HashMap<>();
    private File cartella;

    @Override
    public void onEnable() {
        cartella = new File(getDataFolder(), "mappe");
        cartella.mkdirs();
        Bukkit.getPluginManager().registerEvents(this, this);
        // rimette le foto sulle mappe gia' create
        Bukkit.getScheduler().runTaskLater(this, () -> {
            File[] f = cartella.listFiles();
            if (f == null) return;
            for (File x : f) {
                String n = x.getName();
                if (!n.endsWith(".png")) continue;
                try {
                    MapView v = Bukkit.getMap(Integer.parseInt(n.substring(0, n.length() - 4)));
                    if (v != null) attacca(v);
                } catch (Throwable ignored) { }
            }
        }, 20L);
    }

    @EventHandler
    public void onMapInit(MapInitializeEvent e) {
        try { attacca(e.getMap()); } catch (Throwable ignored) { }
    }

    private void attacca(MapView v) throws Exception {
        File f = new File(cartella, v.getId() + ".png");
        if (!f.exists()) return;
        for (MapRenderer r : v.getRenderers()) if (r instanceof Foto) return;
        BufferedImage img = ImageIO.read(f);
        if (img == null) return;
        for (MapRenderer r : new java.util.ArrayList<>(v.getRenderers())) v.removeRenderer(r);
        v.addRenderer(new Foto(img));
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player)) { s.sendMessage("Solo in gioco."); return true; }
        Player p = (Player) s;
        if (a.length < 1) {
            p.sendMessage(P + "§f/img <link foto> §7[1x1|2x2|3x3|5x5]");
            p.sendMessage("§7Prezzi: §f1x1 §a10k §8· §f2x2 §a40k §8· §f3x3 §a80k §8· §f5x5 §a100k");
            p.sendMessage("§7Funziona con jpg, png, gif, bmp.");
            return true;
        }
        String link = a[0];
        int n = 1;
        if (a.length >= 2) {
            String d = a[1].toLowerCase();
            if (d.equals("1x1") || d.equals("1")) n = 1;
            else if (d.equals("2x2") || d.equals("2")) n = 2;
            else if (d.equals("3x3") || d.equals("3")) n = 3;
            else if (d.equals("5x5") || d.equals("5")) n = 5;
            else { p.sendMessage(P + "§cGrandezza: 1x1, 2x2, 3x3 o 5x5."); return true; }
        }
        final int lato = n;
        final double prezzo = PREZZI[n];
        if (!link.startsWith("http://") && !link.startsWith("https://")) {
            p.sendMessage(P + "§cIl link deve iniziare con https://");
            return true;
        }
        long ora = System.currentTimeMillis();
        Long u = ultimo.get(p.getUniqueId());
        if (u != null && ora - u < COOLDOWN && !p.hasPermission("mapart.bypass")) {
            p.sendMessage(P + "§cAspetta " + ((COOLDOWN - (ora - u)) / 1000 + 1) + "s.");
            return true;
        }
        if (liberi(p) < n * n) {
            p.sendMessage(P + "§cTi servono " + (n * n) + " slot liberi nell'inventario.");
            return true;
        }
        if (!haSoldi(p, prezzo)) {
            p.sendMessage(P + "§cTi servono §f" + soldi(prezzo) + "§c.");
            return true;
        }
        ultimo.put(p.getUniqueId(), ora);
        p.sendMessage(P + "§7Scarico la foto...");
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            BufferedImage img;
            try {
                img = scarica(link, 128 * lato);
            } catch (Throwable t) {
                img = null;
            }
            final BufferedImage fin = img;
            Bukkit.getScheduler().runTask(this, () -> {
                if (!p.isOnline()) return;
                if (fin == null) {
                    ultimo.remove(p.getUniqueId());
                    p.sendMessage(P + "§cNon riesco a leggere la foto. Usa un link diretto a jpg/png (webp non va).");
                    return;
                }
                if (liberi(p) < lato * lato) { p.sendMessage(P + "§cTi servono " + (lato * lato) + " slot liberi."); return; }
                if (!prendiSoldi(p, prezzo)) { p.sendMessage(P + "§cNon hai abbastanza soldi (§f" + soldi(prezzo) + "§c)."); return; }
                if (!dai(p, fin, lato)) daiSoldi(p, prezzo);
                else p.sendMessage(P + "§7Pagato §a" + soldi(prezzo) + "§7.");
            });
        });
        return true;
    }

    private boolean dai(Player p, BufferedImage img, int n) {
        try {
            java.util.List<ItemStack> mappe = new java.util.ArrayList<>();
            for (int r = 0; r < n; r++) for (int c = 0; c < n; c++) {
                BufferedImage pezzo = copia(img.getSubimage(c * 128, r * 128, 128, 128));
                MapView v = Bukkit.createMap(p.getWorld());
                ImageIO.write(pezzo, "png", new File(cartella, v.getId() + ".png"));
                for (MapRenderer x : new java.util.ArrayList<>(v.getRenderers())) v.removeRenderer(x);
                v.addRenderer(new Foto(pezzo));
                try { v.setTrackingPosition(false); } catch (Throwable ignored) { }
                try { v.setLocked(true); } catch (Throwable ignored) { }
                ItemStack it = ItemStack.of(Material.matchMaterial("filled_map"), 1);
                MapMeta m = (MapMeta) it.getItemMeta();
                m.setMapView(v);
                String nome = n == 1 ? "Foto di " + p.getName()
                        : "Foto " + (r * n + c + 1) + "/" + (n * n) + " (riga " + (r + 1) + ", colonna " + (c + 1) + ")";
                try { m.displayName(Component.text(nome, NamedTextColor.AQUA)); } catch (Throwable ignored) { }
                it.setItemMeta(m);
                mappe.add(it);
            }
            for (ItemStack it : mappe) p.getInventory().addItem(it);
            if (n == 1) p.sendMessage(P + "§aEcco la tua mappa! Mettila in una cornice.");
            else p.sendMessage(P + "§aEcco " + (n * n) + " mappe! Fai un muro " + n + "x" + n + " di cornici e mettile in ordine (da sinistra a destra, dall'alto in basso).");
            return true;
        } catch (Throwable t) {
            p.sendMessage(P + "§cErrore nel creare la mappa. Soldi restituiti.");
            getLogger().warning("img: " + t);
            return false;
        }
    }

    private static BufferedImage copia(BufferedImage s) {
        BufferedImage d = new BufferedImage(s.getWidth(), s.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = d.createGraphics(); g.drawImage(s, 0, 0, null); g.dispose();
        return d;
    }

    private static int liberi(Player p) {
        ItemStack[] c = p.getInventory().getContents();
        int n = 0;
        for (int i = 0; i < Math.min(36, c.length); i++) if (c[i] == null || c[i].getType() == null || c[i].getType().isAir()) n++;
        return n;
    }

    // ---- soldi (Vault, via reflection) ----
    private static final double[] PREZZI = {0, 10_000, 40_000, 80_000, 0, 100_000};
    private Object eco() {
        try {
            Class<?> k = Class.forName("net.milkbowl.vault.economy.Economy");
            Object reg = Bukkit.getServicesManager().getClass().getMethod("getRegistration", Class.class).invoke(Bukkit.getServicesManager(), k);
            return reg == null ? null : reg.getClass().getMethod("getProvider").invoke(reg);
        } catch (Throwable t) { return null; }
    }
    private Object chiama(String m, Player p, double x) throws Exception {
        Object e = eco();
        if (e == null) throw new IllegalStateException("no eco");
        Class<?> k = Class.forName("net.milkbowl.vault.economy.Economy");
        return k.getMethod(m, org.bukkit.OfflinePlayer.class, double.class).invoke(e, p, x);
    }
    private boolean haSoldi(Player p, double x) {
        try { return (Boolean) chiama("has", p, x); } catch (Throwable t) { return false; }
    }
    private boolean prendiSoldi(Player p, double x) {
        try {
            if (!haSoldi(p, x)) return false;
            Object r = chiama("withdrawPlayer", p, x);
            return (Boolean) r.getClass().getMethod("transactionSuccess").invoke(r);
        } catch (Throwable t) { return false; }
    }
    private void daiSoldi(Player p, double x) {
        try { chiama("depositPlayer", p, x); } catch (Throwable ignored) { }
    }
    private static String soldi(double x) {
        return x >= 1000 ? ((long) x / 1000) + "k" : String.valueOf((long) x);
    }

    /** scarica e ritaglia a quadrato fin x fin */
    private static BufferedImage scarica(String link, int fin) throws Exception {
        HttpURLConnection con = null;
        URI uri = URI.create(link);
        for (int i = 0; i < 5; i++) {
            // solo siti veri: mai la rete interna del server
            if (uri.getHost() == null) return null;
            for (java.net.InetAddress ind : java.net.InetAddress.getAllByName(uri.getHost()))
                if (ind.isLoopbackAddress() || ind.isAnyLocalAddress() || ind.isSiteLocalAddress() || ind.isLinkLocalAddress()) return null;
            con = (HttpURLConnection) uri.toURL().openConnection();
            con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(8000);
            con.setReadTimeout(10000);
            con.setRequestProperty("User-Agent", "Mozilla/5.0");
            con.setRequestProperty("Accept", "image/png,image/jpeg,image/gif,image/*;q=0.8");
            int code = con.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = con.getHeaderField("Location");
                if (loc == null) return null;
                uri = uri.resolve(loc);
                continue;
            }
            if (code != 200) return null;
            break;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = con.getInputStream()) {
            byte[] b = new byte[8192];
            int n, tot = 0;
            while ((n = in.read(b)) > 0) {
                tot += n;
                if (tot > MAX_BYTE) return null;
                out.write(b, 0, n);
            }
        }
        BufferedImage src = leggi(out.toByteArray());
        if (src == null) return null;
        // ritaglio centrale quadrato
        int w = src.getWidth(), h = src.getHeight(), lato = Math.min(w, h);
        BufferedImage cur = src.getSubimage((w - lato) / 2, (h - lato) / 2, lato, lato);
        // rimpicciolisce a passi per una foto piu' pulita
        int size = lato;
        while (size / 2 >= fin) {
            size /= 2;
            cur = scala(cur, size);
        }
        return scala(cur, fin);
    }

    private static final int MAX_LATO = 8000;
    private static final long MAX_PIXEL = 25_000_000L;

    /** guarda le misure prima di aprirla: una foto gigante riempirebbe tutta la memoria del server */
    static BufferedImage leggi(byte[] dati) throws java.io.IOException {
        try (javax.imageio.stream.ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(dati))) {
            java.util.Iterator<javax.imageio.ImageReader> it = ImageIO.getImageReaders(in);
            if (!it.hasNext()) return null;
            javax.imageio.ImageReader r = it.next();
            try {
                r.setInput(in, true, true);
                int w = r.getWidth(0), h = r.getHeight(0);
                if (w < 1 || h < 1 || w > MAX_LATO || h > MAX_LATO || (long) w * h > MAX_PIXEL) return null;
                return r.read(0);
            } finally { r.dispose(); }
        }
    }

    private static BufferedImage scala(BufferedImage src, int size) {
        BufferedImage dst = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, size, size);
        g.drawImage(src, 0, 0, size, size, null);
        g.dispose();
        return dst;
    }

    /** disegna la foto una volta sola */
    static class Foto extends MapRenderer {
        private final BufferedImage img;
        private boolean fatto;
        Foto(BufferedImage img) { super(false); this.img = img; }
        @Override
        public void render(MapView v, MapCanvas c, Player p) {
            if (fatto) return;
            c.drawImage(0, 0, img);
            fatto = true;
        }
    }
}
