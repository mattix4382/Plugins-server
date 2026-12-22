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
            p.sendMessage(P + "§f/img <link foto>");
            p.sendMessage("§7Funziona con jpg, png, gif, bmp. Ti do la mappa con la foto.");
            return true;
        }
        String link = a[0];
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
        if (p.getInventory().firstEmpty() < 0) {
            p.sendMessage(P + "§cInventario pieno, libera uno slot.");
            return true;
        }
        ultimo.put(p.getUniqueId(), ora);
        p.sendMessage(P + "§7Scarico la foto...");
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            BufferedImage img;
            try {
                img = scarica(link);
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
                dai(p, fin);
            });
        });
        return true;
    }

    private void dai(Player p, BufferedImage img) {
        try {
            MapView v = Bukkit.createMap(p.getWorld());
            File f = new File(cartella, v.getId() + ".png");
            ImageIO.write(img, "png", f);
            for (MapRenderer r : new java.util.ArrayList<>(v.getRenderers())) v.removeRenderer(r);
            v.addRenderer(new Foto(img));
            try { v.setTrackingPosition(false); } catch (Throwable ignored) { }
            try { v.setLocked(true); } catch (Throwable ignored) { }
            ItemStack it = ItemStack.of(Material.matchMaterial("filled_map"), 1);
            MapMeta m = (MapMeta) it.getItemMeta();
            m.setMapView(v);
            try { m.displayName(Component.text("Foto di " + p.getName(), NamedTextColor.AQUA)); } catch (Throwable ignored) { }
            it.setItemMeta(m);
            p.getInventory().addItem(it);
            p.sendMessage(P + "§aEcco la tua mappa! Mettila in una cornice.");
        } catch (Throwable t) {
            p.sendMessage(P + "§cErrore nel creare la mappa.");
            getLogger().warning("img: " + t);
        }
    }

    /** scarica e ritaglia a 128x128 */
    private static BufferedImage scarica(String link) throws Exception {
        HttpURLConnection con = null;
        URI uri = URI.create(link);
        for (int i = 0; i < 5; i++) {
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
        BufferedImage src = ImageIO.read(new ByteArrayInputStream(out.toByteArray()));
        if (src == null) return null;
        // ritaglio centrale quadrato
        int w = src.getWidth(), h = src.getHeight(), lato = Math.min(w, h);
        BufferedImage cur = src.getSubimage((w - lato) / 2, (h - lato) / 2, lato, lato);
        // rimpicciolisce a passi per una foto piu' pulita
        int size = lato;
        while (size / 2 >= 128) {
            size /= 2;
            cur = scala(cur, size);
        }
        return scala(cur, 128);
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
