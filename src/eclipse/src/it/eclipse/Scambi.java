package it.eclipse;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/**
 * /trade: scambio sicuro. Ogni clic e' annullato e gli oggetti li sposta il plugin, uno stack intero alla volta:
 * non c'e' mai niente "sul mouse", quindi non si puo duplicare.
 */
final class Scambi implements Listener {
    static final String P = "§b§lTRADE §8» §7";
    private final Eclipse pl;
    /** invitato -> (chi invita -> quando) */
    private final Map<UUID, Map<UUID, Long>> inviti = new HashMap<>();
    private final Map<UUID, Scambio> aperti = new HashMap<>();

    static final class Scambio implements InventoryHolder {
        final Player[] g; Inventory inv; final double[] soldi = {0, 0}; final boolean[] ok = {false, false};
        boolean finito; BukkitTask conto;
        Scambio(Player a, Player b) { g = new Player[]{a, b}; }
        @Override public Inventory getInventory() { return inv; }
        int di(Player p) { return p.getUniqueId().equals(g[0].getUniqueId()) ? 0 : p.getUniqueId().equals(g[1].getUniqueId()) ? 1 : -1; }
    }

    Scambi(Eclipse pl) { this.pl = pl; }

    static int lato(int slot) { return slot < 0 || slot >= 45 ? -1 : slot % 9 < 4 ? 0 : slot % 9 > 4 ? 1 : -1; }

    void comando(Player p, String[] a) {
        if (a.length == 0) { p.sendMessage(P + "Uso: §f/trade <giocatore> §7oppure §f/trade accetta <giocatore>"); return; }
        if (a[0].equalsIgnoreCase("accetta") || a[0].equalsIgnoreCase("accept")) {
            Map<UUID, Long> m = inviti.getOrDefault(p.getUniqueId(), new HashMap<>());
            m.values().removeIf(t -> System.currentTimeMillis() - t > 60_000);
            Player da = null;
            for (UUID u : m.keySet()) { Player q = Bukkit.getPlayer(u); if (q != null && (a.length < 2 || q.getName().equalsIgnoreCase(a[1]))) da = q; }
            if (da == null) { p.sendMessage(P + "§cNessuna richiesta (forse è scaduta)."); return; }
            m.remove(da.getUniqueId());
            apri(da, p);
            return;
        }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null) { p.sendMessage(P + "§f" + a[0] + " §cnon è online."); return; }
        if (t == p) { p.sendMessage(P + "§cNon puoi scambiare con te stesso."); return; }
        Map<UUID, Long> mie = inviti.get(p.getUniqueId());
        if (mie != null && System.currentTimeMillis() - mie.getOrDefault(t.getUniqueId(), 0L) < 60_000) { mie.remove(t.getUniqueId()); apri(t, p); return; }
        Map<UUID, Long> sue = inviti.computeIfAbsent(t.getUniqueId(), k -> new HashMap<>());
        if (System.currentTimeMillis() - sue.getOrDefault(p.getUniqueId(), 0L) < 15_000) { p.sendMessage(P + "§cGliel'hai appena chiesto, aspetta."); return; }
        sue.put(p.getUniqueId(), System.currentTimeMillis());
        p.sendMessage(P + "Richiesta mandata a §f" + t.getName() + "§7. Scade tra 60 secondi.");
        t.sendMessage(P + "§f" + p.getName() + " §7vuole fare uno scambio.");
        t.sendMessage(Eclipse.tasto("   §a§l[ACCETTA]", "/trade accetta " + p.getName()));
        U.suono(t, "minecraft:block.note_block.pling", 1.4f);
    }

    private String no(Player p) {
        if (!p.isOnline() || p.isDead()) return "non è disponibile";
        if (aperti.containsKey(p.getUniqueId())) return "sta già facendo uno scambio";
        if (pl.escluso(p)) return "è in un duel o nella zona AFK";
        if (pl.combatte(p)) return "è in combattimento";
        return null;
    }

    private void apri(Player a, Player b) {
        for (Player p : new Player[]{a, b}) { String n = no(p); if (n != null) { a.sendMessage(P + "§f" + p.getName() + " §c" + n + "."); b.sendMessage(P + "§f" + p.getName() + " §c" + n + "."); return; } }
        Scambio s = new Scambio(a, b);
        s.inv = Bukkit.createInventory(s, 54, Component.text(taglia(a.getName()) + "  ⇄  " + taglia(b.getName())));
        disegna(s);
        a.closeInventory(); b.closeInventory();
        aperti.put(a.getUniqueId(), s); aperti.put(b.getUniqueId(), s);
        a.openInventory(s.inv); b.openInventory(s.inv);
        for (Player p : s.g) if (p.getOpenInventory().getTopInventory().getHolder() != s) { annulla(s, "una finestra non si è aperta", null); return; }
        a.sendMessage(P + "Tu sei a §fsinistra§7. Clicca gli oggetti nel tuo inventario per metterli.");
        b.sendMessage(P + "Tu sei a §fdestra§7. Clicca gli oggetti nel tuo inventario per metterli.");
    }
    private static String taglia(String n) { return n.length() > 12 ? n.substring(0, 12) : n; }

    private void disegna(Scambio s) {
        for (int r = 0; r < 5; r++) s.inv.setItem(r * 9 + 4, U.ogg("gray_stained_glass_pane", 1, "§r"));
        for (int i = 0; i < 2; i++) {
            int b = i == 0 ? 45 : 50;
            String n = s.g[i].getName();
            s.inv.setItem(b, U.ogg(s.ok[i] ? "lime_concrete" : "red_concrete", 1, s.ok[i] ? "§a§l" + n + " ha confermato" : "§c§l" + n + " non ha confermato", "§7Clic: conferma o annulla"));
            double[] v = {10_000, 100_000, 1_000_000};
            String[] m = {"gold_nugget", "gold_ingot", "gold_block"};
            for (int k = 0; k < 3; k++) s.inv.setItem(b + 1 + k, U.ogg(m[k], 1, "§6§lSoldi di " + n + ": §a" + U.soldi(s.soldi[i]),
                "§7Clic: §a+" + U.soldi(v[k]), "§7Clic destro: §c-" + U.soldi(v[k]), "§7Con shift: x10"));
        }
        s.inv.setItem(49, U.ogg("paper", 1, "§f§lSoldi offerti", "§7" + s.g[0].getName() + ": §a" + U.soldi(s.soldi[0]), "§7" + s.g[1].getName() + ": §a" + U.soldi(s.soldi[1]), "", "§8Chi mette soldi paga il 10% di tassa in più, come /pay"));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Scambio s)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || s.finito) return;
        int io = s.di(p), raw = e.getRawSlot();
        if (io < 0 || raw < 0) return;
        ClickType c = e.getClick();
        if (c != ClickType.LEFT && c != ClickType.RIGHT && c != ClickType.SHIFT_LEFT && c != ClickType.SHIFT_RIGHT) return;
        boolean destro = c == ClickType.RIGHT || c == ClickType.SHIFT_RIGHT, shift = c == ClickType.SHIFT_LEFT || c == ClickType.SHIFT_RIGHT;
        if (raw >= 54) {                                   // dal mio inventario allo scambio
            int slot = e.getSlot();
            if (slot < 0 || slot >= 36) return;
            ItemStack x = p.getInventory().getItem(slot);
            if (x == null || x.getType().isAir()) return;
            for (int k = 0; k < 45; k++) {
                if (lato(k) != io) continue;
                ItemStack y = s.inv.getContents()[k];
                if (y != null && !y.getType().isAir()) continue;
                ItemStack copia = x.clone();
                s.inv.setItem(k, copia);
                ItemStack messo = s.inv.getContents()[k];
                if (messo == null || messo.getAmount() != copia.getAmount()) { // stack troppo grande per la finestra: non si perde niente
                    s.inv.setItem(k, null);
                    p.sendMessage(P + "§cDividi prima questo stack, è troppo grande.");
                    return;
                }
                p.getInventory().setItem(slot, null);
                cambiato(s);
                return;
            }
            p.sendMessage(P + "§cIl tuo lato è pieno.");
            return;
        }
        if (lato(raw) == io) {                             // riprendo il mio oggetto
            ItemStack x = s.inv.getContents()[raw];
            if (x == null || x.getType().isAir()) return;
            if (U.liberi(p) == 0) { p.sendMessage(P + "§cInventario pieno."); return; }
            x = x.clone();
            s.inv.setItem(raw, null);
            U.dai(p, x);
            cambiato(s);
            return;
        }
        int base = io == 0 ? 45 : 50;
        if (raw == base) {
            s.ok[io] = !s.ok[io];
            disegna(s);
            if (s.ok[0] && s.ok[1]) parti(s); else ferma(s);
            U.suono(p, "minecraft:ui.button.click", 1f);
        } else if (raw > base && raw <= base + 3) {
            double q = (raw == base + 1 ? 1e4 : raw == base + 2 ? 1e5 : 1e6) * (shift ? 10 : 1);
            double n = Math.max(0, s.soldi[io] + (destro ? -q : q));
            if (n > 0 && !pl.haSoldi(p, n * 1.1)) { p.sendMessage(P + "§cNon hai abbastanza soldi (serve anche il 10% di tassa)."); return; }
            if (n == s.soldi[io]) return;
            s.soldi[io] = n;
            cambiato(s);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onTrascina(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Scambio) e.setCancelled(true); }

    /** qualcosa e' cambiato: si riconferma da capo, cosi' nessuno toglie roba all'ultimo secondo */
    private void cambiato(Scambio s) { s.ok[0] = s.ok[1] = false; ferma(s); disegna(s); }
    private void ferma(Scambio s) { if (s.conto != null) { s.conto.cancel(); s.conto = null; } }

    private void parti(Scambio s) {
        ferma(s);
        int[] t = {3};
        s.conto = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            if (s.finito) { ferma(s); return; }
            if (t[0] == 0) { ferma(s); concludi(s); return; }
            for (Player p : s.g) { p.sendActionBar(Component.text("§aScambio tra " + t[0] + "...")); U.suono(p, "minecraft:block.note_block.hat", 1f); }
            t[0]--;
        }, 0L, 20L);
    }

    private static List<ItemStack> roba(Scambio s, int lato) {
        List<ItemStack> l = new ArrayList<>();
        ItemStack[] c = s.inv.getContents();
        for (int k = 0; k < 45; k++) if (lato(k) == lato && c[k] != null && !c[k].getType().isAir()) l.add(c[k].clone());
        return l;
    }

    private void concludi(Scambio s) {
        Player a = s.g[0], b = s.g[1];
        List<ItemStack> ra = roba(s, 0), rb = roba(s, 1);
        String no = null;
        if (U.liberi(a) < rb.size()) no = a.getName() + " non ha abbastanza spazio";
        else if (U.liberi(b) < ra.size()) no = b.getName() + " non ha abbastanza spazio";
        else if (ra.isEmpty() && rb.isEmpty() && s.soldi[0] + s.soldi[1] == 0) no = "non c'è niente da scambiare";
        else if (s.soldi[0] > 0 && !pl.togli(a, s.soldi[0] * 1.1)) no = a.getName() + " non ha i soldi";
        else if (s.soldi[1] > 0 && !pl.togli(b, s.soldi[1] * 1.1)) { if (s.soldi[0] > 0) pl.dai(a, s.soldi[0] * 1.1); no = b.getName() + " non ha i soldi"; }
        if (no != null) { for (Player p : s.g) p.sendMessage(P + "§cScambio fermato: " + no + "."); cambiato(s); return; }
        s.finito = true;
        s.inv.clear();
        aperti.remove(a.getUniqueId()); aperti.remove(b.getUniqueId());
        for (ItemStack x : rb) U.dai(a, x);
        for (ItemStack x : ra) U.dai(b, x);
        if (s.soldi[0] > 0) { pl.dai(b, s.soldi[0]); pl.tassa(s.soldi[0] * 0.1); }
        if (s.soldi[1] > 0) { pl.dai(a, s.soldi[1]); pl.tassa(s.soldi[1] * 0.1); }
        for (Player p : s.g) { p.closeInventory(); p.updateInventory(); p.sendMessage(P + "§aScambio riuscito!"); U.suono(p, "minecraft:entity.villager.yes", 1f); }
    }

    /** ognuno riprende le sue cose. morto = le sue cadono per terra (l'inventario sta per essere svuotato) */
    void annulla(Scambio s, String motivo, Player morto) {
        if (s.finito) return;
        s.finito = true;
        ferma(s);
        List<ItemStack> ra = roba(s, 0), rb = roba(s, 1);
        s.inv.clear();
        for (int i = 0; i < 2; i++) {
            Player p = s.g[i];
            aperti.remove(p.getUniqueId());
            for (ItemStack x : i == 0 ? ra : rb)
                if (p == morto || p.isDead()) p.getWorld().dropItemNaturally(p.getLocation(), x); else U.dai(p, x);
            p.sendMessage(P + "§cScambio annullato: " + motivo + ". §7Hai riavuto le tue cose.");
        }
        for (Player p : s.g) if (p.isOnline() && p.getOpenInventory().getTopInventory().getHolder() == s)
            if (pl.isEnabled()) Bukkit.getScheduler().runTask(pl, () -> { if (p.getOpenInventory().getTopInventory().getHolder() == s) p.closeInventory(); p.updateInventory(); });
            else p.closeInventory();
    }
    void annullaTutti() { for (Scambio s : new HashSet<>(aperti.values())) annulla(s, "il server si spegne", null); }

    @EventHandler public void onChiudi(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Scambio s && !s.finito) annulla(s, e.getPlayer().getName() + " ha chiuso", null);
    }
    @EventHandler(priority = EventPriority.LOWEST) public void onMorte(PlayerDeathEvent e) {
        Scambio s = aperti.get(e.getEntity().getUniqueId());
        if (s != null) annulla(s, e.getEntity().getName() + " è morto", e.getEntity());
    }
    @EventHandler(priority = EventPriority.LOWEST) public void onEsce(PlayerQuitEvent e) {
        Scambio s = aperti.get(e.getPlayer().getUniqueId());
        if (s != null) annulla(s, e.getPlayer().getName() + " è uscito", null);
        inviti.remove(e.getPlayer().getUniqueId());
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void onColpo(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v)) return;
        Player k = e.getDamager() instanceof Player q ? q : e.getDamager() instanceof Projectile f && f.getShooter() instanceof Player q2 ? q2 : null;
        if (k == null || k == v) return;
        for (Player p : new Player[]{v, k}) { Scambio s = aperti.get(p.getUniqueId()); if (s != null) annulla(s, p.getName() + " è in combattimento", null); }
    }
}
