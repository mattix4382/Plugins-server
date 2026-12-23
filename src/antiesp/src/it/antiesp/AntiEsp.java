package it.antiesp;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;

/**
 * Chi sta in superficie riceve ardesia piena sotto Y 16: chest, basi, minerali e spawner non arrivano al suo PC.
 * Quando scende sotto Y 40 gli si mandano i chunk veri, prima quelli vicini.
 */
public final class AntiEsp extends org.bukkit.plugin.java.JavaPlugin implements Listener {
    private static final int LIMITE = 16, MOSTRA_SOTTO = 40, NASCONDI_SOPRA = 52, PER_GIRO = 12;
    private final Map<UUID, Stato> stati = new ConcurrentHashMap<>();
    private World mondo;
    private boolean acceso;
    private PacketListenerCommon rete;

    @Override
    public void onEnable() {
        mondo = Bukkit.getWorlds().get(0);
        acceso = !"false".equalsIgnoreCase(String.valueOf(getConfig().getString("attivo")));
        Rete r = new Rete(stati, mondo.getMinHeight(), LIMITE, getLogger()::severe);
        if (r.blocco() <= 0) { getLogger().severe("Versione non riconosciuta: anti ESP non parte."); return; }
        rete = PacketEvents.getAPI().getEventManager().registerListener(r);
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, this::giro, 20L, 2L);
        getLogger().info("anti ESP " + (acceso ? "acceso" : "spento") + " in " + mondo.getName());
    }

    @Override
    public void onDisable() { if (rete != null) PacketEvents.getAPI().getEventManager().unregisterListener(rete); }

    private void giro() {
        long ora = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Stato s = stati.get(p.getUniqueId());
            if (s == null) continue;
            Location l = p.getLocation();
            double cala = Double.isNaN(s.ultimaY) ? 0 : (s.ultimaY - l.getY()) / 2;
            s.ultimaY = l.getY();
            s.nascosto = acceso && l.getWorld() == mondo && Stato.decidi(s.nascosto, l.getY(), cala, MOSTRA_SOTTO, NASCONDI_SOPRA);
            if (s.nascosto || s.coperti.isEmpty() || l.getWorld() != mondo) continue;
            for (Long k : s.prossimi(l.getBlockX() >> 4, l.getBlockZ() >> 4, PER_GIRO, ora)) mondo.refreshChunk(Stato.x(k), Stato.z(k));
        }
    }

    /** dove sta per trovarsi: si decide prima che partano i chunk */
    private void arriva(Player p, Location a) {
        Stato s = stati.computeIfAbsent(p.getUniqueId(), k -> new Stato());
        s.ultimaY = Double.NaN;
        s.nascosto = acceso && a != null && a.getWorld() == mondo && a.getY() >= MOSTRA_SOTTO;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntra(PlayerJoinEvent e) { stati.remove(e.getPlayer().getUniqueId()); arriva(e.getPlayer(), e.getPlayer().getLocation()); }

    @EventHandler
    public void onEsci(PlayerQuitEvent e) { stati.remove(e.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) { arriva(e.getPlayer(), e.getTo()); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRinasci(PlayerRespawnEvent e) { arriva(e.getPlayer(), e.getRespawnLocation()); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMondo(PlayerChangedWorldEvent e) {
        Stato s = stati.get(e.getPlayer().getUniqueId());
        if (s != null && e.getPlayer().getWorld() != mondo) s.coperti.clear();
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!s.isOp() && !s.getName().equalsIgnoreCase("Mattix4382") && !s.getName().equalsIgnoreCase("_D4NYY_")) { s.sendMessage("§cNon hai il permesso."); return true; }
        if (a.length == 1 && (a[0].equalsIgnoreCase("on") || a[0].equalsIgnoreCase("off"))) {
            acceso = a[0].equalsIgnoreCase("on");
            getConfig().set("attivo", String.valueOf(acceso));
            saveConfig();
        }
        s.sendMessage("§5§lAntiEsp §8» " + (acceso ? "§aon" : "§coff") + " §8- /antiesp on|off");
        return true;
    }
}
