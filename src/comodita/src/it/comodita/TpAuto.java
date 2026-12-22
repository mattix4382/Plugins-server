package it.comodita;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

/** /tpauto nome on|off: le /tpa di quella persona (di HuskHomes) vengono accettate da sole. */
final class TpAuto implements Listener {
    private static final String P = "§b§lTPAUTO §8» §7";
    private final ComoditaPlugin plugin;

    TpAuto(ComoditaPlugin plugin) { this.plugin = plugin; }

    void avvia() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        // vale per la /tpa di HuskHomes e anche per quella di Essentials, qualunque delle due risponda
        int n = 0;
        for (String nome : new String[] {"net.william278.huskhomes.event.ReceiveTeleportRequestEvent", "net.ess3.api.events.TPARequestEvent"}) {
            Class<? extends Event> c = classe(nome);
            if (c == null) continue;
            boolean ess = nome.startsWith("net.ess3");
            Bukkit.getPluginManager().registerEvent(c, this, EventPriority.MONITOR, (l, e) -> {
                if (!c.isInstance(e)) return;
                if (ess) essentials(e); else richiesta(e);
            }, plugin, true);
            n++;
        }
        if (n == 0) plugin.getLogger().warning("/tpauto non attivo: nessun plugin con /tpa trovato.");
    }

    @SuppressWarnings("unchecked")
    private static Class<? extends Event> classe(String nome) {
        try { return (Class<? extends Event>) Class.forName(nome); } catch (Throwable ignored) { }
        for (String pl : new String[] {"HuskHomes", "Essentials"}) try {
            return (Class<? extends Event>) Bukkit.getPluginManager().getPlugin(pl).getClass().getClassLoader().loadClass(nome);
        } catch (Throwable ignored) { }
        return null;
    }

    private void essentials(Object e) {
        try {
            if (Boolean.TRUE.equals(chiama(e, "isTeleportHere"))) return;
            accetta((Player) chiama(chiama(e, "getTarget"), "getBase"), (Player) chiama(chiama(e, "getRequester"), "getPlayer"));
        } catch (Throwable t) {
            plugin.getLogger().warning("/tpauto: " + t);
        }
    }

    private void accetta(Player a, Player da) {
        if (a == null || da == null || !attivo(a.getUniqueId(), da.getUniqueId())) return;
        // la richiesta viene registrata subito dopo l'evento
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!a.isOnline() || !da.isOnline() || !attivo(a.getUniqueId(), da.getUniqueId())) return;
            a.chat("/tpaccept " + da.getName()); // come se lo scrivesse lui: valgono i blocchi di duelli e combattimento
        }, 5L);
    }

    private static Object chiama(Object o, String m) throws Exception {
        java.lang.reflect.Method x = o.getClass().getMethod(m);
        x.setAccessible(true);
        return x.invoke(o);
    }

    private void richiesta(Object e) {
        try {
            Object r = chiama(e, "getRequest");
            if (!"TPA".equals(String.valueOf(((Enum<?>) chiama(r, "getType")).name()))) return; // le /tpahere si accettano a mano
            String chi = (String) chiama(r, "getRequesterName");
            Object dest = chiama(e, "getRecipient");
            accetta(Bukkit.getPlayer((UUID) chiama(dest, "getUuid")), Bukkit.getPlayerExact(chi));
        } catch (Throwable t) {
            plugin.getLogger().warning("/tpauto: " + t);
        }
    }

    private static String chiave(UUID a) { return "tpauto." + a; }
    private boolean attivo(UUID a, UUID da) { return plugin.getConfig().contains(chiave(a) + "." + da); }

    // /tpauto è sempre questo, non quello di Essentials
    @EventHandler(priority = EventPriority.LOWEST)
    public void onComando(PlayerCommandPreprocessEvent e) {
        String m = e.getMessage(), l = m.toLowerCase(Locale.ROOT);
        for (String c : new String[] {"/tpauto", "/etpauto", "/essentials:tpauto", "/essentials:etpauto"})
            if (l.equals(c) || l.startsWith(c + " ")) { e.setMessage("/comodita:tpauto" + m.substring(c.length())); return; }
    }

    void comando(Player p, String[] a) {
        UUID io = p.getUniqueId();
        if (a.length == 1 && a[0].equalsIgnoreCase("list")) {
            List<String> nomi = new ArrayList<>();
            var s = plugin.getConfig().getConfigurationSection(chiave(io));
            if (s != null) for (String k : s.getKeys(false)) nomi.add(s.getString(k));
            p.sendMessage(P + (nomi.isEmpty() ? "nessuno può venire da te in automatico." : "vengono da te in automatico: §f" + String.join("§7, §f", nomi)));
            return;
        }
        boolean on = a.length == 2 && a[1].equalsIgnoreCase("on"), off = a.length == 2 && a[1].equalsIgnoreCase("off");
        if (!on && !off) {
            p.sendMessage(P + "Uso: §f/tpauto <giocatore> on§7, §f/tpauto <giocatore> off§7, §f/tpauto list");
            return;
        }
        UUID lui = null; String nome = a[0];
        Player o = Bukkit.getPlayerExact(a[0]);
        if (o != null) { lui = o.getUniqueId(); nome = o.getName(); }
        else {
            OfflinePlayer c = Bukkit.getOfflinePlayerIfCached(a[0]);
            if (c != null) { lui = c.getUniqueId(); if (c.getName() != null) nome = c.getName(); }
        }
        if (lui == null && off) { // tolto anche se non e' piu' nella memoria del server
            var s = plugin.getConfig().getConfigurationSection(chiave(io));
            if (s != null) for (String k : s.getKeys(false)) if (a[0].equalsIgnoreCase(s.getString(k))) lui = UUID.fromString(k);
        }
        if (lui == null) { p.sendMessage(P + "§cGiocatore non trovato."); return; }
        if (lui.equals(io)) { p.sendMessage(P + "§cNon puoi farlo con te stesso."); return; }
        plugin.getConfig().set(chiave(io) + "." + lui, on ? nome : null);
        plugin.saveConfig();
        p.sendMessage(P + (on ? "§aattivo per §f" + nome + "§a. §7Quando ti fa /tpa arriva subito da te." : "§cspento per §f" + nome + "§c. §7Le sue /tpa le accetti di nuovo a mano."));
    }
}
