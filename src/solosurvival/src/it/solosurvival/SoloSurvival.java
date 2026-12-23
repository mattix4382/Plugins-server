package it.solosurvival;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Blocca creative e spettatore per tutti, op compresi. Lo spettatore resta solo per /vanish e per i duelli. */
public class SoloSurvival extends JavaPlugin implements Listener {

    @Override
    public void onEnable() { Bukkit.getPluginManager().registerEvents(this, this); }

    private static boolean vietata(GameMode g) { return g == GameMode.CREATIVE || g == GameMode.SPECTATOR; }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCambio(PlayerGameModeChangeEvent e) {
        GameMode g = e.getNewGameMode();
        if (!vietata(g)) return;
        // chi sta cambiando la modalità: Vanish, Duelli, oppure un comando / F3+F4 / Essentials
        String chi = StackWalker.getInstance().walk(s -> s
                .filter(f -> f.getClassName().startsWith("it.vanish.") || f.getClassName().startsWith("it.duelli."))
                .map(f -> f.getClassName() + "#" + f.getMethodName()).findFirst().orElse(null));
        Player p = e.getPlayer();
        if (chi == null) {
            e.setCancelled(true);
            p.sendMessage("§cCreative e spettatore sono disattivate per tutti, anche per gli op.");
            return;
        }
        // ripristinano la modalità di prima (uscita da vanish, da /spec o da un duello): va messa survival
        boolean ripristino = chi.endsWith("#esci") || chi.endsWith("#esciSpec") || chi.contains(".Salvataggio#");
        if (g == GameMode.SPECTATOR && !ripristino) return;
        e.setCancelled(true);
        Bukkit.getScheduler().runTask(this, () -> { if (p.isOnline()) p.setGameMode(GameMode.SURVIVAL); });
    }

    // chi era già in creative o spettatore torna in survival quando entra (tranne chi è in vanish)
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntra(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (p.isOnline() && vietata(p.getGameMode()) && !p.hasMetadata("vanished")) p.setGameMode(GameMode.SURVIVAL);
        }, 5L);
    }
}
