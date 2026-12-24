package it.eclipse;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Cose usate da tutti. */
final class U {
    private U() { }

    static String soldi(double v) {
        double a = Math.abs(v);
        String s = a >= 999_995_000 ? corto(v / 1e9) + "b" : a >= 999_995 ? corto(v / 1e6) + "m" : a >= 1000 ? corto(v / 1e3) + "k" : corto(v);
        return s + "$";
    }
    private static String corto(double x) {
        String s = String.format(Locale.ROOT, "%.2f", x);
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /** "500", "10k", "1.5m": -1 se non valido */
    static double leggi(String s) {
        try {
            s = s.toLowerCase(Locale.ROOT).replace(",", ".").replace("$", "").trim();
            double m = 1;
            if (s.endsWith("k")) m = 1e3; else if (s.endsWith("m")) m = 1e6; else if (s.endsWith("b")) m = 1e9;
            if (m > 1) s = s.substring(0, s.length() - 1);
            if (!s.matches("[0-9]+(\\.[0-9]+)?")) return -1;
            double v = Double.parseDouble(s) * m;
            return v <= 0 || v > 1e12 ? -1 : Math.floor(v);
        } catch (Throwable t) { return -1; }
    }

    static ItemStack ogg(String mat, int n, String nome, String... righe) {
        Material m = Material.matchMaterial(mat);
        if (m == null) m = Material.matchMaterial("paper");
        ItemStack i = new ItemStack(m, n);
        veste(i, nome, righe);
        return i;
    }
    static void veste(ItemStack i, String nome, String... righe) {
        ItemMeta im = i.getItemMeta();
        if (im == null) return;
        im.displayName(Component.text(nome).decoration(TextDecoration.ITALIC, false));
        List<Component> l = new ArrayList<>();
        for (String s : righe) if (s != null) l.add(Component.text(s).decoration(TextDecoration.ITALIC, false));
        im.lore(l);
        i.setItemMeta(im);
    }
    static ItemStack testa(OfflinePlayer o, String nome, String... righe) {
        ItemStack i = ogg("player_head", 1, nome, righe);
        try {
            SkullMeta sm = (SkullMeta) i.getItemMeta();
            Player on = o == null ? null : Bukkit.getPlayer(o.getUniqueId());
            if (on != null) sm.setPlayerProfile(on.getPlayerProfile()); else if (o != null) sm.setOwningPlayer(o);
            i.setItemMeta(sm);
        } catch (Throwable ignored) { }
        return i;
    }

    static void suono(Player p, String s, float tono) { try { p.playSound(p.getLocation(), s, 0.8f, tono); } catch (Throwable ignored) { } }
    static void tutti(String m) { for (Player o : Bukkit.getOnlinePlayers()) o.sendMessage(m); }

    static boolean stessoIp(Player a, Player b) {
        try { return a.getAddress().getAddress().equals(b.getAddress().getAddress()); } catch (Throwable t) { return false; }
    }

    static int liberi(Player p) {
        int n = 0;
        for (int s = 0; s < 36; s++) { ItemStack x = p.getInventory().getItem(s); if (x == null || x.getType().isAir()) n++; }
        return n;
    }
    /** mette lo stack intero nel primo posto vuoto; se non c'e' posto cade ai piedi */
    static void dai(Player p, ItemStack i) {
        for (int s = 0; s < 36; s++) {
            ItemStack x = p.getInventory().getItem(s);
            if (x == null || x.getType().isAir()) { p.getInventory().setItem(s, i); return; }
        }
        p.getWorld().dropItemNaturally(p.getLocation(), i);
    }

    static Properties carica(File f) {
        Properties p = new Properties();
        if (f.exists()) try (Reader r = Files.newBufferedReader(f.toPath())) { p.load(r); } catch (Exception ignored) { }
        return p;
    }
    static boolean salva(File f, Properties p) {
        try {
            f.getParentFile().mkdirs();
            Path tmp = Path.of(f.getPath() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp)) { p.store(w, null); }
            Files.move(tmp, f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (Exception e) { Bukkit.getLogger().warning("[Eclipse] non salvo " + f.getName() + ": " + e); return false; }
    }

    /** finestra solo da guardare: i clic fanno partire un'azione */
    static final class Menu implements InventoryHolder {
        Inventory inv; final Map<Integer, java.util.function.Consumer<Player>> azioni = new HashMap<>();
        Menu(int slot, String titolo) { inv = Bukkit.createInventory(this, slot, Component.text(titolo)); }
        @Override public Inventory getInventory() { return inv; }
        void metti(int s, ItemStack i, java.util.function.Consumer<Player> az) { inv.setItem(s, i); if (az != null) azioni.put(s, az); }
    }
}
