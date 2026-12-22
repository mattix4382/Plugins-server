package it.trasloco;

import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.server.ServerListPingEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Chi entra con il vecchio IP (1einfo) vede che il server si è trasferito. */
public final class TraslocoPlugin extends JavaPlugin implements Listener {

    private static final String VECCHIO = "1einfo.";
    private static final String NUOVO = "eclipsemcit.falixsrv.me";

    @Override public void onEnable() { Bukkit.getPluginManager().registerEvents(this, this); }

    private static boolean vecchio(String host) {
        return host != null && host.toLowerCase(Locale.ROOT).replace("\0", " ").trim().startsWith(VECCHIO);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void entra(PlayerLoginEvent e) {
        String host = e.getHostname();
        getLogger().info(e.getPlayer().getName() + " entra con: " + host);
        if (!vecchio(host)) return;
        e.disallow(PlayerLoginEvent.Result.KICK_OTHER,
            "§6§lCI SIAMO TRASFERITI!\n\n§fIl server ora si chiama:\n§e§l" + NUOVO
            + "\n\n§7Cambia l'indirizzo nella lista dei server e rientra.\n§7Il mondo e le tue cose sono le stesse!");
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void lista(ServerListPingEvent e) {
        String host = null;
        try { host = (String) e.getClass().getMethod("getHostname").invoke(e); } catch (Throwable ignored) { }
        if (host == null) try {
            Object c = e.getClass().getMethod("getClient").invoke(e);
            Object v = c.getClass().getMethod("getVirtualHost").invoke(c);
            if (v instanceof java.net.InetSocketAddress a) host = a.getHostString();
        } catch (Throwable ignored) { }
        if (vecchio(host)) e.setMotd("§6§lCI SIAMO TRASFERITI! §7Nuovo IP:\n§e§l" + NUOVO);
    }
}
