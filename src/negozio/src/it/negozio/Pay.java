package it.negozio;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

/** /pay con tassa del 10%: chi paga mette il 10% in più (5% a testa) a Mattix4382 e _D4NYY_. */
final class Pay implements Listener {
    private final NegozioPlugin plugin;
    Pay(NegozioPlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCmd(PlayerCommandPreprocessEvent e) {
        String[] a = e.getMessage().trim().split("\\s+");
        String c = a[0].toLowerCase(java.util.Locale.ROOT);
        // /sell di Essentials (vendi mano/inventario) -> apre sempre il nostro menu
        if (c.equals("/sell") || c.equals("/vendi") || c.equals("/essentials:sell") || c.equals("/esell")) {
            e.setCancelled(true);
            plugin.apriVendita(e.getPlayer());
            return;
        }
        if (!(c.equals("/pay") || c.equals("/epay") || c.equals("/essentials:pay") || c.equals("/essentials:epay"))) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        Economy eco = plugin.economiaPay();
        if (eco == null) { p.sendMessage("§cIl sistema dei soldi non è disponibile."); return; }
        if (a.length < 3) { p.sendMessage("§7Uso: §f/pay <giocatore> <soldi> §7(tassa " + NegozioPlugin.TASSA_TXT + " in più)"); return; }
        double q = leggi(a[2]);
        if (q <= 0 || Double.isNaN(q) || Double.isInfinite(q)) { p.sendMessage("§cScrivi un numero valido, es. §f/pay Steve 1000"); return; }
        q = Math.floor(q * 100) / 100.0;
        OfflinePlayer t = Bukkit.getPlayerExact(a[1]);
        if (t == null) {
            @SuppressWarnings("deprecation") OfflinePlayer o = Bukkit.getOfflinePlayer(a[1]);
            if (o == null || !o.hasPlayedBefore()) { p.sendMessage("§cGiocatore §f" + a[1] + " §cnon trovato."); return; }
            t = o;
        }
        if (t.getUniqueId().equals(p.getUniqueId())) { p.sendMessage("§cNon puoi pagare te stesso."); return; }
        double tassa = Math.round(q * NegozioPlugin.TASSA * 100) / 100.0;
        double totale = q + tassa;
        if (!eco.has(p, totale)) {
            p.sendMessage("§cNon hai abbastanza soldi. Ti servono §f" + NegozioPlugin.soldi(totale) + " §c(" + NegozioPlugin.soldi(q) + " + " + NegozioPlugin.TASSA_TXT + " tasse " + NegozioPlugin.soldi(tassa) + ").");
            return;
        }
        if (!eco.withdrawPlayer(p, totale).transactionSuccess()) { p.sendMessage("§cPagamento non riuscito."); return; }
        eco.depositPlayer(t, q);
        plugin.pagaTassa(tassa);
        String nome = t.getName() != null ? t.getName() : a[1];
        p.sendMessage("§aHai pagato §f" + NegozioPlugin.soldi(q) + " §aa §f" + nome + "§a.");
        p.sendMessage("§7Tasse pagate in più (" + NegozioPlugin.TASSA_TXT + "): §c" + NegozioPlugin.soldi(tassa) + " §7— totale tolto: §f" + NegozioPlugin.soldi(totale));
        Player on = t.getPlayer();
        if (on != null) on.sendMessage("§aHai ricevuto §f" + NegozioPlugin.soldi(q) + " §ada §f" + p.getName() + "§a.");
    }

    private static double leggi(String s) {
        s = s.toLowerCase(java.util.Locale.ROOT).replace(",", ".");
        double m = 1;
        if (s.endsWith("k")) { m = 1_000; s = s.substring(0, s.length() - 1); }
        else if (s.endsWith("m")) { m = 1_000_000; s = s.substring(0, s.length() - 1); }
        try { return Double.parseDouble(s) * m; } catch (NumberFormatException ex) { return -1; }
    }
}
